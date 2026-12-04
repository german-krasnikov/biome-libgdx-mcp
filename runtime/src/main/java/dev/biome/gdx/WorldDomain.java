package dev.biome.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.environment.BaseLight;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight;
import com.badlogic.gdx.graphics.g3d.environment.PointLight;
import com.badlogic.gdx.graphics.g3d.environment.SpotLight;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.badlogic.gdx.math.collision.Ray;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static dev.biome.gdx.MediaValues.*;
import static dev.biome.gdx.WorldOptics.*;
import static dev.biome.gdx.WorldTransforms.coordinates;

/** Native 3D world owned by the host application's render thread. */
public final class WorldDomain implements AutoCloseable {
    private static final String MAIN_CAMERA = "main";
    private static final String FORMAT = "biome.scene3d";
    private static final int MAX_OBJECTS = 4096;
    private static final int MAX_DEPTH = 64;
    private static final Set<String> PRIMITIVES = Set.of("box", "sphere", "cylinder", "cone", "group");
    private static final Set<String> DOCUMENT_FIELDS = Set.of("format", "version", "objects");
    private static final Set<String> OBJECT_FIELDS = Set.of("id", "name", "primitive", "size", "parent_id", "matrix", "color");
    private final ChildPages childPages = new ChildPages();
    private final Thread owner = Thread.currentThread();
    private final PerspectiveCamera activeCamera;
    private final Environment environment;
    private final SceneDocuments documents;
    private final Map<String, Entity> objects = new LinkedHashMap<>();
    private final Map<String, PerspectiveCamera> cameras = new LinkedHashMap<>();
    private final Map<String, BaseLight<?>> lights = new LinkedHashMap<>();
    private String scenePath;
    private String savedRevision;
    private JsonObject savedDocument = document(new JsonArray());
    private boolean closed;

    private record Primitive(String kind, Vector3 size) {}
    private record SceneObject(String id, String name, Primitive primitive, String parent, Matrix4 local, Color color) {}

    private static final class Entity {
        final String id;
        final Primitive primitive;
        final Model ownedModel;
        final ModelInstance instance;
        final Matrix4 local;
        final Matrix4 world = new Matrix4();
        String name;
        Entity parent;

        Entity(String id, String name, Primitive primitive, Model ownedModel, ModelInstance instance, Matrix4 local) {
            this.id = id;
            this.name = name;
            this.primitive = primitive;
            this.ownedModel = ownedModel;
            this.instance = instance;
            this.local = local;
        }

        boolean managed() {
            return primitive != null;
        }

        void dispose() {
            if (ownedModel != null) ownedModel.dispose();
        }
    }

    public WorldDomain(Path project, PerspectiveCamera camera, Environment environment) throws IOException {
        this.activeCamera = Objects.requireNonNull(camera);
        this.environment = Objects.requireNonNull(environment);
        // The budget covers MAX_OBJECTS records with fully escaped names and maximum-length IDs.
        this.documents = new SceneDocuments(project.toRealPath(), ".scene3d.json", 12);
        cameras.put(MAIN_CAMERA, camera);
    }

    /** Register a host-owned instance and let this domain manage its transform, initially interpreted as local. */
    public void registerModel(String id, String name, ModelInstance instance, String parentId) {
        checkOpen();
        checkCapacity();
        id = identifier(id);
        if (objects.containsKey(id) || objects.values().stream().anyMatch(entity -> entity.instance == instance)) {
            throw new IllegalArgumentException("Model ID and instance must be unique");
        }
        var entity = new Entity(id, name(name), null, null, Objects.requireNonNull(instance),
                WorldTransforms.validate(new Matrix4(instance.transform)));
        entity.parent = parentId == null || parentId.isEmpty() ? null : entity(parentId);
        if (entity.parent != null && entity.parent.managed()) {
            throw new IllegalArgumentException("Host models must remain outside managed subtrees");
        }
        checkPlacement(entity, entity.parent);
        sync(entity);
        objects.put(id, entity);
    }

    public void registerCamera(String id, PerspectiveCamera camera) {
        checkOpen();
        if (cameras.putIfAbsent(identifier(id), Objects.requireNonNull(camera)) != null) {
            throw new IllegalArgumentException("Camera ID must be unique");
        }
    }

