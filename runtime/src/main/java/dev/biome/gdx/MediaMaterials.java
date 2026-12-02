package dev.biome.gdx;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g3d.Attribute;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static dev.biome.gdx.MediaValues.*;

final class MediaMaterials implements AutoCloseable {
    private static final String SUFFIX = ".material.json";
    private static final int RECIPE_BYTES = 64 * 1024;
    private static final int TEXTURE_SLOTS = 64;
    private static final long TEXTURE_PIXELS = 16_777_216;
    private record Assignment(Path recipe, Material original) {}

    private final HostFiles files;
    private final String assets;
    private final Function<String, ModelInstance> models;
    private final Map<Path, Texture> textures = new LinkedHashMap<>();
    private final Map<Material, Assignment> assignments = new IdentityHashMap<>();

    MediaMaterials(Path root, Function<String, ModelInstance> models) throws IOException {
        Path input = root.toAbsolutePath().normalize();
        files = new HostFiles(input.getParent());
        assets = input.getFileName().toString();
        this.models = models;
    }

    Object call(String tool, JsonObject args) throws IOException {
        try {
            return switch (tool) {
                case "create_material" -> create(string(args, "path"), optionalString(args, "shader", "default"));
                case "get_material" -> get(args);
                case "set_material_property" -> change(args, false);
                case "remove_material_property" -> change(args, true);
                case "assign_material" -> assign(args);
                case "list_material_properties" -> properties(read(recipe(string(args, "path"), true)));
                case "list_model_materials" -> listSlots(models.apply(string(args, "object_path")));
                case "list_material_assets" -> listAssets();
                default -> throw new IllegalArgumentException("Unknown material tool " + tool);
            };
        } finally {
            releaseUnusedTextures();
        }
    }

