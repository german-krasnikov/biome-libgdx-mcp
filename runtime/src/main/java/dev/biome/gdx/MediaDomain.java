package dev.biome.gdx;

import com.badlogic.gdx.graphics.g2d.ParticleEffect;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Event;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Media tools for explicitly bound live objects. Call this API on the game's render thread. */
public final class MediaDomain implements AutoCloseable {
    @FunctionalInterface
    public interface SignalCallback {
        void invoke(Actor source, Actor target, Event event);
    }

    @FunctionalInterface
    private interface Handler {
        Object call(String name, JsonObject arguments) throws IOException;
    }

    private static final Gson GSON = new Gson();
    private final SceneDomain scene;
    private final MediaMaterials materials;
    private final MediaAnimations animations;
    private final MediaParticles particles;
    private final MediaTimelines timelines;
    private final MediaSignals signals;
    private final Map<Actor, MediaAnimations.Binding> models = new IdentityHashMap<>();
    private final Map<Actor, MediaParticles.Binding> effects = new IdentityHashMap<>();
    private final Map<Actor, List<String>> hostReferences = new IdentityHashMap<>();

    public MediaDomain(SceneDomain scene, Path assetsRoot) throws IOException {
        this.scene = Objects.requireNonNull(scene);
        materials = new MediaMaterials(assetsRoot, name -> model(scene.actor(name)));
        animations = new MediaAnimations(name -> binding(scene.actor(name)));
        particles = new MediaParticles(name -> effect(scene.actor(name)));
        timelines = new MediaTimelines(scene::actor, this::model, scene::owns);
        signals = new MediaSignals(scene::actor, scene::path, scene::owns);
    }

    public void register(Map<String, Operation> operations) {
        add(operations, materials::call, "create_material", "get_material", "set_material_property",
                "remove_material_property", "assign_material");
        addList(operations, materials::call, "list_material_properties", "properties");
        addList(operations, materials::call, "list_model_materials", "materials");
        addList(operations, materials::call, "list_material_assets", "paths");

        add(operations, animations::call, "get_animation", "play_animation", "stop_animation",
                "set_animation_property", "get_animation_state", "set_animation_paused",
                "seek_animation", "crossfade_animation");
        addList(operations, animations::call, "list_animations", "animations");

        add(operations, particles::call, "get_particle_system", "set_particle_property", "play_particles",
                "stop_particles", "clear_particles", "set_particles_paused", "set_particle_position",
                "emit_particles", "set_particle_emitter_property");
        addList(operations, particles::call, "list_particle_emitters", "emitters");

        add(operations, timelines::call, "add_track", "set_keyframe", "remove_track", "play_timeline",
                "stop_timeline", "remove_keyframe", "seek_timeline", "get_timeline_state",
                "set_timeline_loop", "set_timeline_speed");
        addList(operations, timelines::call, "list_tracks", "tracks");
        addList(operations, timelines::call, "get_keyframes", "keyframes");

        add(operations, signals::call, "connect_signal", "disconnect_signal", "emit_signal");
        addList(operations, signals::call, "list_signals", "signals");
        addList(operations, signals::call, "get_connections", "connections");
        addList(operations, signals::call, "list_signal_callbacks", "callbacks");
    }

    private static void add(Map<String, Operation> operations, Handler handler, String... names) {
        for (String name : names) {
            addOperation(operations, name, args -> GSON.toJsonTree(handler.call(name, args)).getAsJsonObject());
        }
    }

    private static void addList(Map<String, Operation> operations, Handler handler, String name, String key) {
        addOperation(operations, name, args -> {
            JsonObject response = new JsonObject();
            response.add(key, GSON.toJsonTree(handler.call(name, args)));
            return response;
        });
    }

    private static void addOperation(Map<String, Operation> operations, String name, Operation operation) {
        if (operations.putIfAbsent(name, operation) != null) {
            throw new IllegalStateException("Tool is already registered: " + name);
        }
    }

    /** Binds an application-owned model and gives the bridge responsibility for animation updates. */
    public void bindModel(Actor actor, ModelInstance model) {
        requireAttached(actor);
        Objects.requireNonNull(model);
        if (models.containsKey(actor) || models.values().stream().anyMatch(binding -> binding.model == model)) {
            throw new IllegalArgumentException("Actor or model already has a model binding");
        }
        models.put(actor, new MediaAnimations.Binding(model));
    }