    /** Register a host light and add it to the environment rendered by this domain. */
    public void registerLight(String id, BaseLight<?> light) {
        checkOpen();
        id = identifier(id);
        if (!(light instanceof DirectionalLight || light instanceof PointLight || light instanceof SpotLight)) {
            throw new IllegalArgumentException("Expected DirectionalLight, PointLight or SpotLight");
        }
        if (lights.containsKey(id) || lights.values().stream().anyMatch(existing -> existing == light)) {
            throw new IllegalArgumentException("Light ID and instance must be unique");
        }
        environment.add(light);
        lights.put(id, light);
    }

    /** Draw registered and managed native model instances. The host owns the batch and clears the framebuffer. */
    public void render(ModelBatch batch) {
        checkOpen();
        batch.begin(activeCamera);
        try {
            for (Entity entity : objects.values()) {
                if (entity.instance != null) batch.render(entity.instance, environment);
            }
        } finally {
            batch.end();
        }
    }

    static Map<String, Operation> operations(WorldDomain world) {
        var operations = new LinkedHashMap<String, Operation>();
        for (String name : List.of(
                "get_world_tree", "inspect_world_object", "create_world_primitive", "rename_world_object",
                "remove_world_object", "reparent_world_object", "get_world_transform", "set_world_transform",
                "get_world_material", "set_world_material", "list_world_cameras", "set_world_camera",
                "list_world_lights", "set_world_light", "get_world_bounds", "project_world_point",
                "pick_world_object", "get_world_scene_info", "validate_world_scene", "save_world_scene",
                "open_world_scene")) {
            operations.put(name, args -> {
                if (world == null) throw new ToolException("world_unavailable", "This host has no registered 3D world");
                world.checkOpen();
                return world.dispatch(name, args);
            });
        }
        return Collections.unmodifiableMap(operations);
    }

    public Map<String, Operation> operations() {
        return operations(this);
    }

    private JsonObject dispatch(String command, JsonObject args) throws IOException {
        return switch (command) {
            case "get_world_tree" -> tree(args);
            case "inspect_world_object" -> inspect(entity(args));
            case "create_world_primitive" -> create(args);
            case "rename_world_object" -> rename(entity(args), string(args, "name"));
            case "remove_world_object" -> remove(entity(args));
            case "reparent_world_object" -> reparent(entity(args), parent(args),
                    !args.has("preserve_world") || bool(args.get("preserve_world")));
            case "get_world_transform" -> transform(entity(args), space(args));
            case "set_world_transform" -> setTransform(entity(args), args);
            case "get_world_material" -> materials(entity(args));
            case "set_world_material" -> setMaterial(entity(args), integer(args, "slot", 0), color(require(args, "color")));
            case "list_world_cameras" -> cameraList();
            case "set_world_camera" -> setCamera(string(args, "id"), args);
            case "list_world_lights" -> lightList();
            case "set_world_light" -> setLight(string(args, "id"), args);
            case "get_world_bounds" -> bounds(entity(args));
            case "project_world_point" -> project(vector3(require(args, "point")), cameraId(args));
            case "pick_world_object" -> pick(number(require(args, "x")), number(require(args, "y")), cameraId(args));
            case "get_world_scene_info" -> sceneInfo();
            case "validate_world_scene" -> validateScene(string(args, "path"));
            case "save_world_scene" -> saveScene(optionalString(args, "path", ""));
            case "open_world_scene" -> openScene(string(args, "path"));
            default -> throw new IllegalStateException("Unknown world operation " + command);
        };
    }

    private List<Entity> children(Entity parent) {
        return objects.values().stream().filter(entity -> entity.parent == parent).toList();
    }

    private JsonObject metadata(Entity entity, int childCount) {
        var result = new JsonObject();
        result.addProperty("id", entity.id);
        result.addProperty("name", entity.name);
        result.addProperty("parent_id", entity.parent == null ? null : entity.parent.id);
        result.addProperty("primitive", entity.managed() ? entity.primitive.kind : null);
        result.addProperty("managed", entity.managed());
        result.addProperty("children_count", childCount);
        return result;
    }

    private record TreeRow(Entity entity, int depth) {}

