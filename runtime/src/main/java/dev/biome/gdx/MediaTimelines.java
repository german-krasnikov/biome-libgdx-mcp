package dev.biome.gdx;

import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

import static dev.biome.gdx.MediaValues.*;

final class MediaTimelines {
    private static final class Track {
        final String id;
        final String target;
        final Actor actor;
        final String type;
        final int channels;
        final Consumer<float[]> apply;
        final NavigableMap<Float, float[]> keyframes = new TreeMap<>();

        Track(String id, String target, Actor actor, String type, int channels, Consumer<float[]> apply) {
            this.id = id;
            this.target = target;
            this.actor = actor;
            this.type = type;
            this.channels = channels;
            this.apply = apply;
        }

        Map<String, Object> describe() {
            return Map.of("id", id, "type", type, "target", target, "keyframe_count", keyframes.size());
        }

        Map<String, Object> keyframe(float time, float[] value) {
            JsonElement encoded = channels == 1 ? new JsonPrimitive(value[0]) : array(value);
            return Map.of("time", time, "value", encoded);
        }

        void sample(float time) {
            if (keyframes.isEmpty()) return;
            var before = keyframes.floorEntry(time);
            var after = keyframes.ceilingEntry(time);
            if (before == null) {
                apply.accept(after.getValue());
            } else if (after == null || before.getKey().equals(after.getKey())) {
                apply.accept(before.getValue());
            } else {
                float weight = (time - before.getKey()) / (after.getKey() - before.getKey());
                float[] mixed = new float[channels];
                for (int i = 0; i < channels; i++) {
                    mixed[i] = (float) ((1d - weight) * before.getValue()[i] + weight * (double) after.getValue()[i]);
                }
                apply.accept(mixed);
            }
        }
    }

    private static final class Timeline {
        final Map<String, Track> tracks = new LinkedHashMap<>();
        long nextTrack = 1;
        float time;
        float speed = 1;
        boolean playing;
        boolean loop;

        float duration() {
            float duration = 0;
            for (Track track : tracks.values()) {
                if (!track.keyframes.isEmpty()) duration = Math.max(duration, track.keyframes.lastKey());
            }
            return duration;
        }

        void sample(Predicate<Actor> attached) {
            for (Track track : tracks.values()) {
                if (attached.test(track.actor)) track.sample(time);
            }
        }

        void limit() {
            time = Math.min(time, duration());
            if (time >= duration() && (!loop || duration() == 0)) playing = false;
        }

        Map<String, Object> state() {
            return Map.of("duration", duration(), "time", time, "playing", playing,
                    "loop", loop, "speed", speed, "track_count", tracks.size());
        }

        Track track(String id) {
            Track track = tracks.get(id);
            if (track == null) throw new IllegalArgumentException("Unknown timeline track: " + id);
            return track;
        }
    }

    private final Map<Actor, Timeline> timelines = new IdentityHashMap<>();
    private final Function<String, Actor> resolveActor;
    private final Function<Actor, ModelInstance> resolveModel;
    private final Predicate<Actor> attached;

    MediaTimelines(Function<String, Actor> resolveActor, Function<Actor, ModelInstance> resolveModel,
                   Predicate<Actor> attached) {
        this.resolveActor = resolveActor;
        this.resolveModel = resolveModel;
        this.attached = attached;
    }

    Object call(String tool, JsonObject args) {
        Actor owner = resolveActor.apply(string(args, "object_path"));
        Timeline timeline = timelines.get(owner);
        if (timeline == null) {
            timeline = new Timeline();
            if (tool.equals("add_track") || tool.equals("set_timeline_loop") || tool.equals("set_timeline_speed")) {
                timelines.put(owner, timeline);
            }
        }
        return switch (tool) {
            case "list_tracks" -> timeline.tracks.values().stream().map(Track::describe).toList();
            case "add_track" -> add(owner, timeline, args);
            case "set_keyframe" -> set(timeline, args);
            case "get_keyframes" -> {
                Track track = timeline.track(string(args, "track"));
                List<Map<String, Object>> keyframes = new ArrayList<>();
                track.keyframes.forEach((time, value) -> keyframes.add(track.keyframe(time, value)));
                yield keyframes;
            }
            case "remove_track" -> {
                String id = string(args, "track");
                timeline.track(id);
                timeline.tracks.remove(id);
                timeline.limit();
                yield Map.of("removed", id);
            }
            case "remove_keyframe" -> {
                Track track = timeline.track(string(args, "track"));
                float time = time(args, "time");
                if (track.keyframes.remove(time) == null) throw new IllegalArgumentException("No keyframe at that time");
                timeline.limit();
                yield Map.of("removed", time, "track", track.id);
            }
            case "play_timeline" -> {
                float start = nonnegative(number(args, "from_time", 0), "Time");
                if (timeline.tracks.values().stream().allMatch(track -> track.keyframes.isEmpty())) {
                    throw new IllegalArgumentException("Timeline has no keyframes");
                }
                seek(timeline, start);
                timeline.playing = timeline.time < timeline.duration();
                yield timeline.state();
            }
            case "stop_timeline" -> {
                timeline.playing = false;
                yield timeline.state();
            }
            case "seek_timeline" -> {
                seek(timeline, time(args, "time"));
                yield timeline.state();
            }
            case "get_timeline_state" -> timeline.state();
            case "set_timeline_loop" -> {
                timeline.loop = bool(require(args, "loop"));
                timeline.limit();
                yield timeline.state();
            }
            case "set_timeline_speed" -> {
                float speed = number(require(args, "speed"));
                if (speed <= 0) throw new IllegalArgumentException("Timeline speed must be positive");
                timeline.speed = speed;
                yield timeline.state();
            }
            default -> throw new IllegalArgumentException("Unknown timeline tool " + tool);
        };
    }

