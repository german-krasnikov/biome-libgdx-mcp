package dev.biome.gdx;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** The MCP schema, access decision and tool defaults come from the pinned Biome project. */
public final class ToolCatalog {
    private static String resource(String name) {
        try (InputStream stream = ToolCatalog.class.getResourceAsStream(name)) {
            if (stream == null) throw new IllegalStateException("Missing runtime resource: " + name);
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static final JsonObject SPECS = JsonParser.parseString(resource("tool-specs.json")).getAsJsonObject();
    private static final JsonObject RETIRED_NAMES = JsonParser.parseString(resource("retired-tool-names.json")).getAsJsonObject();
    private static final JsonObject POLICY = JsonParser.parseString(resource("access-allow.json")).getAsJsonObject();
    private static final Set<String> ALLOWED = new HashSet<>();
    static { for (JsonElement row : POLICY.getAsJsonArray("allow")) ALLOWED.add(row.getAsString()); }
    private final Path project;
    private JsonObject settings = new JsonObject();

    public ToolCatalog(Path project) throws IOException {
        this.project = project.toRealPath();
        Path file = settingsFile();
        if (Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 65536)
                throw new IOException("Invalid project settings file");
            settings = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            validateSettings(settings);
            migrateStoredOverrides(settings.getAsJsonObject("overrides"));
        }
    }

    private static void migrateStoredOverrides(JsonObject overrides) {
        if (overrides == null) return;
        for (var entry : RETIRED_NAMES.entrySet()) {
            JsonElement previous = overrides.remove(entry.getKey());
            String canonical = entry.getValue().getAsString();
            if (previous != null && !overrides.has(canonical)) overrides.add(canonical, previous);
        }
    }

    private Path settingsFile() throws IOException {
        Path dir = project.resolve(".biome");
        if (Files.exists(dir, LinkOption.NOFOLLOW_LINKS) && !ordinaryDirectory(dir))
            throw new IOException("Invalid project settings directory");
        return dir.resolve("settings.json");
    }

    static boolean ordinaryDirectory(Path dir) throws IOException {
        var attrs = Files.readAttributes(dir, java.nio.file.attribute.BasicFileAttributes.class,
                LinkOption.NOFOLLOW_LINKS);
        return attrs.isDirectory() && !attrs.isSymbolicLink() && !attrs.isOther();
    }

    private static void validateSettings(JsonObject data) {
        if (data.has("port")) port(data.get("port"));
        if (data.has("security")) choice(data.get("security").getAsString(), "Standard", "AllowAll", "Strict");
        if (data.has("preset")) choice(data.get("preset").getAsString(), "Full", "Minimal", "NoVisuals");
        if (data.has("overrides")) for (var entry : data.getAsJsonObject("overrides").entrySet()) {
            if (!entry.getValue().isJsonPrimitive() || !entry.getValue().getAsJsonPrimitive().isBoolean())
                throw new ToolException("invalid_argument", "Invalid enablement override");
        }
    }

    private void save(JsonObject next) throws IOException {
        validateSettings(next);
        Path file = settingsFile();
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "settings-", ".tmp");
        try {
            Files.writeString(temporary, next.toString());
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            settings = next;
        } finally { Files.deleteIfExists(temporary); }
    }

    public static String buildId() { return Identity.ID; }
    private static final class Identity { static final String ID = resource("build-id.txt").trim(); }
    public int configuredPort() { return settings.has("port") ? port(settings.get("port")) : 0; }

    private static int port(JsonElement value) {
        int p;
        try { p = value.getAsBigDecimal().intValueExact(); }
        catch (ArithmeticException | NumberFormatException e) { throw new ToolException("invalid_argument", "Expected an integer port"); }
        if (p != 0 && (p < 1024 || p > 65535)) throw new ToolException("invalid_argument", "Use 0 or a port from 1024 to 65535");
        return p;
    }

    private static JsonObject spec(String name) {
        if (!SPECS.has(name)) throw new ToolException("unknown_command", "Unknown tool: " + name);
        return SPECS.getAsJsonObject(name);
    }

    private static String choice(String value, String... options) {
        if (!Arrays.asList(options).contains(value)) throw new ToolException("invalid_argument", "Expected one of " + Arrays.toString(options));
        return value;
    }

    private String preference(String key, String fallback) {
        return settings.has(key) ? settings.get(key).getAsString() : fallback;
    }

    private static boolean tagged(JsonObject spec, String tag) {
        return spec.getAsJsonArray("tags").contains(new JsonPrimitive(tag));
    }

    static boolean isReadOnly(String name) { return spec(name).get("effect").getAsString().equals("RO"); }

    public static boolean tagged(String name, String tag) { return tagged(spec(name), tag); }