    private JsonObject tree(JsonObject args) {
        String format = optionalString(args, "format", "json");
        if (!Set.of("json", "text", "summary").contains(format)) {
            throw new IllegalArgumentException("Expected json, text or summary tree format");
        }
        int depth = integer(args, "depth", -1);
        int limit = integer(args, "max_nodes", 250);
        if (depth < -1 || depth > MAX_DEPTH || limit < 1 || limit > MAX_OBJECTS) {
            throw new IllegalArgumentException("Expected depth in [-1, 64] and max_nodes in [1, 4096]");
        }
        String rootId = optionalString(args, "root_id", "");
        Entity root = rootId.isEmpty() ? null : entity(rootId);
        Map<Entity, List<Entity>> children = new LinkedHashMap<>();
        for (Entity entity : objects.values()) {
            children.computeIfAbsent(entity.parent, ignored -> new ArrayList<>()).add(entity);
        }
        boolean childrenOnly = args.has("children_only") && bool(args.get("children_only"));
        String cursor = optionalString(args, "cursor", "");
        if (childrenOnly) {
            if (depth != -1) throw new IllegalArgumentException("children_only requires the default depth (-1)");
            return childPage(children, root, rootId, format, limit, cursor, args.has("include_ids") && bool(args.get("include_ids")));
        }
        if (!cursor.isEmpty()) throw new IllegalArgumentException("cursor requires children_only");
        List<Entity> roots = root == null ? children.getOrDefault(null, List.of()) : List.of(root);
        var scan = new TreeScan();
        scan.visit(roots, children, 0, depth, limit, true);
        boolean depthLimited = scan.eligible < scan.total;
        boolean nodeLimited = scan.rows.size() < scan.eligible;
        var result = new JsonObject();
        if (format.equals("text")) {
            var text = new StringBuilder("3D world [" + scan.total + " objects]");
            boolean includeIds = args.has("include_ids") && bool(args.get("include_ids"));
            for (TreeRow row : scan.rows) {
                appendTreeLine(text, row.entity, row.depth, includeIds);
            }
            if (depthLimited || nodeLimited) {
                text.append("\n… ").append(scan.total - scan.rows.size()).append(" objects omitted");
            }
            result.addProperty("format", format);
            result.addProperty("text", text.toString());
        } else {
            result.addProperty("count", scan.total);
            result.addProperty("eligible_count", scan.eligible);
            if (format.equals("json")) {
                var items = new JsonArray();
                for (TreeRow row : scan.rows) {
                    items.add(metadata(row.entity, children.getOrDefault(row.entity, List.of()).size()));
                }
                result.add("objects", items);
            } else {
                result.addProperty("root_id", rootId.isEmpty() ? null : rootId);
                result.addProperty("root_count", roots.size());
                result.addProperty("managed_count", scan.managed);
            }
        }
        result.addProperty("truncated", depthLimited || nodeLimited);
        if (depthLimited || nodeLimited) {
            var limits = new JsonObject();
            var reasons = new JsonArray();
            if (depthLimited) reasons.add("depth");
            if (nodeLimited) reasons.add("max_nodes");
            limits.add("reasons", reasons);
            limits.addProperty("root_id", rootId);
            limits.addProperty("depth", depth);
            limits.addProperty("max_nodes", limit);
            var resumeRoots = new JsonArray();
            java.util.stream.Stream.concat(scan.nodeRoots.stream(), scan.depthRoots.stream())
                    .limit(ChildPages.MAX_RESUME_ROOTS).forEach(resumeRoots::add);
            if (scan.nodeRoots.size() + scan.depthRoots.size() > ChildPages.MAX_RESUME_ROOTS) {
                limits.addProperty("resume_roots_truncated", true);
            }
            limits.add("resume_roots", resumeRoots);
            result.add("tree_limits", limits);
        }
        return result;
    }

    private JsonObject childPage(Map<Entity, List<Entity>> children, Entity root, String rootId,
                                 String format, int size, String cursor, boolean includeIds) {
        var siblings = children.getOrDefault(root, List.of());
        var page = childPages.slice(rootId, siblings.size(), size, cursor, i -> siblings.get(i).id);
        var result = new JsonObject();
        result.addProperty("count", siblings.size());
        result.addProperty("truncated", !page.nextCursor().isEmpty());
        if (!page.nextCursor().isEmpty()) result.addProperty("next_cursor", page.nextCursor());
        if (format.equals("text")) {
            var text = new StringBuilder("3D children [" + siblings.size() + " objects]");
            for (int i = page.start(); i < page.end(); i++) appendTreeLine(text, siblings.get(i), 0, includeIds);
            result.addProperty("format", format);
            result.addProperty("text", text.toString());
        } else if (format.equals("json")) {
            var rows = new JsonArray();
            for (int i = page.start(); i < page.end(); i++) {
                Entity entity = siblings.get(i);
                rows.add(metadata(entity, children.getOrDefault(entity, List.of()).size()));
            }
            result.add("objects", rows);
        }
        return result;
    }

