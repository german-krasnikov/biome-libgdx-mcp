package dev.biome.gdx;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import static dev.biome.gdx.ActorProperties.*;
import static dev.biome.gdx.SceneDocuments.JSON;

final class SceneInspection {
    static final Set<String> BATCH_QUERIES = Set.of("get_scene_tree", "find_nodes", "describe_node", "call_method",
            "get_node_path", "resolve_node_path", "get_node_ancestors", "get_node_children", "get_node_descendants",
            "find_nodes_by_type", "get_scene_statistics", "get_scene_fingerprint", "capture_scene_snapshot",
            "diff_scene_snapshot", "get_stage_focus", "get_node_properties", "get_node_property",
            "get_local_transform", "get_spatial_context", "transform_point_to_local", "transform_point_to_world",
            "verify_node_exists", "verify_scene_contract");
    static final List<String> TOOLS;
    private static final int MAX_TREE_DEPTH = 64;
    private static final int MAX_TREE_NODES = 1000;
    private static final int MAX_LABEL_CODEPOINTS = 80;

    private record TreeRow(Actor actor, int depth) {}
    static {
        List<String> tools = new ArrayList<>(BATCH_QUERIES);
        tools.addAll(List.of("hit_test", "validate_references", "scan_scene", "verify_after_change",
                "run_tests", "get_test_run", "list_scene_test_runs"));
        TOOLS = List.copyOf(tools);
    }

    private final ChildPages childPages = new ChildPages();
    private final Stage stage;
    private final SceneTree tree;
    private final SceneDocuments documents;
    private final Supplier<Map<String, List<String>>> references;
    private final Supplier<JsonObject> compilation;
    private final Map<String, Map<String, Object>> runs = new LinkedHashMap<>();

    SceneInspection(Stage stage, SceneTree tree, SceneDocuments documents,
                    Supplier<Map<String, List<String>>> references, Supplier<JsonObject> compilation) {
        this.stage = stage;
        this.tree = tree;
        this.documents = documents;
        this.references = references;
        this.compilation = compilation;
    }

    Object run(String name, JsonObject args) {
        return switch (name) {
            case "get_scene_tree" -> sceneTree(args);
            case "find_nodes" -> findNodes(string(args.get("pattern")));
            case "describe_node" -> describe(find(args));
            case "call_method" -> callMethod(find(args), args);
            case "get_node_path", "resolve_node_path" -> summary(find(args));
            case "get_node_ancestors" -> ancestors(find(args));
            case "get_node_children" -> childPage(find(args), args);
            case "get_node_descendants" -> nodeList(SceneTree.descendants(find(args), depth(args)));
            case "find_nodes_by_type" -> findByType(string(args.get("class_name")));
            case "get_scene_statistics" -> statistics();
            case "get_scene_fingerprint" -> Map.of("sha256", fingerprint(snapshot()));
            case "capture_scene_snapshot" -> snapshot();
            case "diff_scene_snapshot" -> difference(object(args.get("snapshot")));
            case "hit_test" -> hit(args);
            case "get_stage_focus" -> focus();
            case "get_node_properties" -> Map.of("properties", properties(find(args)));
            case "get_node_property" -> Collections.singletonMap("value", read(find(args), string(args.get("prop"))));
            case "get_local_transform" -> readAll(find(args), TRANSFORM_FIELDS);
            case "get_spatial_context" -> spatial(find(args));
            case "transform_point_to_local" -> transformPoint(find(args), args, false);
            case "transform_point_to_world" -> transformPoint(find(args), args, true);
            case "validate_references" -> referenceReport();
            case "scan_scene" -> scan();
            case "verify_after_change" -> verifyAfterChange();
            case "verify_node_exists" -> Map.of("exists", tree.find(string(args.get("path"))) != null);
            case "verify_scene_contract" -> evaluate(object(args.get("contract")), "");
            case "run_tests" -> runTests(args);
            case "get_test_run" -> getRun(string(args.get("run_id")));
            case "list_scene_test_runs" -> Map.of("runs", List.copyOf(runs.values()));
            default -> throw new IllegalArgumentException("Unknown Scene2D operation " + name);
        };
    }

    private Actor find(JsonObject args) {
        String locator = string(args.get("path"));
        return findActor(locator);
    }

