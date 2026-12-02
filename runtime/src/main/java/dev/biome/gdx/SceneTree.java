package dev.biome.gdx;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class SceneTree {
    private final Stage stage;
    private final ReferenceQueue<Actor> collected = new ReferenceQueue<>();
    private final Map<ActorReference, String> ids = new HashMap<>();
    private final Map<String, ActorReference> byId = new HashMap<>();

    SceneTree(Stage stage) {
        this.stage = stage;
    }

    private static final class ActorReference extends WeakReference<Actor> {
        final int identity;

        ActorReference(Actor actor, ReferenceQueue<Actor> queue) {
            super(actor, queue);
            identity = System.identityHashCode(actor);
        }

        @Override public int hashCode() {
            return identity;
        }

        @Override public boolean equals(Object other) {
            return this == other || (other instanceof ActorReference reference && get() != null && get() == reference.get());
        }
    }

    private void reap() {
        ActorReference reference;
        while ((reference = (ActorReference) collected.poll()) != null) {
            byId.remove(ids.remove(reference));
        }
    }

    boolean attached(Actor actor) {
        return actor != null && actor.getStage() == stage && actor.isDescendantOf(stage.getRoot());
    }

    String id(Actor actor) {
        if (!attached(actor)) throw new IllegalArgumentException("Actor is outside the live Stage");
        reap();
        ActorReference reference = new ActorReference(actor, collected);
        return ids.computeIfAbsent(reference, unused -> {
            String id = "actor-" + UUID.randomUUID();
            byId.put(id, reference);
            return id;
        });
    }

    Actor find(String locator) {
        if (locator.equals("/")) return stage.getRoot();
        if (locator.startsWith("actor-")) {
            reap();
            ActorReference reference = byId.get(locator);
            Actor actor = reference == null ? null : reference.get();
            return attached(actor) ? actor : null;
        }
        if (!locator.startsWith("/") || locator.endsWith("/")) return null;
        Actor actor = stage.getRoot();
        for (String segment : locator.substring(1).split("/", -1)) {
            if (!(actor instanceof Group group)) return null;
            actor = resolveSegment(group, segment);
            if (actor == null) return null;
        }
        return actor;
    }

    String path(Actor actor) {
        if (!attached(actor)) throw new IllegalArgumentException("Actor is outside the live Stage");
        if (actor == stage.getRoot()) return "/";
        List<String> segments = new ArrayList<>();
        for (Actor part = actor; part != stage.getRoot(); part = part.getParent()) {
            String name = escape(part.getName());
            int count = 0;
            int index = 0;
            for (Actor sibling : part.getParent().getChildren()) {
                if (java.util.Objects.equals(sibling.getName(), part.getName())) {
                    count++;
                    if (sibling == part) index = count;
                }
            }
            segments.add(name + (count > 1 ? "#" + index : ""));
        }
        java.util.Collections.reverse(segments);
        return "/" + String.join("/", segments);
    }

    static List<Actor> children(Actor actor) {
        List<Actor> result = new ArrayList<>();
        if (actor instanceof Group group) {
            for (Actor child : group.getChildren()) result.add(child);
        }
        return result;
    }

    static List<Actor> descendants(Actor actor, int depth) {
        record Visit(Actor actor, int depth) {}
        var pending = new java.util.ArrayDeque<Visit>();
        pending.push(new Visit(actor, 0));
        List<Actor> result = new ArrayList<>();
        while (!pending.isEmpty()) {
            Visit visit = pending.pop();
            if (visit.actor != actor) result.add(visit.actor);
            if (depth < 0 || visit.depth < depth) {
                if (visit.actor instanceof Group group) {
                    for (int i = group.getChildren().size - 1; i >= 0; i--) {
                        pending.push(new Visit(group.getChild(i), visit.depth + 1));
                    }
                }
            }
        }
        return result;
    }

    private static Actor resolveSegment(Group group, String segment) {
        int suffix = segment.lastIndexOf('#');
        String base = suffix == -1 ? segment : segment.substring(0, suffix);
        List<Actor> matches = new ArrayList<>();
        for (Actor child : group.getChildren()) {
            if (escape(child.getName()).equals(base)) matches.add(child);
        }
        if (matches.size() <= 1) return suffix == -1 && matches.size() == 1 ? matches.get(0) : null;
        if (suffix == -1) return null;
        try {
            int index = Integer.parseInt(segment.substring(suffix + 1));
            if (index >= 1 && index <= matches.size() && segment.equals(base + "#" + index)) {
                return matches.get(index - 1);
            }
        } catch (NumberFormatException ignored) {
            // Invalid duplicate-name suffix.
        }
        return null;
    }

    private static String escape(String name) {
        if (name == null) return "~";
        if (name.isEmpty()) return "~empty";
        return URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20").replace(".", "%2E");
    }
}