    private static void appendTreeLine(StringBuilder text, Entity entity, int depth, boolean includeIds) {
        // JSON quoting keeps arbitrary names on one line.
        text.append('\n').append("  ".repeat(depth)).append(new com.google.gson.JsonPrimitive(entity.name));
        if (includeIds) text.append(" [").append(entity.id).append(']');
    }

    private static final class TreeScan {
        private final List<TreeRow> rows = new ArrayList<>();
        private final Set<String> depthRoots = new java.util.LinkedHashSet<>();
        private final Set<String> nodeRoots = new java.util.LinkedHashSet<>();
        private int total;
        private int eligible;
        private int managed;

        private void visit(List<Entity> entries, Map<Entity, List<Entity>> children, int depth,
                           int maxDepth, int limit, boolean parentShown) {
            for (Entity entity : entries) {
                total++;
                if (entity.managed()) managed++;
                boolean inDepth = maxDepth == -1 || depth <= maxDepth;
                if (inDepth) eligible++;
                boolean shown = inDepth && rows.size() < limit;
                if (shown) rows.add(new TreeRow(entity, depth));
                if (!shown && parentShown) {
                    String parentId = entity.parent == null ? "" : entity.parent.id;
                    (inDepth ? nodeRoots : depthRoots).add(parentId);
                }
                visit(children.getOrDefault(entity, List.of()), children, depth + 1, maxDepth, limit, shown);
            }
        }
    }

    private JsonObject inspect(Entity entity) {
        var result = metadata(entity, children(entity).size());
        result.add("local_transform", transform(entity, "local"));
        result.add("world_transform", transform(entity, "world"));
        return result;
    }

    private JsonObject create(JsonObject args) {
        checkCapacity();
        String id = "world-" + UUID.randomUUID();
        Entity parent = parent(args);
        Primitive primitive = primitive(string(args, "primitive"), optionalVector(args, "size"));
        var data = new SceneObject(id, name(string(args, "name")), primitive, null, new Matrix4(), new Color(Color.WHITE));
        var entity = instantiate(data, parent);
        objects.put(id, entity);
        return metadata(entity, 0);
    }

    private static Primitive primitive(String type, Vector3 size) {
        if (!PRIMITIVES.contains(type)) {
            throw new IllegalArgumentException("Expected box, sphere, cylinder, cone or group");
        }
        if (size == null) size = new Vector3(1, 1, 1);
        positive(size, "Primitive dimensions");
        if (size.x > 10_000 || size.y > 10_000 || size.z > 10_000) {
            throw new IllegalArgumentException("Primitive dimensions must be at most 10000");
        }
        return new Primitive(type, size);
    }

    private Entity instantiate(SceneObject data, Entity parent) {
        var prototype = new Entity(data.id, data.name, data.primitive, null, null, data.local);
        checkPlacement(prototype, parent);
        Vector3 size = data.primitive.size;
        String type = data.primitive.kind;
        Model model = null;
        if (!type.equals("group")) {
            Material material = new Material("diffuse", ColorAttribute.createDiffuse(data.color));
            long attributes = VertexAttributes.Usage.Position | VertexAttributes.Usage.Normal;
            var builder = new ModelBuilder();
            model = switch (type) {
                case "box" -> builder.createBox(size.x, size.y, size.z, material, attributes);
                case "sphere" -> builder.createSphere(size.x, size.y, size.z, 24, 16, material, attributes);
                case "cylinder" -> builder.createCylinder(size.x, size.y, size.z, 24, material, attributes);
                case "cone" -> builder.createCone(size.x, size.y, size.z, 24, material, attributes);
                default -> throw new IllegalStateException("Unexpected primitive " + type);
            };
        }
        try {
            var entity = new Entity(data.id, data.name, data.primitive, model,
                    model == null ? null : new ModelInstance(model), data.local);
            entity.parent = parent;
            sync(entity);
            return entity;
        } catch (RuntimeException error) {
            if (model != null) model.dispose();
            throw error;
        }
    }

    private JsonObject rename(Entity entity, String name) {
        entity.name = name(name);
        return metadata(entity, children(entity).size());
    }

