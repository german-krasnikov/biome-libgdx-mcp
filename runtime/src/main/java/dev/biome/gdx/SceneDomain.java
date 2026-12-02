package dev.biome.gdx;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

import static dev.biome.gdx.ActorProperties.*;
import static dev.biome.gdx.SceneDocuments.JSON;

/** Render-thread operations on a host-owned libGDX Stage. */
public final class SceneDomain {
    private static final Set<String> EDITS = Set.of("create_node", "delete_node", "instance_scene",
            "rename_node", "reparent_node", "duplicate_node", "set_node_z_index", "set_node_visible",
            "set_node_property", "set_transform", "reset_node_transform");
    // Scene2D removal emits pointer-exit events, whose host callbacks cannot be rolled back.
    private static final Set<String> BATCH_EDITS = Set.of("rename_node", "set_node_z_index",
            "set_node_visible", "set_node_property", "set_transform", "reset_node_transform");
    private static final int HISTORY_LIMIT = 64;
    private static final Set<String> CONTROLS = Set.of("get_scene_info", "save_scene", "open_scene", "undo",
            "redo", "get_selection", "select_node", "clear_selection", "describe_class", "execute_batch",
            "add_actor_action", "get_actor_actions", "clear_actor_actions");
    private final Stage stage;
    private final SceneTree tree;
    private final SceneInspection inspect;
    private final SceneDocuments documents;
    private final ToolCatalog catalog;
    private final Set<Actor> managed = Collections.newSetFromMap(new WeakHashMap<>());
    private final ArrayDeque<Edit> undo = new ArrayDeque<>();
    private final ArrayDeque<Edit> redo = new ArrayDeque<>();
    private Supplier<Map<String, List<String>>> references = Map::of;
    private Supplier<JsonObject> compilation = () -> JSON.toJsonTree(Map.of("state", "unavailable")).getAsJsonObject();
    private String scenePath;
    private String savedRevision;
    private JsonObject savedDocument = SceneDocuments.encode(List.of());
    private String selection;
    private List<Edit> transaction;

    private record Edit(Runnable apply, Runnable revert) {}
    private record BatchItem(String command, JsonObject arguments) {}
    private record Position(Actor actor, int index) {}
    private record Depth(Actor actor, int depth) {}

    public SceneDomain(Stage stage, Path projectRoot, ToolCatalog catalog) {
        this.stage = Objects.requireNonNull(stage);
        this.catalog = Objects.requireNonNull(catalog);
        tree = new SceneTree(stage);
        documents = new SceneDocuments(projectRoot);
        inspect = new SceneInspection(stage, tree, documents, () -> references.get(), () -> compilation.get());
    }

    /** The supplier reports Stage actor IDs or paths mapped to project-relative file references. */
    public void setReferenceSupplier(Supplier<Map<String, List<String>>> supplier) {
        references = Objects.requireNonNull(supplier);
    }

    /** Optional host diagnostics for post-edit verification. */
    public void setCompilationSupplier(Supplier<JsonObject> supplier) {
        compilation = Objects.requireNonNull(supplier);
    }

    /** True when the actor is in this bridge's active Stage tree. */
    public boolean owns(Actor actor) {
        return tree.attached(actor);
    }

    public Actor actor(String path) {
        Actor actor = tree.find(path);
        if (actor == null) throw new ToolException("actor_not_found", "No live Stage actor for " + path);
        return actor;
    }

    public String path(Actor actor) {
        return tree.path(actor);
    }

    public String id(Actor actor) {
        return tree.id(actor);
    }

    public void register(Map<String, Operation> operations) {
        for (String name : EDITS) operations.put(name, args -> dispatch(name, args));
        for (String name : CONTROLS) operations.put(name, args -> dispatch(name, args));
        for (String name : SceneInspection.TOOLS) operations.put(name, args -> dispatch(name, args));
    }