    private Actor findActor(String locator) {
        Actor actor = tree.find(locator);
        if (actor == null) throw new ToolException("actor_not_found", "No live Stage actor for " + locator);
        return actor;
    }

    private int depth(JsonObject args) {
        int depth = args.has("depth") ? integer(args.get("depth")) : -1;
        if (depth < -1 || depth > MAX_TREE_DEPTH) throw new IllegalArgumentException("Depth must be -1 or between 0 and 64");
        return depth;
    }

    Map<String, Object> summary(Actor actor) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", tree.id(actor));
        result.put("path", tree.path(actor));
        result.put("name", actor.getName());
        result.put("class_name", actor.getClass().getName());
        return result;
    }

    Map<String, Object> describe(Actor actor) {
        Map<String, Object> result = summary(actor);
        result.put("parent_id", actor.getParent() == null ? null : tree.id(actor.getParent()));
        result.put("properties", properties(actor));
        result.put("children", SceneTree.children(actor).size());
        result.put("z_index", actor.getZIndex());
        result.put("effectively_visible", actor.ascendantsVisible());
        return result;
    }

    private Map<String, Object> properties(Actor actor) {
        Map<String, Object> result = readAll(actor, FIELDS);
        if (actor instanceof Group group) result.put("group_transform", group.isTransform());
        if (actor instanceof Label) result.put("text", read(actor, "text"));
        return result;
    }

    private Map<String, Object> sceneTree(JsonObject args) {
        String format = args.has("format") ? string(args.get("format")) : "json";
        if (!Set.of("json", "text", "summary").contains(format)) {
            throw new IllegalArgumentException("Tree format must be json, text or summary");
        }
        String locator = args.has("root_id") ? string(args.get("root_id")) : "";
        Actor root = locator.isEmpty() ? stage.getRoot() : findActor(locator);
        int limit = args.has("max_nodes") ? integer(args.get("max_nodes")) : -1;
        if (limit != -1 && (limit < 1 || limit > MAX_TREE_NODES)) {
            throw new IllegalArgumentException("max_nodes must be -1 or between 1 and 1000");
        }
        int requestedDepth = depth(args);
        boolean compact = !format.equals("json");
        if (limit == -1) limit = compact ? MAX_TREE_NODES : Integer.MAX_VALUE;
        int maxDepth = requestedDepth < 0 ? (compact ? MAX_TREE_DEPTH : Integer.MAX_VALUE) : requestedDepth;
        List<TreeRow> rows = new ArrayList<>();
        var depthRoots = new java.util.LinkedHashSet<String>();
        var nodeRoots = new java.util.LinkedHashSet<String>();
        collectTree(root, maxDepth, limit, rows, depthRoots, nodeRoots);
        var result = new LinkedHashMap<String, Object>();
        boolean truncated = !depthRoots.isEmpty() || !nodeRoots.isEmpty();
        if (format.equals("summary")) {
            int childCount = root instanceof Group group ? group.getChildren().size : 0;
            result.put("format", format);
            result.put("root_id", tree.id(root));
            result.put("child_count", childCount);
            result.put("count", rows.size());
        } else if (format.equals("text")) {
            boolean includeIds = args.has("include_ids") && bool(args.get("include_ids"));
            result.put("format", format);
            result.put("text", treeText(rows, includeIds) + (truncated ? "\n… (truncated)" : ""));
            result.put("count", rows.size());
        } else {
            result.put("root", treeJson(rows));
        }
        if (truncated || compact) result.put("truncated", truncated);
        if (truncated) {
            var reasons = new ArrayList<String>(2);
            if (!depthRoots.isEmpty()) reasons.add("depth");
            if (!nodeRoots.isEmpty()) reasons.add("max_nodes");
            var resumeRoots = new ArrayList<>(nodeRoots);
            resumeRoots.addAll(depthRoots);
            var limits = new LinkedHashMap<String, Object>(Map.of(
                    "reasons", reasons, "root_id", tree.id(root),
                    "depth", maxDepth == Integer.MAX_VALUE ? -1 : maxDepth,
                    "max_nodes", limit == Integer.MAX_VALUE ? -1 : limit,
                    "resume_roots", resumeRoots.subList(0, Math.min(resumeRoots.size(), ChildPages.MAX_RESUME_ROOTS))));
            if (resumeRoots.size() > ChildPages.MAX_RESUME_ROOTS) limits.put("resume_roots_truncated", true);
            result.put("tree_limits", limits);
        }
        return result;
    }

    private void collectTree(Actor root, int maxDepth, int maxNodes, List<TreeRow> rows,
                             Set<String> depthRoots, Set<String> nodeRoots) {
        var pending = new java.util.ArrayDeque<TreeRow>();
        pending.push(new TreeRow(root, 0));
        while (!pending.isEmpty()) {
            TreeRow row = pending.pop();
            rows.add(row);
            if (row.actor() instanceof Group group && !group.getChildren().isEmpty()) {
                if (row.depth() == maxDepth) {
                    depthRoots.add(tree.id(group));
                } else {
                    int children = Math.min(maxNodes - rows.size(), group.getChildren().size);
                    if (children < group.getChildren().size) nodeRoots.add(tree.id(group));
                    for (int i = children - 1; i >= 0; i--) {
                        pending.push(new TreeRow(group.getChild(i), row.depth() + 1));
                    }
                }
            }
            if (rows.size() == maxNodes) {
                for (TreeRow remainder : pending) nodeRoots.add(tree.id(remainder.actor().getParent()));
                return;
            }
        }
    }

    private String treeText(List<TreeRow> rows, boolean includeIds) {
        StringBuilder text = new StringBuilder();
        for (TreeRow row : rows) {
            Actor actor = row.actor();
            String name = actor.getName();
            if (name == null) {
                name = actor == stage.getRoot() ? "/" : "(unnamed)";
            } else {
                if (name.codePointCount(0, name.length()) > MAX_LABEL_CODEPOINTS) {
                    name = name.substring(0, name.offsetByCodePoints(0, MAX_LABEL_CODEPOINTS)) + "…";
                }
                name = JSON.toJson(name).replace("\u0085", "\\u0085");
            }
            String className = actor.getClass().getSimpleName();
            if (className.isEmpty()) className = actor.getClass().getName();
            if (!text.isEmpty()) text.append('\n');
            text.append("  ".repeat(row.depth())).append(name).append(" (").append(className).append(')');
            if (includeIds) text.append(" [").append(tree.id(actor)).append(']');
        }
        return text.toString();
    }

    private Map<String, Object> treeJson(List<TreeRow> rows) {
        Map<Actor, Map<String, Object>> nodes = new IdentityHashMap<>();
        Actor root = rows.get(0).actor();
        for (TreeRow row : rows) {
            Actor actor = row.actor();
            Map<String, Object> entry = treeEntry(actor);
            nodes.put(actor, entry);
            if (actor != root) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> siblings =
                        (List<Map<String, Object>>) nodes.get(actor.getParent()).get("children");
                siblings.add(entry);
            }
        }
        return nodes.get(root);
    }

    private Map<String, Object> treeEntry(Actor actor) {
        Map<String, Object> node = summary(actor);
        node.put("children", new ArrayList<>());
        return node;
    }

    private Map<String, Object> childPage(Actor actor, JsonObject args) {
        int size = args.has("page_size") ? integer(args.get("page_size")) : -1;
        String cursor = args.has("cursor") ? string(args.get("cursor")) : "";
        if (size == -1 && cursor.isEmpty()) return nodeList(SceneTree.children(actor));
        if (size < 1 || size > 200) throw new IllegalArgumentException("page_size must be 1–200 for child pages");
        if (!(actor instanceof Group group)) {
            childPages.slice(tree.id(actor), 0, size, cursor, ignored -> "");
            return Map.of("nodes", List.of(), "truncated", false);
        }
        var children = group.getChildren();
        var page = childPages.slice(tree.id(actor), children.size, size, cursor, i -> tree.id(children.get(i)));
        var rows = new ArrayList<Map<String, Object>>();
        for (int i = page.start(); i < page.end(); i++) rows.add(summary(children.get(i)));
        if (page.nextCursor().isEmpty()) return Map.of("nodes", rows, "truncated", false);
        return Map.of("nodes", rows, "truncated", true, "next_cursor", page.nextCursor());
    }

    private Map<String, Object> nodeList(List<Actor> nodes) {
        return Map.of("nodes", nodes.stream().map(this::summary).toList());
    }

    private Map<String, Object> ancestors(Actor actor) {
        List<Actor> ancestors = new ArrayList<>();
        for (Actor parent = actor.getParent(); parent != null; parent = parent.getParent()) ancestors.add(parent);
        return nodeList(ancestors);
    }

    private Map<String, Object> findNodes(String glob) {
        if (glob.length() > 200) throw new IllegalArgumentException("Actor name glob supports up to 200 characters");
        List<Actor> matches = new ArrayList<>();
        for (Actor actor : SceneTree.descendants(stage.getRoot(), -1)) {
            if (actor.getName() != null && matchGlob(glob, actor.getName())) matches.add(actor);
        }
        return nodeList(matches);
    }

    private static boolean matchGlob(String pattern, String value) {
        // A single remembered star is enough to match this wildcard language without regex backtracking.
        int p = 0, v = 0, star = -1, restart = -1;
        while (v < value.length()) {
            if (p < pattern.length() && pattern.charAt(p) == '*') {
                star = p++;
                restart = v;
            } else if (p < pattern.length() && (pattern.charAt(p) == '?' || pattern.charAt(p) == value.charAt(v))) {
                p++;
                v++;
            } else if (star >= 0) {
                p = star + 1;
                v = ++restart;
            } else return false;
        }
        while (p < pattern.length() && pattern.charAt(p) == '*') p++;
        return p == pattern.length();
    }

    private Map<String, Object> findByType(String className) {
        return nodeList(SceneTree.descendants(stage.getRoot(), -1).stream()
                .filter(actor -> className.equals(actor.getClass().getName()) || className.equals(actor.getClass().getSimpleName())).toList());
    }

    private Map<String, Object> callMethod(Actor actor, JsonObject args) {
        Object value = switch (string(args.get("method"))) {
            case "getZIndex" -> actor.getZIndex();
            case "isVisible" -> actor.isVisible();
            case "hasParent" -> actor.hasParent();
            case "isDescendantOf" -> {
                String locator = string(args.get("target_path"));
                Actor target = tree.find(locator);
                if (target == null) throw new ToolException("actor_not_found", "No live Stage actor for " + locator);
                yield actor.isDescendantOf(target);
            }
            default -> throw new IllegalArgumentException("Unknown allowlisted Scene2D method");
        };
        return Map.of("value", value);
    }

    Map<String, Object> spatial(Actor actor) {
        Vector2 origin = actor.localToStageCoordinates(new Vector2());
        Vector2 x = actor.localToStageCoordinates(new Vector2(1, 0)).sub(origin);
        Vector2 y = actor.localToStageCoordinates(new Vector2(0, 1)).sub(origin);
        return Map.of("local", readAll(actor, TRANSFORM_FIELDS), "stage_origin", coordinates(origin),
                "stage_x_axis", coordinates(x), "stage_y_axis", coordinates(y), "stage_size", List.of(stage.getWidth(), stage.getHeight()));
    }

    private Map<String, Object> transformPoint(Actor actor, JsonObject args, boolean localToStage) {
        float[] input = vector(args.get("point"), 2);
        Vector2 point = new Vector2(input[0], input[1]);
        if (localToStage) actor.localToStageCoordinates(point);
        else actor.stageToLocalCoordinates(point);
        if (!Float.isFinite(point.x) || !Float.isFinite(point.y))
            throw new IllegalArgumentException("Scene2D point conversion produced nonfinite coordinates");
        return Map.of("point", coordinates(point));
    }

    private static List<Float> coordinates(Vector2 point) {
        return List.of(point.x, point.y);
    }

    private Map<String, Object> hit(JsonObject args) {
        float[] point = vector(args.get("point"), 2);
        Actor hit = stage.hit(point[0], point[1], !args.has("touchable") || bool(args.get("touchable")));
        return Collections.singletonMap("actor", tree.attached(hit) ? summary(hit) : null);
    }

    private Map<String, Object> focus() {
        Map<String, Object> result = new LinkedHashMap<>();
        Actor keyboard = stage.getKeyboardFocus();
        Actor scroll = stage.getScrollFocus();
        result.put("keyboard", tree.attached(keyboard) ? summary(keyboard) : null);
        result.put("scroll", tree.attached(scroll) ? summary(scroll) : null);
        return result;
    }

    private Map<String, Object> statistics() {
        Map<String, Integer> types = new LinkedHashMap<>();
        Map<Actor, Integer> levels = new IdentityHashMap<>();
        levels.put(stage.getRoot(), 0);
        int hidden = 0, groups = 0, depth = 0;
        List<Actor> actors = SceneTree.descendants(stage.getRoot(), -1);
        for (Actor actor : actors) {
            types.merge(actor.getClass().getName(), 1, Integer::sum);
            if (!actor.isVisible()) hidden++;
            if (actor instanceof Group) groups++;
            int level = levels.get(actor.getParent()) + 1;
            levels.put(actor, level);
            depth = Math.max(depth, level);
        }
        return Map.of("actors", actors.size(), "groups", groups, "hidden", hidden, "depth", depth, "types", types);
    }

    private JsonObject snapshot() {
        JsonObject nodes = new JsonObject();
        Actor root = stage.getRoot();
        nodes.add(tree.id(root), JSON.toJsonTree(describe(root)));
        for (Actor actor : SceneTree.descendants(root, -1)) nodes.add(tree.id(actor), JSON.toJsonTree(describe(actor)));
        JsonObject result = new JsonObject();
        result.addProperty("version", 1);
        result.addProperty("root_id", tree.id(root));
        result.add("nodes", nodes);
        return result;
    }

    private static String fingerprint(JsonObject snapshot) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(JSON.toJson(snapshot).getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }

    private Map<String, Object> difference(JsonObject previous) {
        JsonObject current = snapshot();
        if (integer(previous.get("version")) != 1 || !Objects.equals(previous.get("root_id"), current.get("root_id")))
            throw new IllegalArgumentException("Snapshot belongs to another Stage root or version");
        JsonObject oldNodes = object(previous.get("nodes"));
        JsonObject newNodes = current.getAsJsonObject("nodes");
        List<String> added = newNodes.keySet().stream().filter(id -> !oldNodes.has(id)).toList();
        List<String> removed = oldNodes.keySet().stream().filter(id -> !newNodes.has(id)).toList();
        List<String> changed = newNodes.keySet().stream()
                .filter(id -> oldNodes.has(id) && !newNodes.get(id).equals(oldNodes.get(id))).toList();
        return Map.of("added", added, "removed", removed, "changed", changed);
    }

    private Map<String, Object> verifyAfterChange() {
        Map<String, Object> report = referenceReport();
        JsonObject compileStatus = compilation.get();
        String state = string(compileStatus, "state", "unavailable");
        boolean ok = report.get("errors").equals(0) && !Set.of("compiling", "failed").contains(state);
        return Map.of("ok", ok, "runtime", "running", "references", report, "compilation", compileStatus);
    }

    private Map<String, Object> referenceReport() {
        List<Map<String, String>> broken = new ArrayList<>();
        int checked = 0;
        for (var entry : references.get().entrySet()) {
            Actor actor = tree.find(entry.getKey());
            if (actor == null) continue;
            for (String path : entry.getValue()) {
                checked++;
                if (!documents.referenceAvailable(path)) broken.add(Map.of("actor_id", tree.id(actor),
                        "path", path, "status", "MISSING"));
            }
        }
        return Map.of("checked", checked, "errors", broken.size(), "references", broken,
                "scope", "registered_host_references");
    }

    private Map<String, Object> scan() {
        List<Map<String, String>> warnings = new ArrayList<>();
        for (Actor actor : SceneTree.descendants(stage.getRoot(), -1)) {
            if (actor.getName() == null || actor.getName().isBlank()) {
                warnings.add(issue(actor, "unnamed", "Actor name is blank"));
            }
            if (actor.getWidth() < 0 || actor.getHeight() < 0) {
                warnings.add(issue(actor, "invalid_size", "Actor size is negative"));
            }
            if (actor.getScaleX() == 0 || actor.getScaleY() == 0) {
                warnings.add(issue(actor, "singular_scale", "Actor transform cannot be inverted"));
            }
            if (!Float.isFinite(actor.getX()) || !Float.isFinite(actor.getY()) || !Float.isFinite(actor.getRotation())
                    || !Float.isFinite(actor.getScaleX()) || !Float.isFinite(actor.getScaleY())
                    || !Float.isFinite(actor.getWidth()) || !Float.isFinite(actor.getHeight())) {
                warnings.add(issue(actor, "nonfinite_transform", "Actor geometry contains nonfinite values"));
            }
        }
        return Map.of("warnings", warnings, "references", referenceReport());
    }

    private Map<String, String> issue(Actor actor, String code, String message) {
        return Map.of("id", tree.id(actor), "path", tree.path(actor), "code", code, "message", message);
    }

    private Map<String, Object> evaluate(JsonObject contract, String filter) {
        if (contract.size() > 128) throw new IllegalArgumentException("Scene contract supports up to 128 assertions");
        List<Map<String, Object>> results = new ArrayList<>();
        for (var entry : contract.entrySet()) {
            if (!entry.getKey().contains(filter)) continue;
            JsonObject test = object(entry.getValue());
            String locator = string(test.get("path"));
            Actor actor = tree.find(locator);
            JsonObject expected = object(test.get("expectation"));
            if (expected.isEmpty()) throw new IllegalArgumentException("Scene assertions require at least one expectation");
            List<String> mismatches = new ArrayList<>();
            for (var field : expected.entrySet()) {
                String key = field.getKey();
                Object value = switch (key) {
                    case "exists" -> actor != null;
                    case "class_name" -> actor == null ? null : actor.getClass().getName();
                    case "parent_id" -> actor == null || actor.getParent() == null ? null : tree.id(actor.getParent());
                    default -> {
                        if (!FIELDS.contains(key) && !Set.of("group_transform", "text").contains(key))
                            throw new IllegalArgumentException("Unknown scene assertion field " + key);
                        yield actor == null ? null : read(actor, key);
                    }
                };
                if ((actor == null && !key.equals("exists")) || !JSON.toJsonTree(value).equals(field.getValue())) {
                    mismatches.add(key);
                }
            }
            results.add(Map.of("name", entry.getKey(), "path", locator, "passed", mismatches.isEmpty(), "mismatches", mismatches));
        }
        return testResults(results);
    }

    private Map<String, Object> testResults(List<Map<String, Object>> results) {
        long failed = results.stream().filter(result -> Boolean.FALSE.equals(result.get("passed"))).count();
        return new LinkedHashMap<>(Map.of("passed", failed == 0, "total", results.size(), "failed", failed, "tests", results));
    }

    private Map<String, Object> builtInTests(String filter) {
        List<Map<String, Object>> results = new ArrayList<>();
        if ("stage_root".contains(filter)) {
            boolean valid = tree.attached(stage.getRoot()) && stage.getRoot().getParent() == null;
            results.add(Map.of("name", "stage_root", "path", "/", "passed", valid,
                    "mismatches", valid ? List.of() : List.of("Stage root attachment")));
        }
        if ("actor_paths".contains(filter)) {
            List<String> invalid = new ArrayList<>();
            for (Actor actor : SceneTree.descendants(stage.getRoot(), -1)) {
                if (!tree.attached(actor) || tree.find(tree.path(actor)) != actor)
                    invalid.add(String.valueOf(actor.getName()));
            }
            results.add(Map.of("name", "actor_paths", "path", "/", "passed", invalid.isEmpty(), "mismatches", invalid));
        }
        if ("registered_references".contains(filter)) {
            Map<String, Object> report = referenceReport();
            results.add(Map.of("name", "registered_references", "path", "/", "passed", report.get("errors").equals(0),
                    "mismatches", report.get("references")));
        }
        return testResults(results);
    }

    private Map<String, Object> runTests(JsonObject args) {
        String mode = string(args, "mode", "editor");
        if (!Set.of("editor", "runtime").contains(mode)) throw new IllegalArgumentException("Scene test mode must be editor or runtime");
        String id = UUID.randomUUID().toString();
        String filter = string(args, "filter", "");
        JsonElement contract = args.get("contract");
        Map<String, Object> result = contract == null || contract.isJsonNull()
                ? builtInTests(filter) : evaluate(object(contract), filter);
        result.put("run_id", id);
        result.put("mode", mode);
        runs.put(id, result);
        if (runs.size() > 20) runs.remove(runs.keySet().iterator().next());
        return result;
    }

    private Map<String, Object> getRun(String id) {
        Map<String, Object> run = runs.get(id);
        if (run == null) throw new ToolException("test_run_not_found", "No retained scene test run " + id);
        return run;
    }
}