    private JsonObject remove(Entity entity) {
        if (!entity.managed()) throw new IllegalArgumentException("Only managed 3D objects can be removed");
        int removed = 0;
        var iterator = objects.values().iterator();
        while (iterator.hasNext()) {
            Entity candidate = iterator.next();
            if (atOrBelow(candidate, entity)) {
                iterator.remove();
                candidate.dispose();
                removed++;
            }
        }
        var result = new JsonObject();
        result.addProperty("id", entity.id);
        result.addProperty("removed", removed);
        return result;
    }

    private JsonObject reparent(Entity entity, Entity parent, boolean preserveWorld) {
        if (entity.parent == parent) return inspect(entity);
        if (parent != null && parent.managed() && !entity.managed()) {
            throw new IllegalArgumentException("Host models must remain outside managed subtrees");
        }
        checkPlacement(entity, parent);
        Matrix4 local = preserveWorld ? WorldTransforms.relative(world(parent), world(entity)) : entity.local;
        validateSubtree(entity, WorldTransforms.compose(world(parent), local));
        entity.local.set(local);
        entity.parent = parent;
        syncSubtree(entity);
        return inspect(entity);
    }

    private static boolean atOrBelow(Entity entity, Entity parent) {
        for (Entity ancestor = entity; ancestor != null; ancestor = ancestor.parent) {
            if (ancestor == parent) return true;
        }
        return false;
    }

    private void checkPlacement(Entity entity, Entity parent) {
        if (atOrBelow(parent, entity)) throw new IllegalArgumentException("Cannot create a 3D hierarchy cycle");
        int depth = 0;
        for (Entity ancestor = parent; ancestor != null; ancestor = ancestor.parent) depth++;
        if (depth + height(entity) > MAX_DEPTH) throw new IllegalArgumentException("3D hierarchy exceeds maximum depth");
    }

    private int height(Entity entity) {
        return children(entity).stream().mapToInt(child -> 1 + height(child)).max().orElse(0);
    }

    private JsonObject transform(Entity entity, String space) {
        var result = WorldTransforms.describe(space.equals("world") ? world(entity) : entity.local);
        result.addProperty("space", space);
        return result;
    }

    private JsonObject setTransform(Entity entity, JsonObject args) {
        String space = space(args);
        Matrix4 current = space.equals("world") ? world(entity) : entity.local;
        Vector3 scale = optionalVector(args, "scale");
        if (scale != null) positive(scale, "Scale");
        Matrix4 next = WorldTransforms.edit(current, optionalVector(args, "position"),
                optionalVector(args, "rotation"), scale);
        Matrix4 parent = world(entity.parent);
        Matrix4 local = space.equals("world") ? WorldTransforms.relative(parent, next) : next;
        validateSubtree(entity, WorldTransforms.compose(parent, local));
        entity.local.set(local);
        syncSubtree(entity);
        return transform(entity, space);
    }

    private void validateSubtree(Entity entity, Matrix4 matrix) {
        WorldTransforms.validate(matrix);
        for (Entity child : children(entity)) validateSubtree(child, WorldTransforms.compose(matrix, child.local));
    }

    private static Matrix4 world(Entity entity) {
        return entity == null ? null : entity.world;
    }

    private static void sync(Entity entity) {
        entity.world.set(WorldTransforms.validate(WorldTransforms.compose(world(entity.parent), entity.local)));
        if (entity.instance != null) entity.instance.transform.set(entity.world);
    }

    private void syncSubtree(Entity entity) {
        sync(entity);
        for (Entity child : children(entity)) syncSubtree(child);
    }

    private static String space(JsonObject args) {
        String space = optionalString(args, "space", "local");
        if (!space.equals("local") && !space.equals("world")) throw new IllegalArgumentException("Expected local or world");
        return space;
    }

    private JsonObject materials(Entity entity) {
        var slots = new JsonArray();
        if (entity.instance != null) {
            for (int i = 0; i < entity.instance.materials.size; i++) {
                Material material = entity.instance.materials.get(i);
                var item = new JsonObject();
                item.addProperty("slot", i);
                item.addProperty("id", material.id);
                item.add("color", diffuse(material));
                slots.add(item);
            }
        }
        var result = new JsonObject();
        result.addProperty("id", entity.id);
        result.add("materials", slots);
        return result;
    }

    private static JsonElement diffuse(Material material) {
        ColorAttribute value = material.get(ColorAttribute.class, ColorAttribute.Diffuse);
        return value == null ? JsonNull.INSTANCE : colorJson(value.color);
    }