    private JsonObject dispatch(String name, JsonObject arguments) throws IOException {
        Object value = switch (name) {
            case "create_node" -> {
                Actor actor = SceneDocuments.createActor(string(arguments, "node_type", "Actor"));
                actor.setName(name(string(arguments.get("name"))));
                yield add(actor, managedParent(string(arguments, "parent_path", "/")));
            }
            case "delete_node" -> delete(managedActor(arguments));
            case "rename_node" -> property(propertyActor(arguments), "name", arguments.get("new_name"));
            case "reparent_node" -> move(managedActor(arguments), managedParent(string(arguments.get("new_parent"))));
            case "duplicate_node" -> duplicate(editable(arguments), string(arguments, "new_name", ""));
            case "instance_scene" -> instance(string(arguments.get("path")), managedParent(string(arguments, "parent_path", "/")));
            case "set_node_z_index" -> reorder(propertyActor(arguments), integer(arguments.get("index")));
            case "set_node_visible" -> property(propertyActor(arguments), "visible", arguments.get("visible"));
            case "set_node_property" -> property(propertyActor(arguments), string(arguments.get("prop")), arguments.get("value"));
            case "set_transform" -> transform(propertyActor(arguments), object(arguments.get("transform")));
            case "reset_node_transform" -> transform(propertyActor(arguments),
                    JSON.toJsonTree(Map.of("position", List.of(0, 0), "rotation", 0, "scale", List.of(1, 1))).getAsJsonObject());
            case "open_scene" -> open(string(arguments.get("path")));
            case "save_scene" -> save(string(arguments, "path", ""));
            case "get_scene_info" -> sceneInfo();
            case "undo" -> history(undo, redo, false);
            case "redo" -> history(redo, undo, true);
            case "get_selection" -> Map.of("selection", selection != null && tree.find(selection) != null ? List.of(selection) : List.of());
            case "select_node" -> {
                Actor actor = actor(string(arguments.get("path")));
                selection = id(actor);
                yield inspect.summary(actor);
            }
            case "clear_selection" -> {
                selection = null;
                yield Map.of("selection", List.of());
            }
            case "describe_class" -> describeClass(string(arguments.get("class_name")));
            case "execute_batch" -> batch(arguments.get("commands"));
            case "add_actor_action" -> addAction(editable(arguments), arguments);
            case "get_actor_actions" -> actionList(actor(string(arguments.get("path"))));
            case "clear_actor_actions" -> clearActions(editable(arguments));
            default -> inspect.run(name, arguments);
        };
        return value instanceof JsonObject json ? json : JSON.toJsonTree(value).getAsJsonObject();
    }

    private Actor editable(JsonObject arguments) {
        Actor actor = mutableActor(arguments);
        requirePlain(actor);
        return actor;
    }

    private Actor managedActor(JsonObject arguments) {
        Actor actor = editable(arguments);
        if (!managed.contains(actor)) throw new IllegalArgumentException("Structural edits require a managed scene actor");
        return actor;
    }

    private Actor propertyActor(JsonObject arguments) {
        Actor actor = mutableActor(arguments);
        if (transaction == null && (actor.getClass() == Image.class || actor.getClass() == Label.class)) return actor;
        requirePlain(actor);
        return actor;
    }

    private Actor mutableActor(JsonObject arguments) {
        Actor actor = actor(string(arguments.get("path")));
        if (actor == stage.getRoot()) throw new IllegalArgumentException("Stage root is controlled by the host");
        return actor;
    }

    private static void requirePlain(Actor actor) {
        if (actor.getClass() != Actor.class && actor.getClass() != Group.class)
            throw new IllegalArgumentException("Editing is supported for plain Scene2D Actors and Groups");
    }

    private Group parent(String locator) {
        Actor actor = actor(locator);
        if (actor.getClass() != Group.class) throw new IllegalArgumentException("Expected a plain Scene2D Group parent");
        return (Group) actor;
    }

    private Group managedParent(String locator) {
        Group group = parent(locator);
        requireManagedParent(group);
        return group;
    }

    private void requireManagedParent(Group group) {
        if (group != stage.getRoot() && !managed.contains(group))
            throw new IllegalArgumentException("New managed content requires a managed Group or the Stage root");
    }

    private Group attachedParent(Actor actor) {
        if (!tree.attached(actor) || actor.getParent() == null) throw new IllegalArgumentException("Actor is outside the live Stage");
        return parent(id(actor.getParent()));
    }

