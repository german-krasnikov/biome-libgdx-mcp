package dev.biome.gdx;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Event;
import com.badlogic.gdx.scenes.scene2d.EventListener;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener.ChangeEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

import static dev.biome.gdx.MediaValues.*;

final class MediaSignals {
    static final class NamedEvent extends Event {
        final String name;
        NamedEvent(String name) { this.name = name; }
    }

    private record Key(Actor source, String signal, Actor target, String method) {}
    private record Connection(Key key, EventListener listener) {}

    private final Map<Actor, Map<String, MediaDomain.SignalCallback>> methods = new IdentityHashMap<>();
    private final Map<Actor, Set<String>> declared = new IdentityHashMap<>();
    private final Map<Key, Connection> connections = new LinkedHashMap<>();
    private final Function<String, Actor> actor;
    private final Function<Actor, String> path;
    private final Predicate<Actor> attached;

    MediaSignals(Function<String, Actor> actor, Function<Actor, String> path, Predicate<Actor> attached) {
        this.actor = actor;
        this.path = path;
        this.attached = attached;
    }

    void declare(Actor source, String signal) {
        validName(signal);
        declared.computeIfAbsent(source, ignored -> new LinkedHashSet<>()).add(signal);
    }

    void bind(Actor target, String method, MediaDomain.SignalCallback callback) {
        validName(method);
        var callbacks = methods.computeIfAbsent(target, ignored -> new LinkedHashMap<>());
        if (callbacks.putIfAbsent(method, callback) != null) {
            throw new IllegalArgumentException("Callback already bound: " + method);
        }
    }

    private static void validName(String name) {
        if (!name.matches("[A-Za-z][A-Za-z0-9_.-]*")) throw new IllegalArgumentException("Invalid event or callback name");
    }

    private Set<String> names(Actor actor) {
        Set<String> names = new LinkedHashSet<>(List.of("change", "click"));
        names.addAll(declared.getOrDefault(actor, Set.of()));
        return names;
    }

    Object call(String tool, JsonObject args) {
        return switch (tool) {
            case "list_signals" -> signals(actor.apply(string(args, "node_path")));
            case "get_connections" -> matching(actor.apply(string(args, "node_path")), string(args, "signal"));
            case "connect_signal" -> connect(key(args));
            case "disconnect_signal" -> disconnect(key(args));
            case "list_signal_callbacks" -> new ArrayList<>(methods.getOrDefault(
                    actor.apply(string(args, "node_path")), Map.of()).keySet());
            case "emit_signal" -> emit(actor.apply(string(args, "node_path")), string(args, "signal"));
            default -> throw new IllegalArgumentException("Unknown signal tool " + tool);
        };
    }

    private Object signals(Actor source) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String signal : names(source)) {
            rows.add(Map.of("name", signal, "dispatchable", !signal.equals("click"),
                    "connection_count", matching(source, signal).size()));
        }
        return rows;
    }

    private List<Map<String, Object>> matching(Actor source, String signal) {
        requireSignal(source, signal);
        return connections.keySet().stream()
                .filter(key -> key.source() == source && key.signal().equals(signal) && attached.test(key.target()))
                .map(this::describe).toList();
    }

    private void requireSignal(Actor source, String name) {
        if (!names(source).contains(name)) throw new IllegalArgumentException("Unregistered signal: " + name);
    }

    private Key key(JsonObject args) {
        Actor source = actor.apply(string(args, "source"));
        String signal = string(args, "signal");
        requireSignal(source, signal);
        Actor target = actor.apply(string(args, "target"));
        return new Key(source, signal, target, string(args, "method"));
    }

    private Map<String, Object> describe(Key key) {
        return Map.of("source", path.apply(key.source()), "signal", key.signal(),
                "target", path.apply(key.target()), "method", key.method());
    }

    private Map<String, Object> connect(Key key) {
        var callback = methods.getOrDefault(key.target(), Map.of()).get(key.method());
        if (callback == null) throw new IllegalArgumentException("Unregistered target callback: " + key.method());
        boolean added = !connections.containsKey(key);
        if (added) {
            EventListener listener = listener(key, callback);
            key.source().addListener(listener);
            connections.put(key, new Connection(key, listener));
        }
        var result = new LinkedHashMap<>(describe(key));
        result.put("connected", added);
        return result;
    }

    private EventListener listener(Key key, MediaDomain.SignalCallback callback) {
        if (key.signal().equals("click")) {
            return new ClickListener() {
                @Override public void clicked(InputEvent event, float x, float y) {
                    if (attached.test(key.source()) && attached.test(key.target())) callback.invoke(key.source(), key.target(), event);
                }
            };
        }
        return event -> {
            boolean matches = key.signal().equals("change") ? event instanceof ChangeEvent
                    : event instanceof NamedEvent named && key.signal().equals(named.name);
            if (matches && event.getTarget() == key.source() && attached.test(key.source()) && attached.test(key.target())) {
                callback.invoke(key.source(), key.target(), event);
            }
            return false;
        };
    }

    private Map<String, Object> disconnect(Key key) {
        Connection connection = connections.remove(key);
        if (connection != null) key.source().removeListener(connection.listener());
        var result = new LinkedHashMap<>(describe(key));
        result.put("disconnected", connection != null);
        return result;
    }

    Map<String, Object> emit(Actor source, String signal) {
        requireSignal(source, signal);
        Event event = switch (signal) {
            case "change" -> new ChangeEvent();
            case "click" -> throw new IllegalArgumentException("Click signals originate from Scene2D input");
            default -> new NamedEvent(signal);
        };
        return Map.of("signal", signal, "cancelled", source.fire(event));
    }

    List<Actor> boundActors() {
        var actors = java.util.Collections.newSetFromMap(new IdentityHashMap<Actor, Boolean>());
        actors.addAll(methods.keySet());
        actors.addAll(declared.keySet());
        connections.keySet().forEach(key -> {
            actors.add(key.source());
            actors.add(key.target());
        });
        return actors.stream().filter(attached).toList();
    }

    void prune() {
        methods.keySet().removeIf(target -> !attached.test(target));
        declared.keySet().removeIf(source -> !attached.test(source));
        var iterator = connections.entrySet().iterator();
        while (iterator.hasNext()) {
            Connection connection = iterator.next().getValue();
            Key key = connection.key();
            if (attached.test(key.source()) && attached.test(key.target())) continue;
            key.source().removeListener(connection.listener());
            iterator.remove();
        }
    }

    void close() {
        for (Connection connection : connections.values()) {
            connection.key().source().removeListener(connection.listener());
        }
        connections.clear();
        methods.clear();
        declared.clear();
    }
}
