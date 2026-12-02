package dev.biome.gdx;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;

import static dev.biome.gdx.ActorProperties.*;

final class SceneDocuments {
    static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).serializeNulls().create();
    private static final Gson PRETTY_JSON = new GsonBuilder().serializeNulls().setPrettyPrinting().create();
    private static final String SCHEMA = "biome.scene2d";
    private static final String SUFFIX = ".scene2d.json";
    private static final int MIB = 1_048_576;
    static final int MAX_NODES = 4096;
    static final int MAX_DEPTH = 64;
    private static final Set<String> DOCUMENT_FIELDS = Set.of("format", "version", "actors");
    private static final Set<String> NODE_FIELDS = Set.of("type", "properties", "children");
    private final Path projectRoot;
    private final String suffix;
    private final int maxMib;

    record LoadedScene(List<Actor> actors, String revision) {}
    record LoadedDocument(JsonObject document, String revision) {}

    SceneDocuments(Path projectRoot) {
        this(projectRoot, SUFFIX, 1);
    }

    SceneDocuments(Path projectRoot, String suffix, int maxMib) {
        this.projectRoot = projectRoot.toAbsolutePath().normalize();
        this.suffix = suffix;
        this.maxMib = maxMib;
    }

    boolean referenceAvailable(String location) {
        try {
            return Files.isRegularFile(resolve(location, false), LinkOption.NOFOLLOW_LINKS);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    String scenePath(String path) {
        return projectRoot.relativize(resolve(path, true)).toString().replace(java.io.File.separatorChar, '/');
    }

    private Path resolve(String location, boolean scene) {
        if (location.isBlank() || location.contains("\\") || (scene && !location.endsWith(suffix))) {
            throw new IllegalArgumentException("Expected a project-relative " + (scene ? suffix + " path" : "asset path"));
        }
        Path relative = Path.of(location);
        if (relative.getRoot() != null) throw new IllegalArgumentException("Expected a project-relative path");
        Path result = projectRoot;
        for (Path piece : relative) {
            if (piece.toString().equals("..") || piece.toString().equals(".")) {
                throw new IllegalArgumentException("Project paths must not include . or .. segments");
            }
            result = result.resolve(piece);
            requireOrdinaryPath(result);
        }
        return result;
    }

    private static void requireOrdinaryPath(Path path) {
        try {
            BasicFileAttributes info = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (info.isSymbolicLink() || info.isOther())
                throw new IllegalArgumentException("Links and special files are outside the managed document scope");
        } catch (NoSuchFileException expectedForNewDocuments) {
            // A new document may not exist yet.
        } catch (IOException error) {
            throw new IllegalArgumentException("Could not verify project file scope", error);
        }
    }

    LoadedScene read(String path) throws IOException {
        LoadedDocument loaded = readDocument(path);
        JsonObject document = loaded.document();
        if (document == null || !document.keySet().equals(DOCUMENT_FIELDS)
                || !SCHEMA.equals(string(document.get("format"))) || integer(document.get("version")) != 1
                || !document.get("actors").isJsonArray()) throw new IllegalArgumentException("Expected version 1 Scene2D document");
        List<Actor> actors = new ArrayList<>();
        int[] count = {0};
        for (JsonElement node : document.getAsJsonArray("actors")) {
            actors.add(decode(object(node), 0, count));
        }
        return new LoadedScene(actors, loaded.revision());
    }

    LoadedDocument readDocument(String path) throws IOException {
        Path file = resolve(path, true);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new IllegalArgumentException("Scene document does not exist: " + path);
        byte[] bytes = readBytes(file);
        JsonObject document;
        try {
            String content = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            document = JSON.fromJson(content, JsonObject.class);
        } catch (CharacterCodingException | JsonParseException invalid) {
            throw new IllegalArgumentException("Expected a UTF-8 JSON scene document", invalid);
        }
        return new LoadedDocument(document, revision(bytes));
    }

    private byte[] readBytes(Path file) throws IOException {
        try (InputStream input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            byte[] bytes = input.readNBytes((maxMib * MIB) + 1);
            if (bytes.length > (maxMib * MIB)) throw new IllegalArgumentException("Scene document exceeds " + maxMib + " MiB");
            return bytes;
        }
    }

    String write(String path, JsonObject document, String expectedRevision) throws IOException {
        Path target = resolve(path, true);
        if (!Files.isDirectory(target.getParent(), LinkOption.NOFOLLOW_LINKS)) {
            throw new IllegalArgumentException("Scene document parent directory must exist");
        }
        byte[] bytes = (PRETTY_JSON.toJson(document) + "\n").getBytes(StandardCharsets.UTF_8);
        if (bytes.length > (maxMib * MIB)) throw new IllegalArgumentException("Scene document exceeds " + maxMib + " MiB");
        Path temporary = Files.createTempFile(target.getParent(), suffix + "-", ".tmp");
        try {
            Files.write(temporary, bytes);
            if (expectedRevision == null) {
                try {
                    // A hard link publishes a complete file and atomically fails if Save As would clobber an existing path.
                    Files.createLink(target, temporary);
                } catch (FileAlreadyExistsException conflict) {
                    throw new ToolException("scene_exists", "Save As requires an unused scene document path");
                }
            } else {
                requireRevision(target, expectedRevision);
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            }
            return revision(bytes);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void requireRevision(Path target, String expected) throws IOException {
        if (Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            try {
                if (revision(readBytes(target)).equals(expected)) return;
            } catch (NoSuchFileException | IllegalArgumentException conflict) {
                // A concurrent deletion or oversized replacement is also a revision conflict.
            }
        }
        throw new ToolException("scene_file_changed", "The active scene file changed on disk. Save As to an unused path to preserve both versions");
    }

    private static String revision(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }

    static JsonObject encode(List<Actor> roots) {
        JsonArray actors = new JsonArray();
        int[] count = {0};
        for (Actor root : roots) actors.add(encodeNode(root, 0, count));
        JsonObject document = new JsonObject();
        document.addProperty("format", SCHEMA);
        document.addProperty("version", 1);
        document.add("actors", actors);
        return document;
    }

    static Actor copy(Actor actor) {
        return decode(encodeNode(actor, 0, new int[1]), 0, new int[1]);
    }

    private static JsonObject encodeNode(Actor actor, int depth, int[] count) {
        enforceLimits(depth, count);
        if (actor.getClass() != Actor.class && actor.getClass() != Group.class)
            throw new IllegalArgumentException("Cannot serialize custom Scene2D actor " + actor.getClass().getName());
        if (actor.getUserObject() != null || actor.hasActions() || actor.getListeners().size != 0
                || actor.getCaptureListeners().size != 0 || (actor instanceof Group group && group.getCullingArea() != null)) {
            throw new IllegalArgumentException("Cannot serialize actors with listeners, actions, user objects or culling areas");
        }
        JsonObject node = new JsonObject();
        node.addProperty("type", actor.getClass().getSimpleName());
        JsonObject properties = JSON.toJsonTree(readAll(actor, FIELDS)).getAsJsonObject();
        if (actor instanceof Group group) properties.addProperty("group_transform", group.isTransform());
        // Validate host-edited plain Actors too, so each output document can be opened.
        properties.entrySet().forEach(entry -> edit(actor, entry.getKey(), entry.getValue()));
        node.add("properties", properties);
        JsonArray children = new JsonArray();
        for (Actor child : SceneTree.children(actor)) children.add(encodeNode(child, depth + 1, count));
        node.add("children", children);
        return node;
    }

    private static Actor decode(JsonObject node, int depth, int[] count) {
        enforceLimits(depth, count);
        if (!node.keySet().equals(NODE_FIELDS) || !node.get("children").isJsonArray())
            throw new IllegalArgumentException("Malformed Scene2D actor record");
        Actor actor = createActor(string(node.get("type")));
        JsonObject properties = object(node.get("properties"));
        properties.entrySet().forEach(entry -> edit(actor, entry.getKey(), entry.getValue()).run());
        for (JsonElement child : node.getAsJsonArray("children")) {
            if (!(actor instanceof Group group)) throw new IllegalArgumentException("Actor children require Group");
            group.addActor(decode(object(child), depth + 1, count));
        }
        return actor;
    }

    static Actor createActor(String type) {
        return switch (type) {
            case "Actor", "com.badlogic.gdx.scenes.scene2d.Actor" -> new Actor();
            case "Group", "com.badlogic.gdx.scenes.scene2d.Group" -> new Group();
            default -> throw new IllegalArgumentException("Only plain Scene2D Actor and Group are creatable. Unknown type " + type);
        };
    }

    private static void enforceLimits(int depth, int[] count) {
        if (depth > MAX_DEPTH || ++count[0] > MAX_NODES) {
            throw new IllegalArgumentException("Scene document supports up to 4096 actors and depth 64");
        }
    }
}