    private Map<String, Object> add(Actor actor, Group parent) {
        markManaged(actor);
        int index = parent.getChildren().size;
        record(new Edit(() -> attach(parent, actor, index), () -> detach(parent, actor)));
        return inspect.summary(actor);
    }

    private void markManaged(Actor root) {
        managed.add(root);
        managed.addAll(SceneTree.descendants(root, -1));
    }

    private void attach(Group parent, Actor actor, int index) {
        if (!tree.attached(parent) || actor.getParent() != null)
            throw new ToolException("history_conflict", "Actor or parent changed outside this edit");
        requireManagedParent(parent);
        requireManagedSubtree(actor);
        validatePlacement(parent, actor, true);
        parent.addActorAt(index, actor);
    }

    private void validatePlacement(Group parent, Actor root, boolean adding) {
        int initialDepth = 0;
        for (Actor ancestor = parent; ancestor != stage.getRoot(); ancestor = ancestor.getParent()) initialDepth++;
        ArrayDeque<Depth> pending = new ArrayDeque<>();
        pending.push(new Depth(root, initialDepth));
        long count = adding ? managed.stream().filter(tree::attached).count() : 0;
        while (!pending.isEmpty()) {
            Depth current = pending.pop();
            if (++count > SceneDocuments.MAX_NODES || current.depth() > SceneDocuments.MAX_DEPTH)
                throw new IllegalArgumentException("Placement would exceed managed scene limits of 4096 actors or depth 64");
            for (Actor child : SceneTree.children(current.actor())) pending.push(new Depth(child, current.depth() + 1));
        }
    }

    private void detach(Group parent, Actor actor) {
        checkDetach(parent, actor);
        parent.removeActor(actor, false);
    }

    private void checkDetach(Group parent, Actor actor) {
        if (!tree.attached(parent) || actor.getParent() != parent)
            throw new ToolException("history_conflict", "Actor or parent changed outside this edit");
        requireManagedParent(parent);
        requireManagedSubtree(actor);
        requireUnfocused(actor);
        requireNoReferences(actor);
        requireSafeRemoval(actor);
    }

    private void requireSafeRemoval(Actor actor) {
        if (stage.getClass() != Stage.class) {
            throw new ToolException("scene_callback_conflict", "A custom Stage can run host callbacks during actor removal");
        }
        // Group removal fires a native pointer exit event even with unfocus disabled.
        for (Actor ancestor = actor; ancestor != null; ancestor = ancestor.getParent()) {
            if (ancestor.getListeners().size != 0 || ancestor.getCaptureListeners().size != 0) {
                throw new ToolException("scene_callback_conflict", "Actor removal can run host listeners on the actor or its ancestors");
            }
        }
    }

    private void requireUnfocused(Actor actor) {
        List<Actor> subtree = SceneTree.descendants(actor, -1);
        subtree.add(actor);
        for (Actor child : subtree) {
            if (child.hasKeyboardFocus() || child.hasScrollFocus() || child.isTouchFocusTarget() || child.isTouchFocusListener()) {
                throw new IllegalArgumentException("Cannot detach an actor subtree with active Stage focus");
            }
        }
    }

    private Map<String, Object> delete(Actor actor) {
        requireManagedSubtree(actor);
        Map<String, Object> result = inspect.summary(actor);
        Group parent = attachedParent(actor);
        int index = actor.getZIndex();
        record(new Edit(() -> detach(parent, actor), () -> attach(parent, actor, index)));
        return result;
    }

    private Map<String, Object> duplicate(Actor actor, String name) {
        requireNoReferences(actor);
        Actor copy = SceneDocuments.copy(actor);
        if (!name.isEmpty()) copy.setName(name(name));
        Group source = attachedParent(actor);
        Group destination = managed.contains(source) ? source : parent("/");
        return add(copy, destination);
    }

    private void requireManagedSubtree(Actor root) {
        for (Actor child : SceneTree.descendants(root, -1)) {
            if (!managed.contains(child)) throw new IllegalArgumentException("Cannot structurally edit a subtree containing host-owned actors");
        }
    }

