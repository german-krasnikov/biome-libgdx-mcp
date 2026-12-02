package dev.biome.gdx;

import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.model.Animation;
import com.badlogic.gdx.graphics.g3d.utils.AnimationController;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static dev.biome.gdx.MediaValues.*;

final class MediaAnimations {
    static final class Controller extends AnimationController {
        Controller(ModelInstance model) {
            super(model);
            allowSameAnimation = true;
        }

        void stop() {
            setAnimation((String) null);
            if (previous != null) {
                removeAnimation(previous.animation);
                animationPool.free(previous);
                previous = null;
            }
            paused = false;
            target.calculateTransforms();
        }

        void seek(float seconds) {
            if (current == null) throw new IllegalArgumentException("Play an animation before seeking");
            if (seconds > current.duration) throw new IllegalArgumentException("Time exceeds clip duration");
            current.time = seconds;
            applyAnimation(current.animation, current.offset + seconds);
        }
    }

    private static final class Settings {
        float speed = 1;
        int loops = 1;
    }

    static final class Binding {
        final ModelInstance model;
        final Controller controller;
        private final Map<String, Settings> settings = new LinkedHashMap<>();

        Binding(ModelInstance model) {
            this.model = model;
            controller = new Controller(model);
        }

        Settings settings(String clip) {
            return settings.computeIfAbsent(clip, name -> new Settings());
        }

        Animation clip(String name) {
            Animation animation = model.getAnimation(name, false);
            if (animation == null) throw new IllegalArgumentException("Unknown animation: " + name);
            return animation;
        }
    }

    private final Function<String, Binding> bindings;

    MediaAnimations(Function<String, Binding> bindings) {
        this.bindings = bindings;
    }

    Object call(String tool, JsonObject args) {
        Binding binding = bindings.apply(string(args, "object_path"));
        Controller player = binding.controller;
        return switch (tool) {
            case "list_animations" -> list(binding.model);
            case "get_animation" -> inspect(binding, binding.clip(string(args, "name")));
            case "play_animation" -> play(binding, args, 0);
            case "crossfade_animation" -> play(binding, args, nonnegative(number(require(args, "duration")), "Duration"));
            case "stop_animation" -> {
                player.stop();
                yield state(player);
            }
            case "set_animation_property" -> change(binding, args);
            case "get_animation_state" -> state(player);
            case "set_animation_paused" -> {
                player.paused = bool(require(args, "paused"));
                yield state(player);
            }
            case "seek_animation" -> {
                player.seek(nonnegative(number(require(args, "time")), "Time"));
                yield state(player);
            }
            default -> throw new IllegalArgumentException("Unknown animation tool " + tool);
        };
    }

    private static List<String> list(ModelInstance model) {
        List<String> result = new ArrayList<>();
        for (Animation clip : model.animations) result.add(clip.id);
        return result;
    }

    private static Object play(Binding binding, JsonObject args, float transition) {
        Animation clip = binding.clip(string(args, "name"));
        if (clip.duration <= 0) throw new IllegalArgumentException("Clip has no playable duration");
        Settings settings = binding.settings(clip.id);
        float rate = speed(number(args, "speed", 1) * settings.speed);
        Controller player = binding.controller;
        player.paused = false;
        if (transition > 0 && player.current != null && player.current.loopCount != 0) {
            player.animate(clip.id, settings.loops, rate, null, transition);
        } else {
            player.stop();
            player.setAnimation(clip.id, settings.loops, rate, null);
        }
        player.update(0);
        return inspect(binding, clip);
    }

    private static Map<String, Object> inspect(Binding binding, Animation clip) {
        Settings settings = binding.settings(clip.id);
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("name", clip.id);
        value.put("duration", clip.duration);
        value.put("node_tracks", clip.nodeAnimations.size);
        value.put("speed", settings.speed);
        value.put("loop_count", settings.loops);
        value.put("playback", state(binding.controller));
        return value;
    }

    private static Object change(Binding binding, JsonObject args) {
        Animation clip = binding.clip(string(args, "name"));
        Settings settings = binding.settings(clip.id);
        var current = binding.controller.current;
        boolean active = current != null && current.animation == clip && current.loopCount != 0;
        var value = require(args, "value");
        switch (string(args, "prop")) {
            case "speed" -> {
                settings.speed = speed(number(value));
                if (active) current.speed = settings.speed;
            }
            case "loop_count" -> {
                int loops = integer(value);
                if (loops < -1 || loops == 0) throw new IllegalArgumentException("Loop count must be -1 or positive");
                settings.loops = loops;
                if (active) current.loopCount = loops;
            }
            default -> throw new IllegalArgumentException("Animation properties are speed and loop_count");
        }
        return inspect(binding, clip);
    }

    private static float speed(float value) {
        if (!Float.isFinite(value) || value == 0) throw new IllegalArgumentException("Playback speed must be finite and nonzero");
        return value;
    }

    private static Map<String, Object> state(Controller player) {
        Map<String, Object> result = new LinkedHashMap<>();
        var current = player.current;
        result.put("name", current != null ? current.animation.id : "");
        result.put("playing", current != null && current.loopCount != 0 && !player.paused);
        result.put("paused", player.paused);
        result.put("time", current == null ? 0 : current.time);
        result.put("speed", current == null ? 0 : current.speed);
        result.put("remaining_loops", current == null ? 0 : current.loopCount);
        result.put("transitioning", player.previous != null);
        return result;
    }
}