    private JsonObject setMaterial(Entity entity, int slot, Color color) {
        if (entity.instance == null || slot < 0 || slot >= entity.instance.materials.size) {
            throw new IllegalArgumentException("Material slot does not exist on this model");
        }
        entity.instance.materials.get(slot).set(ColorAttribute.createDiffuse(color));
        return materials(entity);
    }

    private JsonObject cameraList() {
        var result = new JsonObject();
        var items = new JsonArray();
        cameras.forEach((id, camera) -> items.add(WorldOptics.camera(id, camera, camera == activeCamera)));
        result.add("cameras", items);
        return result;
    }

    private JsonObject setCamera(String id, JsonObject args) {
        PerspectiveCamera camera = camera(id);
        update(camera, args);
        return WorldOptics.camera(id, camera, camera == activeCamera);
    }

    private PerspectiveCamera camera(String id) {
        PerspectiveCamera camera = cameras.get(id);
        if (camera == null) throw new ToolException("world_camera_not_found", "Unknown world camera " + id);
        return camera;
    }

    private static String cameraId(JsonObject args) {
        String id = optionalString(args, "camera_id", "");
        return id.isEmpty() ? MAIN_CAMERA : id;
    }

    private JsonObject lightList() {
        var items = new JsonArray();
        lights.forEach((id, light) -> items.add(light(id, light)));
        var result = new JsonObject();
        result.add("lights", items);
        return result;
    }

    private JsonObject setLight(String id, JsonObject args) {
        BaseLight<?> light = lights.get(id);
        if (light == null) throw new ToolException("world_light_not_found", "Unknown world light " + id);
        update(light, args);
        return light(id, light);
    }

    private JsonObject bounds(Entity entity) {
        var box = new BoundingBox().inf();
        for (Entity candidate : objects.values()) {
            if (atOrBelow(candidate, entity)) extendBounds(box, candidate);
        }
        var result = new JsonObject();
        result.addProperty("id", entity.id);
        result.add("min", box.isValid() ? coordinates(box.min) : JsonNull.INSTANCE);
        result.add("max", box.isValid() ? coordinates(box.max) : JsonNull.INSTANCE);
        result.add("center", box.isValid() ? coordinates(box.getCenter(new Vector3())) : JsonNull.INSTANCE);
        result.add("dimensions", box.isValid() ? coordinates(box.getDimensions(new Vector3())) : JsonNull.INSTANCE);
        return result;
    }

    private static void extendBounds(BoundingBox box, Entity entity) {
        if (entity.instance == null) return;
        Matrix4 world = world(entity);
        for (Node node : entity.instance.nodes) extendBounds(box, node, world);
    }

    private static void extendBounds(BoundingBox box, Node node, Matrix4 world) {
        Matrix4 matrix = WorldTransforms.compose(world, node.globalTransform);
        for (var part : node.parts) {
            if (part.enabled && part.meshPart.size > 0) {
                part.meshPart.mesh.extendBoundingBox(box, part.meshPart.offset, part.meshPart.size, matrix);
            }
        }
        for (Node child : node.getChildren()) extendBounds(box, child, world);
    }

    private JsonObject project(Vector3 point, String id) {
        var camera = camera(id);
        validateViewport(camera);
        float facing = point.cpy().sub(camera.position).dot(camera.direction);
        var projected = new Vector3();
        boolean projectable = facing != 0;
        if (projectable) {
            projected.set(point);
            camera.project(projected, 0, 0, camera.viewportWidth, camera.viewportHeight);
            projected.y = camera.viewportHeight - projected.y;
            projectable = Float.isFinite(projected.x) && Float.isFinite(projected.y) && Float.isFinite(projected.z);
        }
        var result = new JsonObject();
        result.addProperty("camera_id", id);
        result.add("screen", projectable ? coordinates(projected) : JsonNull.INSTANCE);
        result.addProperty("visible", projectable && facing > 0 && projected.x >= 0
                && projected.x <= camera.viewportWidth && projected.y >= 0 && projected.y <= camera.viewportHeight
                && projected.z >= 0 && projected.z <= 1);
        return result;
    }