    private Map<String, Object> move(Actor actor, Group destination) {
        requireManagedSubtree(actor);
        Group source = attachedParent(actor);
        if (destination.isDescendantOf(actor)) throw new IllegalArgumentException("Cannot create a Stage hierarchy cycle");
        if (source != destination) {
            int oldIndex = actor.getZIndex();
            int newIndex = destination.getChildren().size;
            record(new Edit(() -> moveAt(actor, source, destination, newIndex),
                    () -> moveAt(actor, destination, source, oldIndex)));
        }
        return inspect.summary(actor);
    }

    private void moveAt(Actor actor, Group source, Group destination, int index) {
        if (!tree.attached(source) || !tree.attached(destination) || actor.getParent() != source
                || destination.isDescendantOf(actor)) {
            throw new ToolException("history_conflict", "Actor or parent changed outside this edit");
        }
        requireManagedParent(source);
        requireManagedParent(destination);
        requireManagedSubtree(actor);
        validatePlacement(destination, actor, false);
        requireSafeRemoval(actor);
        destination.addActorAt(index, actor);
    }

    private Map<String, Object> reorder(Actor actor, int index) {
        Group parent = attachedParent(actor);
        int previous = actor.getZIndex();
        if (index < 0 || index >= parent.getChildren().size) throw new IllegalArgumentException("Sibling index is out of bounds");
        if (previous != index) record(new Edit(() -> reorderAt(actor, parent, index), () -> reorderAt(actor, parent, previous)));
        return inspect.summary(actor);
    }

    private void reorderAt(Actor actor, Group parent, int index) {
        if (!tree.attached(parent) || actor.getParent() != parent || index >= parent.getChildren().size)
            throw new ToolException("history_conflict", "Actor or sibling order changed outside this edit");
        actor.setZIndex(index);
    }

    private Map<String, Object> property(Actor actor, String key, JsonElement value) {
        JsonObject properties = new JsonObject();
        properties.add(key, value);
        editProperties(actor, properties);
        Map<String, Object> result = inspect.summary(actor);
        result.put("property", key);
        result.put("value", read(actor, key));
        return result;
    }

    private Map<String, Object> transform(Actor actor, JsonObject transform) {
        if (!TRANSFORM_FIELDS.containsAll(transform.keySet())) throw new IllegalArgumentException("Unknown transform field");
        editProperties(actor, transform);
        return readAll(actor, TRANSFORM_FIELDS);
    }

    private void editProperties(Actor actor, JsonObject properties) {
        List<Runnable> updates = new ArrayList<>();
        List<Runnable> restores = new ArrayList<>();
        properties.entrySet().forEach(entry -> {
            String key = entry.getKey();
            JsonElement previous = JSON.toJsonTree(read(actor, key));
            Runnable update = edit(actor, key, entry.getValue());
            if (!previous.equals(entry.getValue())) {
                updates.add(update);
                restores.add(edit(actor, key, previous));
            }
        });
        if (!updates.isEmpty()) record(new Edit(() -> applyProperties(actor, updates), () -> applyProperties(actor, restores)));
    }

    private void applyProperties(Actor actor, List<Runnable> writes) {
        if (!tree.attached(actor)) throw new ToolException("history_conflict", "Actor left the live Stage after this edit");
        writes.forEach(Runnable::run);
    }

    private void record(Edit edit) {
        edit.apply().run();
        if (transaction == null) push(edit);
        else transaction.add(edit);
    }

    private void push(Edit edit) {
        undo.addFirst(edit);
        if (undo.size() > HISTORY_LIMIT) undo.removeLast();
        redo.clear();
    }

    private Map<String, Object> history(ArrayDeque<Edit> from, ArrayDeque<Edit> to, boolean retry) {
        Edit edit = from.peekFirst();
        if (edit != null) {
            (retry ? edit.apply() : edit.revert()).run();
            from.removeFirst();
            to.addFirst(edit);
        }
        return Map.of("changed", edit != null, "undo_depth", undo.size(), "redo_depth", redo.size());
    }