    /** Binds an application-owned effect and gives the bridge responsibility for simulation updates. */
    public void bindParticles(Actor actor, ParticleEffect effect) {
        requireAttached(actor);
        Objects.requireNonNull(effect);
        if (effects.containsKey(actor) || effects.values().stream().anyMatch(binding -> binding.effect == effect)) {
            throw new IllegalArgumentException("Actor or effect already has a particle binding");
        }
        effects.put(actor, new MediaParticles.Binding(effect));
    }

    /** Associates original asset files with a scene actor for project-relative reference inspection. */
    public void bindAssetReferences(Actor actor, List<String> assetPaths) {
        requireAttached(actor);
        hostReferences.put(actor, List.copyOf(assetPaths));
    }

    public Map<String, List<String>> assetReferences() {
        Map<String, List<String>> result = new LinkedHashMap<>();
        hostReferences.forEach((actor, paths) -> {
            if (scene.owns(actor)) result.put(scene.id(actor), new ArrayList<>(paths));
        });
        models.forEach((actor, binding) -> {
            if (scene.owns(actor)) {
                result.computeIfAbsent(scene.id(actor), ignored -> new ArrayList<>())
                        .addAll(materials.references(binding.model));
            }
        });
        effects.forEach((actor, binding) -> {
            if (scene.owns(actor)) result.computeIfAbsent(scene.id(actor), ignored -> new ArrayList<>());
        });
        timelines.boundActors().forEach(actor -> result.computeIfAbsent(scene.id(actor), ignored -> new ArrayList<>()));
        signals.boundActors().forEach(actor -> result.computeIfAbsent(scene.id(actor), ignored -> new ArrayList<>()));
        return result;
    }

    /** Exposes a custom Scene2D event name on a live actor. */
    public void declareSignal(Actor source, String signal) {
        requireAttached(source);
        signals.declare(source, signal);
    }

    public void bindSignalCallback(Actor target, String method, SignalCallback callback) {
        requireAttached(target);
        signals.bind(target, method, Objects.requireNonNull(callback));
    }

    /** Fires a registered application event through Scene2D and returns whether it was cancelled. */
    public boolean fireSignal(Actor source, String signal) {
        requireAttached(source);
        return (boolean) signals.emit(source, signal).get("cancelled");
    }

    public void tick(float delta) {
        if (!Float.isFinite(delta) || delta < 0) throw new IllegalArgumentException("Invalid media frame delta");
        var modelIterator = models.entrySet().iterator();
        while (modelIterator.hasNext()) {
            var entry = modelIterator.next();
            if (!scene.owns(entry.getKey())) {
                materials.forget(entry.getValue().model);
                modelIterator.remove();
            } else {
                entry.getValue().controller.update(delta);
            }
        }
        effects.entrySet().removeIf(entry -> !scene.owns(entry.getKey()));
        for (MediaParticles.Binding binding : effects.values()) binding.tick(delta);
        hostReferences.keySet().removeIf(actor -> !scene.owns(actor));
        timelines.tick(delta);
        signals.prune();
    }

    private ModelInstance model(Actor actor) {
        return binding(actor).model;
    }

    private MediaAnimations.Binding binding(Actor actor) {
        var binding = models.get(actor);
        if (binding == null) throw new ToolException("not_found", "Actor has no registered model");
        return binding;
    }

    private MediaParticles.Binding effect(Actor actor) {
        var binding = effects.get(actor);
        if (binding == null) throw new ToolException("not_found", "Actor has no registered particle effect");
        return binding;
    }

    private void requireAttached(Actor actor) {
        Objects.requireNonNull(actor);
        if (!scene.owns(actor)) throw new IllegalArgumentException("Actor must belong to the bridge Stage");
    }

    @Override public void close() {
        signals.close();
        for (var entry : models.entrySet()) entry.getValue().controller.stop();
        models.clear();
        effects.clear();
        hostReferences.clear();
        timelines.close();
        materials.close();
    }
}