    public boolean enabled(String name) {
        JsonObject s = spec(name);
        JsonObject overrides = settings.getAsJsonObject("overrides");
        String override = "inherit";
        if (overrides != null && overrides.has(name)) override = overrides.get(name).getAsBoolean() ? "allow" : "deny";
        Map<String,String> facts = Map.of("access.recovery", Boolean.toString(tagged(s,"recovery")),
                "access.security", preference("security","Standard"), "access.effect", s.get("effect").getAsString(),
                "access.override", override, "access.preset", preference("preset","Full"),
                "access.visual", Boolean.toString(tagged(s,"visual")));
        StringJoiner key = new StringJoiner("|");
        for (JsonElement fact : POLICY.getAsJsonArray("facts")) key.add(Objects.requireNonNull(facts.get(fact.getAsString())));
        return ALLOWED.contains(key.toString());
    }

    public JsonObject validate(String name, JsonObject supplied) {
        JsonObject args = spec(name).getAsJsonObject("args");
        if (!enabled(name)) throw new ToolException("tool_disabled", "Project access settings disable " + name);
        for (String key : supplied.keySet()) if (!args.has(key))
            throw new ToolException("invalid_argument", name + ": unknown argument " + key);
        JsonObject normalized = new JsonObject();
        for (var entry : args.entrySet()) {
            JsonObject param = entry.getValue().getAsJsonObject();
            String key = entry.getKey();
            JsonElement value = supplied.has(key) ? supplied.get(key) : param.get("default");
            if (value == null || !matches(param.get("type").getAsString(), value))
                throw new ToolException("invalid_argument", name + ": invalid or missing " + key);
            normalized.add(key, value.deepCopy());
        }
        return normalized;
    }

    private static boolean matches(String type, JsonElement value) {
        JsonPrimitive scalar = value.isJsonPrimitive() ? value.getAsJsonPrimitive() : null;
        return switch (type) {
            case "string" -> scalar != null && scalar.isString();
            case "bool" -> scalar != null && scalar.isBoolean();
            case "float" -> scalar != null && scalar.isNumber() && Double.isFinite(scalar.getAsDouble());
            case "int" -> scalar != null && scalar.isNumber() && scalar.toString().matches("-?(0|[1-9][0-9]*)")
                    && scalar.getAsBigInteger().bitLength() < 32;
            case "list" -> value.isJsonArray();
            case "dict" -> value.isJsonObject();
            case "any" -> true;
            default -> false;
        };
    }

    private static JsonObject field(String key, Object value) {
        JsonObject json = new JsonObject(); json.add(key, new Gson().toJsonTree(value)); return json;
    }
    private JsonObject update(String key, JsonElement value) throws IOException {
        JsonObject next = settings.deepCopy(); next.add(key, value);
        if (key.equals("preset")) next.remove("overrides");
        save(next);
        return field(key, value);
    }

    public void verifyRoutes(Map<String,Operation> operations) {
        if (!operations.keySet().equals(SPECS.keySet())) {
            Set<String> absent = new TreeSet<>(SPECS.keySet()); absent.removeAll(operations.keySet());
            Set<String> extra = new TreeSet<>(operations.keySet()); extra.removeAll(SPECS.keySet());
            throw new IllegalStateException("DSL/runtime mismatch; missing=" + absent + ", extra=" + extra);
        }
    }

    public void register(Map<String,Operation> ops) {
        ops.put("get_mcp_port", a -> field("port", configuredPort()));
        ops.put("set_mcp_port", a -> update("port", new JsonPrimitive(port(a.get("port")))));
        ops.put("get_mcp_security_level", a -> field("level", preference("security","Standard")));
        ops.put("set_mcp_security_level", a -> {
            update("security", a.get("level")); return field("level", a.get("level"));
        });
        ops.put("is_mcp_tool_enabled", a -> field("enabled", enabled(a.get("tool_name").getAsString())));
        ops.put("set_mcp_tool_enabled", a -> {
            String name = a.get("tool_name").getAsString();
            if (tagged(spec(name), "recovery")) throw new ToolException("invalid_argument", "Access controls must remain reachable");
            JsonObject overrides = settings.has("overrides") ? settings.getAsJsonObject("overrides").deepCopy() : new JsonObject();
            overrides.add(name, a.get("enabled")); update("overrides", overrides); return field("enabled", enabled(name));
        });
        ops.put("get_mcp_tool_names", a -> field("tools", SPECS.keySet()));
        ops.put("apply_mcp_tool_preset", a -> update("preset", a.get("preset")));
        ops.put("get_mcp_catalog_categories", a -> {
            Map<String,List<String>> categories = new TreeMap<>();
            SPECS.entrySet().forEach(e -> categories.computeIfAbsent(e.getValue().getAsJsonObject().get("category").getAsString(), k -> new ArrayList<>()).add(e.getKey()));
            return field("categories", categories);
        });
        ops.put("describe_tool", a -> spec(a.get("tool_name").getAsString()).deepCopy());
        ops.put("get_capabilities", a -> {
            JsonObject out = field("tools", SPECS.keySet()); JsonObject contracts = new JsonObject();
            SPECS.entrySet().forEach(e -> {
                JsonElement claim = e.getValue().getAsJsonObject().get("contract");
                if (!claim.isJsonNull()) contracts.addProperty(claim.getAsString(), e.getKey());
            });
            out.add("contracts", contracts); return out;
        });
    }
}