    private JsonObject batch(JsonElement commandsInput) throws IOException {
        if (commandsInput == null || !commandsInput.isJsonArray())
            throw new IllegalArgumentException("Expected a list of batch commands");
        JsonArray commands = commandsInput.getAsJsonArray();
        if (commands.size() > 64) throw new IllegalArgumentException("Batch supports up to 64 commands");
        List<BatchItem> items = new ArrayList<>();
        for (JsonElement element : commands) {
            JsonObject entry = object(element);
            if (!Set.of("cmd", "args").containsAll(entry.keySet())) throw new IllegalArgumentException("Unexpected batch command key");
            String name = string(entry.get("cmd"));
            if (!BATCH_EDITS.contains(name) && !SceneInspection.BATCH_QUERIES.contains(name))
                throw new IllegalArgumentException("Unsupported batch command " + name);
            JsonObject arguments = entry.has("args") ? object(entry.get("args")) : new JsonObject();
            items.add(new BatchItem(name, catalog.validate(name, arguments)));
        }
        JsonArray results = new JsonArray();
        List<Edit> edits = new ArrayList<>();
        transaction = edits;
        try {
            for (BatchItem item : items) results.add(dispatch(item.command(), item.arguments()));
        } catch (IOException | RuntimeException error) {
            for (int i = edits.size() - 1; i >= 0; i--) {
                try {
                    edits.get(i).revert().run();
                } catch (RuntimeException rollback) {
                    error.addSuppressed(rollback);
                    throw new ToolException("batch_rollback_failed", "An external Stage change interrupted rollback");
                }
            }
            int failed = results.size();
            throw new ToolException("batch_failed", "Command " + failed + " (" + items.get(failed).command()
                    + ") failed and prior edits were reversed: " + error.getMessage());
        } finally {
            transaction = null;
        }
        if (!edits.isEmpty()) push(new Edit(() -> replay(edits, true), () -> replay(edits, false)));
        JsonObject result = new JsonObject();
        result.add("results", results);
        result.addProperty("count", results.size());
        return result;
    }

    private void replay(List<Edit> edits, boolean forward) {
        List<Edit> applied = new ArrayList<>();
        try {
            for (int i = 0; i < edits.size(); i++) {
                Edit edit = edits.get(forward ? i : edits.size() - 1 - i);
                (forward ? edit.apply() : edit.revert()).run();
                applied.add(edit);
            }
        } catch (RuntimeException failure) {
            for (int i = applied.size() - 1; i >= 0; i--) {
                Edit edit = applied.get(i);
                (forward ? edit.revert() : edit.apply()).run();
            }
            throw failure;
        }
    }

    private Map<String, Object> instance(String path, Group parent) throws IOException {
        Group instance = new Group();
        String filename = Path.of(documents.scenePath(path)).getFileName().toString();
        instance.setName(name(filename.substring(0, filename.length() - ".scene2d.json".length())));
        documents.read(path).actors().forEach(instance::addActor);
        return add(instance, parent);
    }

    private List<Position> managedPositions() {
        List<Position> roots = new ArrayList<>();
        for (Actor actor : SceneTree.descendants(stage.getRoot(), -1)) {
            if (managed.contains(actor) && actor.getParent() == stage.getRoot()) {
                roots.add(new Position(actor, actor.getZIndex()));
            } else if (managed.contains(actor) != managed.contains(actor.getParent()) && actor.getParent() != stage.getRoot()) {
                throw new IllegalArgumentException("Managed scene subtrees cannot be mixed with host-owned content");
            }
        }
        return roots;
    }

    private void requireNoReferences(Actor actor) {
        Map<String, List<String>> attached = references.get();
        List<Actor> subtree = SceneTree.descendants(actor, -1);
        subtree.add(actor);
        for (Actor child : subtree) {
            if (attached.containsKey(id(child)) || attached.containsKey(path(child))) {
                throw new IllegalArgumentException("Scene operation cannot detach or copy actors with runtime resource attachments");
            }
        }
    }