    private static float time(JsonObject args, String key) {
        return nonnegative(number(require(args, key)), "Time");
    }

    private void seek(Timeline timeline, float seconds) {
        if (seconds > timeline.duration()) throw new IllegalArgumentException("Time exceeds timeline duration");
        timeline.time = seconds;
        timeline.limit();
        timeline.sample(attached);
    }

    private static Object set(Timeline timeline, JsonObject args) {
        Track track = timeline.track(string(args, "track"));
        float time = time(args, "time");
        JsonElement value = require(args, "value");
        float[] values = track.channels == 1 ? new float[]{number(value)} : vector(value, track.channels);
        if (track.type.equals("color") || track.target.endsWith("#alpha") || track.target.equals("alpha")) {
            for (float channel : values) MediaMaterials.unit(channel);
        }
        track.keyframes.put(time, values);
        return track.keyframe(time, values);
    }

    private Object add(Actor owner, Timeline timeline, JsonObject args) {
        String target = string(args, "target");
        int segment = target.lastIndexOf('#');
        Actor actor = segment < 0 ? owner : resolveActor.apply(target.substring(0, segment));
        String property = target.substring(segment + 1);
        String expected;
        int channels;
        Consumer<float[]> apply;
        switch (property) {
            case "position" -> {
                expected = "vector2";
                channels = 2;
                apply = value -> actor.setPosition(value[0], value[1]);
            }
            case "scale" -> {
                expected = "vector2";
                channels = 2;
                apply = value -> actor.setScale(value[0], value[1]);
            }
            case "color" -> {
                expected = "color";
                channels = 4;
                apply = value -> actor.setColor(value[0], value[1], value[2], value[3]);
            }
            case "model_position" -> {
                resolveModel.apply(actor);
                expected = "vector3";
                channels = 3;
                apply = value -> resolveModel.apply(actor).transform.setTranslation(value[0], value[1], value[2]);
            }
            default -> {
                expected = "real";
                channels = 1;
                apply = switch (property) {
                    case "x" -> value -> actor.setX(value[0]);
                    case "y" -> value -> actor.setY(value[0]);
                    case "rotation" -> value -> actor.setRotation(value[0]);
                    case "alpha" -> value -> actor.getColor().a = value[0];
                    default -> throw new IllegalArgumentException("Unknown timeline property: " + property);
                };
            }
        }
        if (!expected.equals(string(args, "track_type"))) {
            throw new IllegalArgumentException(property + " requires a " + expected + " track");
        }
        String id = "track-" + timeline.nextTrack++;
        Track track = new Track(id, target, actor, expected, channels, apply);
        timeline.tracks.put(id, track);
        return track.describe();
    }

    void tick(float delta) {
        timelines.entrySet().removeIf(entry -> !attached.test(entry.getKey()));
        for (Timeline timeline : timelines.values()) {
            timeline.tracks.values().removeIf(track -> !attached.test(track.actor));
            if (!timeline.playing) continue;
            float duration = timeline.duration();
            double elapsed = timeline.time + delta * (double) timeline.speed;
            if (timeline.loop && duration > 0) {
                timeline.time = (float) (elapsed % duration);
            } else {
                timeline.time = (float) Math.min(elapsed, duration);
                timeline.limit();
            }
            timeline.sample(attached);
        }
    }

    List<Actor> boundActors() {
        var actors = java.util.Collections.newSetFromMap(new IdentityHashMap<Actor, Boolean>());
        timelines.forEach((owner, timeline) -> {
            if (!timeline.tracks.isEmpty() || timeline.loop || timeline.speed != 1) actors.add(owner);
            timeline.tracks.values().forEach(track -> actors.add(track.actor));
        });
        return actors.stream().filter(attached).toList();
    }

    void close() {
        timelines.clear();
    }
}