    private JsonObject pick(float x, float y, String id) {
        var camera = camera(id);
        validateViewport(camera);
        Entity closest = null;
        float distance2 = Float.POSITIVE_INFINITY;
        var nearest = new Vector3();
        if (x >= 0 && y >= 0 && x <= camera.viewportWidth && y <= camera.viewportHeight) {
            float clipX = x / camera.viewportWidth * 2 - 1;
            float clipY = 1 - y / camera.viewportHeight * 2;
            var start = new Vector3(clipX, clipY, -1).prj(camera.invProjectionView);
            var end = new Vector3(clipX, clipY, 1).prj(camera.invProjectionView);
            var ray = new Ray(start, end.cpy().sub(start));
            var hit = new Vector3();
            var box = new BoundingBox();
            for (Entity entity : objects.values()) {
                if (entity.instance == null) continue;
                extendBounds(box.inf(), entity);
                if (box.isValid() && Intersector.intersectRayBounds(ray, box, hit)) {
                    float candidateDistance = start.dst2(hit);
                    if (candidateDistance < distance2 && candidateDistance <= start.dst2(end)) {
                        distance2 = candidateDistance;
                        closest = entity;
                        nearest.set(hit);
                    }
                }
            }
        }
        var result = new JsonObject();
        result.addProperty("camera_id", id);
        result.addProperty("id", closest == null ? null : closest.id);
        result.add("point", closest == null ? JsonNull.INSTANCE : coordinates(nearest));
        if (closest == null) result.add("distance", JsonNull.INSTANCE);
        else result.addProperty("distance", camera.position.dst(nearest));
        return result;
    }

    private static void validateViewport(PerspectiveCamera camera) {
        if (!(camera.viewportWidth > 0 && camera.viewportHeight > 0)) {
            throw new IllegalArgumentException("Selected camera must have a positive viewport");
        }
    }

    private static JsonObject document(JsonArray objects) {
        var document = new JsonObject();
        document.addProperty("format", FORMAT);
        document.addProperty("version", 1);
        document.add("objects", objects);
        return document;
    }

    private JsonObject currentDocument() {
        var items = new JsonArray();
        for (Entity entity : objects.values()) {
            if (!entity.managed()) continue;
            var item = new JsonObject();
            item.addProperty("id", entity.id);
            item.addProperty("name", entity.name);
            item.addProperty("primitive", entity.primitive.kind);
            item.add("size", coordinates(entity.primitive.size));
            item.addProperty("parent_id", entity.parent == null ? "" : entity.parent.id);
            item.add("matrix", array(entity.local.val));
            item.add("color", entity.instance == null ? JsonNull.INSTANCE : diffuse(entity.instance.materials.get(0)));
            items.add(item);
        }
        return document(items);
    }

    private Map<String, SceneObject> decode(JsonObject document) {
        if (document == null || !document.keySet().equals(DOCUMENT_FIELDS)
                || !FORMAT.equals(string(document, "format")) || integer(require(document, "version")) != 1
                || !document.get("objects").isJsonArray()) {
            throw new IllegalArgumentException("Expected version 1 Scene3D document");
        }
        var decoded = new LinkedHashMap<String, SceneObject>();
        for (JsonElement element : document.getAsJsonArray("objects")) {
            if (!element.isJsonObject()) throw new IllegalArgumentException("Scene object must be a JSON object");
            var item = element.getAsJsonObject();
            if (!item.keySet().equals(OBJECT_FIELDS)) throw new IllegalArgumentException("Invalid Scene3D object fields");
            String id = identifier(string(item, "id"));
            Entity live = objects.get(id);
            if (decoded.containsKey(id) || live != null && !live.managed()) {
                throw new IllegalArgumentException("Duplicate or host-owned Scene3D object ID " + id);
            }
            Primitive primitive = primitive(string(item, "primitive"), vector3(require(item, "size")));
            var matrix = WorldTransforms.validate(new Matrix4(vector(require(item, "matrix"), 16)));
            Color color = primitive.kind.equals("group") ? null : color(require(item, "color"));
            if (color == null && !item.get("color").isJsonNull()) {
                throw new IllegalArgumentException("Group color must be null");
            }
            decoded.put(id, new SceneObject(id, name(string(item, "name")), primitive,
                    string(item, "parent_id"), matrix, color));
        }
        long hostCount = objects.values().stream().filter(entity -> !entity.managed()).count();
        if (hostCount + decoded.size() > MAX_OBJECTS) throw new IllegalArgumentException("World object limit exceeded");
        for (SceneObject item : decoded.values()) {
            Matrix4 world = new Matrix4(item.local);
            SceneObject cursor = item;
            int depth = 0;
            while (!cursor.parent.isEmpty()) {
                if (++depth > MAX_DEPTH) throw new IllegalArgumentException("Scene hierarchy has a cycle or exceeds maximum depth");
                SceneObject parent = decoded.get(cursor.parent);
                if (parent == null) {
                    var host = objects.get(cursor.parent);
                    if (host == null || host.managed()) throw new IllegalArgumentException("Unknown Scene3D parent " + cursor.parent);
                    for (Entity ancestor = host.parent; ancestor != null; ancestor = ancestor.parent) {
                        if (++depth > MAX_DEPTH) throw new IllegalArgumentException("Scene hierarchy exceeds maximum depth");
                    }
                    world.mulLeft(world(host));
                    break;
                }
                world.mulLeft(parent.local);
                cursor = parent;
            }
            WorldTransforms.validate(world);
        }
        return decoded;
    }