    private JsonObject managedDocument(List<Position> positions) {
        List<Actor> actors = positions.stream().map(Position::actor).toList();
        actors.forEach(this::requireNoReferences);
        return SceneDocuments.encode(actors);
    }

    private Map<String, Object> sceneInfo() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("path", scenePath);
        result.put("scope", "managed_root_subtrees");
        try {
            result.put("dirty", !managedDocument(managedPositions()).equals(savedDocument));
        } catch (IllegalArgumentException error) {
            result.put("dirty", true);
            result.put("save_blocker", error.getMessage());
        }
        return result;
    }

    private Map<String, Object> save(String path) throws IOException {
        if (path.isEmpty()) {
            if (scenePath == null) throw new IllegalArgumentException("Supply a project-relative scene path");
            path = scenePath;
        }
        String resolved = documents.scenePath(path);
        JsonObject document = managedDocument(managedPositions());
        savedRevision = documents.write(resolved, document, resolved.equals(scenePath) ? savedRevision : null);
        scenePath = resolved;
        savedDocument = document;
        return sceneInfo();
    }

    private Map<String, Object> open(String path) throws IOException {
        String resolved = documents.scenePath(path);
        List<Position> previous = managedPositions();
        if (!managedDocument(previous).equals(savedDocument))
            throw new ToolException("scene_dirty", "Save managed Stage edits before opening a scene document");
        var next = documents.read(resolved);
        JsonObject nextDocument = SceneDocuments.encode(next.actors());
        Group root = parent("/");
        // Validate every removal before touching the Stage.
        for (Position position : previous) checkDetach(root, position.actor());
        for (Position position : previous) root.removeActor(position.actor(), false);
        for (Actor actor : next.actors()) {
            markManaged(actor);
            root.addActor(actor);
        }
        scenePath = resolved;
        savedRevision = next.revision();
        savedDocument = nextDocument;
        if (selection != null && tree.find(selection) == null) selection = null;
        undo.clear();
        redo.clear();
        return sceneInfo();
    }

    private Map<String, Object> describeClass(String className) {
        Class<?> type = List.of(Actor.class, Group.class, Image.class, Label.class).stream()
                .filter(candidate -> className.equals(candidate.getName()) || className.equals(candidate.getSimpleName()))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Unknown allowlisted Scene2D class"));
        List<String> properties = new ArrayList<>(FIELDS);
        if (type == Group.class) properties.add("group_transform");
        if (type == Label.class) properties.add("text");
        return Map.of("class_name", type.getName(), "name", type.getSimpleName(), "properties", properties,
                "can_have_children", type == Group.class, "creatable", type == Actor.class || type == Group.class);
    }

    private Map<String, Object> addAction(Actor actor, JsonObject args) {
        float duration = number(args.get("duration"));
        if (duration < 0 || duration > 3600) throw new IllegalArgumentException("Action duration must be in [0, 3600]");
        String type = string(args.get("action"));
        JsonElement value = args.get("value");
        switch (type) {
            case "move_to" -> {
                float[] target = vector(value, 2);
                actor.addAction(Actions.moveTo(target[0], target[1], duration));
            }
            case "scale_to" -> {
                float[] target = vector(value, 2);
                actor.addAction(Actions.scaleTo(target[0], target[1], duration));
            }
            case "rotate_to" -> actor.addAction(Actions.rotateTo(number(value), duration));
            case "fade_to" -> {
                float alpha = number(value);
                if (alpha < 0 || alpha > 1) throw new IllegalArgumentException("Alpha must be in [0, 1]");
                actor.addAction(Actions.alpha(alpha, duration));
            }
            default -> throw new IllegalArgumentException("Unsupported Scene2D action " + type);
        }
        return actionList(actor);
    }

    private Map<String, Object> clearActions(Actor actor) {
        if (!managed.contains(actor)) throw new IllegalArgumentException("Only managed actors' actions can be cleared");
        actor.clearActions();
        return actionList(actor);
    }

    private Map<String, Object> actionList(Actor actor) {
        List<String> types = new ArrayList<>();
        for (var action : actor.getActions()) types.add(action.getClass().getSimpleName());
        return Map.of("id", id(actor), "actions", types);
    }
}