    private Path inside(String name, boolean existing) throws IOException {
        Path relative = Path.of(name);
        if (relative.isAbsolute() || relative.toString().isBlank()) {
            throw new IllegalArgumentException("Expected an assets-relative path");
        }
        Path base = files.resolve(assets);
        if (!Files.isDirectory(base, LinkOption.NOFOLLOW_LINKS)) {
            throw new NoSuchFileException(assets);
        }
        Path path = files.resolve(assets + "/" + name);
        if (!path.startsWith(base) || path.equals(base)) throw new IllegalArgumentException("Path escapes assets root");
        if (!Files.isDirectory(path.getParent(), LinkOption.NOFOLLOW_LINKS)
                || (existing && !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))) {
            throw new NoSuchFileException(name);
        }
        return path;
    }

    private Path recipe(String path, boolean exists) throws IOException {
        if (!path.endsWith(SUFFIX)) throw new IllegalArgumentException("Material paths must end in " + SUFFIX);
        try {
            return inside(path, exists);
        } catch (NoSuchFileException error) {
            throw new ToolException("not_found", "Material path or parent directory does not exist: " + path);
        }
    }

    private String relative(Path path) {
        return files.relative(path).substring(assets.length() + 1);
    }

    private Object create(String path, String shader) throws IOException {
        if (!shader.isEmpty() && !shader.equals("default")) {
            throw new IllegalArgumentException("Only the libGDX DefaultShader material format is supported");
        }
        Path target = recipe(path, false);
        JsonObject values = new JsonObject();
        values.add("diffuseColor", array(1, 1, 1, 1));
        JsonObject data = new JsonObject();
        data.addProperty("shader", "default");
        data.add("properties", values);
        try {
            Files.writeString(target, data.toString(), StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
        } catch (FileAlreadyExistsException error) {
            throw new ToolException("conflict", "Material recipe already exists: " + path);
        }
        return describe(read(target), relative(target));
    }

    private Material read(Path file) throws IOException {
        return build(file, readData(file));
    }

    private JsonObject readData(Path file) throws IOException {
        byte[] bytes;
        try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            bytes = input.readNBytes(RECIPE_BYTES + 1);
        }
        if (bytes.length > RECIPE_BYTES) throw new IllegalArgumentException("Material recipe exceeds 64 KiB");
        var json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
        if (!json.isJsonObject() || !json.getAsJsonObject().has("properties")
                || !json.getAsJsonObject().get("properties").isJsonObject()) {
            throw new IllegalArgumentException("Material recipe must define a properties object");
        }
        return json.getAsJsonObject();
    }

    private Material build(Path file, JsonObject data) throws IOException {
        if (!string(data, "shader").equals("default")) throw new IllegalArgumentException("Unsupported material shader");
        Material result = new Material(relative(file));
        for (var entry : data.getAsJsonObject("properties").entrySet()) {
            result.set(attribute(entry.getKey(), entry.getValue()));
        }
        return result;
    }

    private Object get(JsonObject args) throws IOException {
        String path = optionalString(args, "path", "");
        String object = optionalString(args, "object_path", "");
        if (path.isEmpty() == object.isEmpty()) throw new IllegalArgumentException("Specify one of path or object_path");
        if (!path.isEmpty()) {
            Path file = recipe(path, true);
            return describe(read(file), relative(file));
        }
        Material slot = slot(models.apply(object), integer(args, "slot", 0));
        return describe(slot, assignmentPath(slot));
    }

    private Object change(JsonObject args, boolean remove) throws IOException {
        Path path = recipe(string(args, "path"), true);
        JsonObject data = readData(path);
        JsonObject values = data.getAsJsonObject("properties");
        String prop = string(args, "prop");
        if (remove) {
            if (values.remove(prop) == null) throw new IllegalArgumentException("Material property does not exist: " + prop);
        } else {
            values.add(prop, require(args, "value").deepCopy());
        }
        Material material = build(path, data);
        String encoded = data.toString();
        if (encoded.getBytes(StandardCharsets.UTF_8).length > RECIPE_BYTES) {
            throw new IllegalArgumentException("Material recipe exceeds 64 KiB");
        }
        HostFiles.atomicWrite(path, encoded);
        assignments.forEach((slot, assignment) -> {
            if (path.equals(assignment.recipe())) copyTo(slot, material);
        });
        return describe(material, relative(path));
    }

    private Object assign(JsonObject args) throws IOException {
        Path path = recipe(string(args, "material_path"), true);
        Material slot = slot(models.apply(string(args, "object_path")), integer(args, "slot", 0));
        Material material = read(path);
        Assignment prior = assignments.get(slot);
        Material original = prior == null ? slot.copy() : prior.original();
        copyTo(slot, material);
        assignments.put(slot, new Assignment(path, original));
        return describe(slot, relative(path));
    }

    private static void copyTo(Material slot, Material source) {
        // ModelInstance node parts keep references to the original slot.
        slot.clear();
        for (Attribute attribute : source) slot.set(attribute.copy());
    }

    private static Material slot(ModelInstance model, int index) {
        if (index < 0 || index >= model.materials.size) {
            throw new IllegalArgumentException("Material slot is out of range: " + index);
        }
        return model.materials.get(index);
    }

    void forget(ModelInstance model) {
        for (Material slot : model.materials) {
            Assignment assignment = assignments.remove(slot);
            if (assignment != null) copyTo(slot, assignment.original());
        }
        releaseUnusedTextures();
    }

    List<String> references(ModelInstance model) {
        List<String> result = new ArrayList<>();
        for (Material slot : model.materials) {
            Assignment assignment = assignments.get(slot);
            if (assignment != null) appendReference(result, assignment.recipe());
            for (Attribute attribute : slot) {
                if (attribute instanceof TextureAttribute texture) {
                    textures.forEach((path, value) -> {
                        if (texture.textureDescription.texture == value) appendReference(result, path);
                    });
                }
            }
        }
        return result;
    }

    private void appendReference(List<String> result, Path path) {
        String reference = files.relative(path);
        if (!result.contains(reference)) result.add(reference);
    }

    private String assignmentPath(Material slot) {
        Assignment source = assignments.get(slot);
        return source == null ? "" : relative(source.recipe());
    }

    private Object listSlots(ModelInstance model) {
        List<Map<String, Object>> slots = new ArrayList<>();
        for (int i = 0; i < model.materials.size; i++) {
            Material material = model.materials.get(i);
            Map<String, Object> row = describe(material, assignmentPath(material));
            row.put("slot", i);
            slots.add(row);
        }
        return slots;
    }

    private List<String> listAssets() throws IOException {
        Path base = files.resolve(assets);
        return files.scan(base, 12, "*" + SUFFIX, true).stream().map(this::relative).toList();
    }

    private Map<String, Object> describe(Material material, String path) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", material.id);
        map.put("path", path);
        map.put("properties", properties(material));
        if (!path.isEmpty()) map.put("shader", "default");
        return map;
    }

    private List<Map<String, Object>> properties(Material material) {
        List<Map<String, Object>> properties = new ArrayList<>();
        for (Attribute attribute : material) {
            Object value;
            String type;
            if (attribute instanceof ColorAttribute color) {
                value = array(color.color.r, color.color.g, color.color.b, color.color.a);
                type = "color";
            } else if (attribute instanceof FloatAttribute scalar) {
                value = scalar.value;
                type = "float";
            } else if (attribute instanceof IntAttribute scalar) {
                value = scalar.value;
                type = "int";
            } else if (attribute instanceof BlendingAttribute blend) {
                value = blend.opacity;
                type = "float";
            } else if (attribute instanceof TextureAttribute texture) {
                String configured = null;
                for (var entry : textures.entrySet()) {
                    if (entry.getValue() == texture.textureDescription.texture) {
                        configured = relative(entry.getKey());
                        break;
                    }
                }
                Map<String, Object> description = new LinkedHashMap<>();
                description.put("path", configured);
                description.put("uv_index", texture.uvIndex);
                description.put("offset", array(texture.offsetU, texture.offsetV));
                description.put("scale", array(texture.scaleU, texture.scaleV));
                value = description;
                type = "texture";
            } else {
                continue;
            }
            String name = attribute instanceof BlendingAttribute ? "opacity" : Attribute.getAttributeAlias(attribute.type);
            properties.add(Map.of("name", name, "type", type, "value", value));
        }
        return properties;
    }

    private Attribute attribute(String prop, JsonElement value) throws IOException {
        return switch (prop) {
            case "diffuseColor" -> color(ColorAttribute.Diffuse, value);
            case "ambientColor" -> color(ColorAttribute.Ambient, value);
            case "specularColor" -> color(ColorAttribute.Specular, value);
            case "emissiveColor" -> color(ColorAttribute.Emissive, value);
            case "reflectionColor" -> color(ColorAttribute.Reflection, value);
            case "shininess" -> FloatAttribute.createShininess(nonnegative(number(value), "Shininess"));
            case "alphaTest" -> FloatAttribute.createAlphaTest(unit(number(value)));
            case "opacity" -> new BlendingAttribute(unit(number(value)));
            case "cullFace" -> IntAttribute.createCullFace(cullFace(integer(value)));
            case "diffuseTexture" -> TextureAttribute.createDiffuse(texture(string(value)));
            case "specularTexture" -> TextureAttribute.createSpecular(texture(string(value)));
            case "normalTexture" -> TextureAttribute.createNormal(texture(string(value)));
            case "emissiveTexture" -> TextureAttribute.createEmissive(texture(string(value)));
            default -> throw new IllegalArgumentException("Unsupported material property: " + prop);
        };
    }

    private static int cullFace(int value) {
        if (value != 0 && value != 1028 && value != 1029 && value != 1032) {
            throw new IllegalArgumentException("Cull face must be disabled (0), front (1028), back (1029), or both (1032)");
        }
        return value;
    }

    private static ColorAttribute color(long kind, JsonElement value) {
        float[] rgba = vector(value, 4);
        return new ColorAttribute(kind, unit(rgba[0]), unit(rgba[1]), unit(rgba[2]), unit(rgba[3]));
    }

    static float unit(float value) {
        if (value < 0 || value > 1) throw new IllegalArgumentException("Expected a value between 0 and 1");
        return value;
    }

    private Texture texture(String path) throws IOException {
        Path file = inside(path, true);
        Texture current = textures.get(file);
        if (current != null) return current;
        if (textures.size() >= TEXTURE_SLOTS) throw new IllegalArgumentException("Media texture count exceeds 64");
        byte[] bytes = HostTexture.readValidated(file);
        Pixmap pixmap = new Pixmap(bytes, 0, bytes.length);
        try {
            long pixels = (long) pixmap.getWidth() * pixmap.getHeight();
            for (Texture texture : textures.values()) pixels += (long) texture.getWidth() * texture.getHeight();
            if (pixels > TEXTURE_PIXELS) throw new IllegalArgumentException("Media textures exceed 16 megapixels in total");
            Texture texture = new Texture(pixmap);
            textures.put(file, texture);
            return texture;
        } finally {
            pixmap.dispose();
        }
    }

    private void releaseUnusedTextures() {
        var used = java.util.Collections.newSetFromMap(new IdentityHashMap<Texture, Boolean>());
        for (Material material : assignments.keySet()) {
            for (Attribute attribute : material) {
                if (attribute instanceof TextureAttribute texture) used.add(texture.textureDescription.texture);
            }
        }
        var entries = textures.values().iterator();
        while (entries.hasNext()) {
            Texture texture = entries.next();
            if (!used.contains(texture)) {
                texture.dispose();
                entries.remove();
            }
        }
    }

    @Override public void close() {
        assignments.forEach((slot, assignment) -> copyTo(slot, assignment.original()));
        assignments.clear();
        releaseUnusedTextures();
    }
}