    private JsonObject sceneInfo() {
        var result = new JsonObject();
        var document = currentDocument();
        result.addProperty("path", scenePath);
        result.addProperty("dirty", !document.equals(savedDocument));
        result.addProperty("managed_count", document.getAsJsonArray("objects").size());
        return result;
    }

    private JsonObject validateScene(String path) throws IOException {
        String resolved = documents.scenePath(path);
        var decoded = decode(documents.readDocument(resolved).document());
        var result = new JsonObject();
        result.addProperty("path", resolved);
        result.addProperty("valid", true);
        result.addProperty("count", decoded.size());
        return result;
    }

    private JsonObject saveScene(String path) throws IOException {
        if (path.isEmpty()) {
            if (scenePath == null) throw new IllegalArgumentException("Supply a project-relative .scene3d.json path");
            path = scenePath;
        }
        String resolved = documents.scenePath(path);
        JsonObject document = currentDocument();
        decode(document);
        savedRevision = documents.write(resolved, document, resolved.equals(scenePath) ? savedRevision : null);
        savedDocument = document;
        scenePath = resolved;
        return sceneInfo();
    }

    private JsonObject openScene(String path) throws IOException {
        if (sceneInfo().get("dirty").getAsBoolean()) {
            throw new ToolException("scene_dirty", "Save managed world edits before opening a scene document");
        }
        String resolved = documents.scenePath(path);
        var loaded = documents.readDocument(resolved);
        var decoded = decode(loaded.document());
        Map<String, Entity> staged = new LinkedHashMap<>();
        try {
            for (SceneObject item : decoded.values()) stage(item, decoded, staged);
        } catch (RuntimeException error) {
            staged.values().forEach(Entity::dispose);
            throw error;
        }
        objects.values().removeIf(entity -> {
            if (!entity.managed()) return false;
            entity.dispose();
            return true;
        });
        decoded.keySet().forEach(id -> objects.put(id, staged.get(id)));
        savedDocument = currentDocument();
        savedRevision = loaded.revision();
        scenePath = resolved;
        return sceneInfo();
    }

    private Entity stage(SceneObject item, Map<String, SceneObject> decoded, Map<String, Entity> staged) {
        Entity existing = staged.get(item.id);
        if (existing != null) return existing;
        SceneObject parent = decoded.get(item.parent);
        Entity entity = instantiate(item, parent == null ? objects.get(item.parent) : stage(parent, decoded, staged));
        staged.put(item.id, entity);
        return entity;
    }

    private Entity entity(JsonObject args) {
        return entity(string(args, "id"));
    }

    private Entity entity(String id) {
        Entity entity = objects.get(id);
        if (entity == null) throw new ToolException("world_object_not_found", "Unknown world object " + id);
        return entity;
    }

    private Entity parent(JsonObject args) {
        String id = optionalString(args, "parent_id", "");
        return id.isEmpty() ? null : entity(id);
    }

    private void checkCapacity() {
        if (objects.size() >= MAX_OBJECTS) throw new IllegalArgumentException("World object limit exceeded");
    }

    private static String identifier(String id) {
        if (!id.matches("[A-Za-z0-9][A-Za-z0-9_.:-]{0,127}")) {
            throw new IllegalArgumentException("World ID requires 1–128 identifier characters");
        }
        return id;
    }

    private static String name(String name) {
        if (name.isBlank() || name.length() > 200 || name.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("World object name must be 1–200 characters without control characters");
        }
        return name;
    }

    private void checkOpen() {
        if (Thread.currentThread() != owner || closed) {
            throw new IllegalStateException("WorldDomain requires its open owning render thread");
        }
    }

    @Override public void close() {
        if (closed) return;
        checkOpen();
        closed = true;
        objects.values().forEach(Entity::dispose);
        objects.clear();
        lights.values().forEach(environment::remove);
        lights.clear();
        cameras.clear();
    }
}
