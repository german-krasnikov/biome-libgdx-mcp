package dev.biome.gdx;

import com.badlogic.gdx.graphics.g2d.ParticleEffect;
import com.badlogic.gdx.graphics.g2d.ParticleEmitter;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static dev.biome.gdx.MediaValues.*;

final class MediaParticles {
    static final class Binding {
        final ParticleEffect effect;
        boolean running;
        boolean paused;

        Binding(ParticleEffect effect) {
            if (effect.getEmitters().size == 0) throw new IllegalArgumentException("ParticleEffect needs at least one emitter");
            for (ParticleEmitter emitter : effect.getEmitters()) {
                if (emitter.getMaxParticleCount() < 1 || emitter.getSprites().size == 0) {
                    throw new IllegalArgumentException("Every emitter needs sprites and a positive capacity");
                }
            }
            this.effect = effect;
        }

        void tick(float delta) {
            if (!running || paused) return;
            effect.update(delta);
            if (effect.isComplete()) running = false;
        }
    }

    private final Function<String, Binding> bindings;

    MediaParticles(Function<String, Binding> bindings) {
        this.bindings = bindings;
    }

    Object call(String tool, JsonObject args) {
        Binding binding = bindings.apply(string(args, "object_path"));
        return switch (tool) {
            case "get_particle_system" -> inspect(binding);
            case "list_particle_emitters" -> emitters(binding);
            case "set_particle_property" -> change(binding, emitter(binding, 0), args);
            case "set_particle_emitter_property" -> change(binding, emitter(binding, integer(args, "emitter", 0)), args);
            case "play_particles" -> {
                binding.effect.reset(false, true);
                binding.running = true;
                binding.paused = false;
                yield inspect(binding);
            }
            case "stop_particles" -> {
                binding.effect.allowCompletion();
                binding.paused = false;
                yield inspect(binding);
            }
            case "clear_particles" -> {
                binding.effect.reset(false, false);
                binding.effect.allowCompletion();
                binding.running = false;
                binding.paused = false;
                yield inspect(binding);
            }
            case "set_particles_paused" -> {
                binding.paused = bool(require(args, "paused"));
                yield inspect(binding);
            }
            case "set_particle_position" -> {
                float x = number(require(args, "x"));
                float y = number(require(args, "y"));
                binding.effect.setPosition(x, y);
                yield inspect(binding);
            }
            case "emit_particles" -> burst(binding, args);
            default -> throw new IllegalArgumentException("Unknown particle tool " + tool);
        };
    }

    private static Object burst(Binding binding, JsonObject args) {
        if (!binding.running) throw new IllegalArgumentException("Play the effect before emitting a burst");
        int count = integer(require(args, "count"));
        if (count < 1 || count > 100_000) throw new IllegalArgumentException("Burst count must be between 1 and 100000");
        ParticleEmitter emitter = emitter(binding, integer(args, "emitter", 0));
        int before = emitter.getActiveCount();
        emitter.addParticles(count);
        return Map.of("emitted", emitter.getActiveCount() - before, "active_count", emitter.getActiveCount());
    }

    private static ParticleEmitter emitter(Binding binding, int index) {
        if (index < 0 || index >= binding.effect.getEmitters().size) {
            throw new IllegalArgumentException("Particle emitter index is out of range");
        }
        return binding.effect.getEmitters().get(index);
    }

    private static Map<String, Object> inspect(Binding binding) {
        int active = 0;
        for (ParticleEmitter emitter : binding.effect.getEmitters()) active += emitter.getActiveCount();
        return Map.of("playing", binding.running && !binding.paused, "paused", binding.paused,
                "complete", binding.effect.isComplete(), "active_count", active, "emitters", emitters(binding));
    }

    private static List<Map<String, Object>> emitters(Binding binding) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < binding.effect.getEmitters().size; i++) {
            ParticleEmitter emitter = emitter(binding, i);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("index", i);
            row.put("name", emitter.getName());
            row.put("continuous", emitter.isContinuous());
            row.put("additive", emitter.isAdditive());
            row.put("attached", emitter.isAttached());
            row.put("min_count", emitter.getMinParticleCount());
            row.put("max_count", emitter.getMaxParticleCount());
            row.put("duration_ms", array(emitter.getDuration().getLowMin(), emitter.getDuration().getLowMax()));
            row.put("emission_rate", array(emitter.getEmission().getHighMin(), emitter.getEmission().getHighMax()));
            row.put("life_ms", array(emitter.getLife().getHighMin(), emitter.getLife().getHighMax()));
            row.put("active_count", emitter.getActiveCount());
            row.put("allow_completion", emitter.getAllowCompletion());
            row.put("position", array(emitter.getX(), emitter.getY()));
            rows.add(row);
        }
        return rows;
    }

    private static Map<String, Object> change(Binding binding, ParticleEmitter emitter, JsonObject args) {
        JsonElement value = require(args, "value");
        switch (string(args, "prop")) {
            case "continuous" -> emitter.setContinuous(bool(value));
            case "additive" -> emitter.setAdditive(bool(value));
            case "attached" -> emitter.setAttached(bool(value));
            case "min_count" -> {
                int count = integer(value);
                if (count < 0 || count > emitter.getMaxParticleCount()) {
                    throw new IllegalArgumentException("Minimum count must be between 0 and emitter capacity");
                }
                emitter.setMinParticleCount(count);
            }
            case "max_count" -> {
                int count = integer(value);
                if (count < Math.max(1, emitter.getMinParticleCount()) || count > 100_000) {
                    throw new IllegalArgumentException("Capacity must be at least the minimum count and at most 100000");
                }
                if (count != emitter.getMaxParticleCount()) emitter.setMaxParticleCount(count);
            }
            case "duration_ms" -> {
                float[] bounds = range(value, 1, 86_400_000);
                emitter.getDuration().setLow(bounds[0], bounds[1]);
            }
            case "emission_rate" -> {
                float[] bounds = range(value, 0, 100_000);
                emitter.getEmission().setHigh(bounds[0], bounds[1]);
            }
            case "life_ms" -> {
                float[] bounds = range(value, 1, 86_400_000);
                emitter.getLife().setHigh(bounds[0], bounds[1]);
            }
            default -> throw new IllegalArgumentException("Unsupported particle property");
        }
        return inspect(binding);
    }

    private static float[] range(JsonElement value, float minimum, float maximum) {
        float[] bounds = value.isJsonArray() ? vector(value, 2) : new float[]{number(value), number(value)};
        if (bounds[0] < minimum || bounds[1] > maximum || bounds[0] > bounds[1]) {
            throw new IllegalArgumentException("Expected an ordered range between " + minimum + " and " + maximum);
        }
        return bounds;
    }
}
