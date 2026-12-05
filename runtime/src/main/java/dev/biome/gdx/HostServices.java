package dev.biome.gdx;

import com.badlogic.gdx.ApplicationLogger;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.graphics.Texture;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Default desktop services. Construct and dispose on the render thread. */
public final class HostServices implements AutoCloseable {
    private static final int CAPTURE_PIXELS = 720_000;
    private final HostFiles files;
    private final HostCompiler compilation;
    private final Path project;
    private final Path settingsPath;
    private final AssetManager assets;
    private final HostLog log;
    private final JsonObject settings;
    private String playState = "stopped";

    public HostServices(Path project) throws IOException {
        this.project = project.toRealPath();
        files = new HostFiles(this.project);
        settingsPath = files.resolve("biome-project-settings.json");
        settings = readSettings();
        settings.entrySet().forEach(entry -> applySetting(entry.getKey(), entry.getValue()));
        compilation = new HostCompiler(files);
        assets = new AssetManager(name -> new FileHandle(this.project.resolve(name).toFile()));
        log = new HostLog(Gdx.app.getApplicationLogger());
        Gdx.app.setApplicationLogger(log);
    }

    private JsonObject readSettings() throws IOException {
        if (!Files.exists(settingsPath)) return new JsonObject();
        if (Files.size(settingsPath) > 16_384) throw new IOException("Project settings exceed size limit");
        JsonObject readable = JsonParser.parseString(Files.readString(settingsPath)).getAsJsonObject();
        for (var entry : readable.entrySet()) validateSetting(entry.getKey(), entry.getValue());
        return readable;
    }

    public void register(Map<String, Operation> routes) {
        routes.put("list_assets", this::listAssets);
        routes.put("get_asset_info", args -> assetInfo(assetPath(string(args, "path"))));
        routes.put("load_asset", this::loadAsset);
        routes.put("unload_asset", this::unloadAsset);
        routes.put("get_console_logs", log::logs);
        routes.put("mark_console", args -> log.mark());
        routes.put("get_console_logs_since", log::since);
        routes.put("enter_play_mode", args -> play("playing"));
        routes.put("exit_play_mode", args -> play("stopped"));
        routes.put("pause_play_mode", args -> {
            if (playState.equals("stopped")) throw new IllegalArgumentException("Start preview before pausing");
            return play("paused");
        });
        routes.put("get_play_state", args -> playStatus());
        routes.put("is_playing", args -> playStatus());
        routes.put("screenshot", this::capture);
        routes.put("screenshot_game", this::capture);
        routes.put("read_file", files::read);
        routes.put("write_file", files::write);
        routes.put("list_dir", files::list);
        routes.put("search_files", files::search);
        routes.put("get_project_setting", this::getSetting);
        routes.put("set_project_setting", this::setSetting);
        routes.put("get_compile_errors", args -> compilation.errors());
        routes.put("is_compiling", args -> compilationStatus());
        routes.put("sync_compilation", compilation);
        routes.put("get_runtime_info", args -> runtimeInfo());
    }

    public JsonObject compilationStatus() {
        return compilation.status();
    }

    public boolean isPlaying() {
        return playState.equals("playing");
    }

    private JsonObject play(String state) {
        if (!state.equals(playState)) Gdx.app.log("Biome preview", state);
        playState = state;
        return playStatus();
    }

    private JsonObject playStatus() {
        var result = new JsonObject();
        result.addProperty("state", playState);
        result.addProperty("is_playing", isPlaying());
        return result;
    }

    private Path assetPath(String name) throws IOException {
        if (Path.of(name).getRoot() != null) throw new IllegalArgumentException("Expected a relative asset path");
        Path path = files.resolve(name.startsWith("assets/") || name.equals("assets") ? name : "assets/" + name);
        if (!path.startsWith(project.resolve("assets"))) throw new IllegalArgumentException("Expected an asset path");
        return path;
    }

    private JsonObject listAssets(JsonObject args) throws IOException {
        var entries = new JsonArray();
        for (Path path : files.scan(assetPath(string(args, "path")), 12, string(args, "filter_pattern"), true)) {
            entries.add(assetInfo(path));
        }
        var result = new JsonObject();
        result.add("assets", entries);
        return result;
    }

    private JsonObject assetInfo(Path path) throws IOException {
        if (!Files.isRegularFile(path)) throw new IllegalArgumentException("Asset file does not exist");
        String name = files.relative(path);
        JsonObject result = files.info(path);
        boolean loaded = assets.isLoaded(name);
        result.addProperty("loaded", loaded);
        result.addProperty("loadable_texture", HostTexture.supports(name));
        if (loaded) {
            result.addProperty("type", assets.getAssetType(name).getSimpleName());
            result.addProperty("references", assets.getReferenceCount(name));
            Texture texture = assets.get(name, Texture.class);
            result.addProperty("width", texture.getWidth());
            result.addProperty("height", texture.getHeight());
        }
        return result;
    }

    private JsonObject loadAsset(JsonObject args) throws IOException {
        Path path = assetPath(string(args, "path"));
        String name = files.relative(path);
        HostTexture.readValidated(path);
        assets.load(name, Texture.class);
        assets.finishLoading();
        JsonObject result = assetInfo(path);
        result.addProperty("status", "loaded");
        return result;
    }

    private JsonObject unloadAsset(JsonObject args) throws IOException {
        Path path = assetPath(string(args, "path"));
        String name = files.relative(path);
        if (!assets.isLoaded(name)) throw new IllegalArgumentException("Asset is not loaded");
        assets.unload(name);
        var result = new JsonObject();
        result.addProperty("path", name);
        result.addProperty("loaded", assets.isLoaded(name));
        result.addProperty("status", "unloaded");
        return result;
    }

    private JsonObject capture(JsonObject args) throws IOException {
        String camera = string(args, "camera");
        if (!Set.of("", "scene", "game").contains(camera)) {
            throw new IllegalArgumentException("This Stage exposes the scene and game views of its current framebuffer");
        }
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        if (width <= 0 || height <= 0 || (long) width * height > 16_777_216) {
            throw new IllegalArgumentException("Framebuffer dimensions are unavailable or exceed the capture limit");
        }
        Pixmap original = Pixmap.createFromFrameBuffer(0, 0, width, height);
        Pixmap resized = null;
        var encoder = new PixmapIO.PNG();
        try (var output = new ByteArrayOutputStream()) {
            Pixmap source = original;
            if ((long) width * height > CAPTURE_PIXELS) {
                double ratio = Math.sqrt((double) CAPTURE_PIXELS / ((long) width * height));
                resized = new Pixmap(Math.max(1, (int) (width * ratio)), Math.max(1, (int) (height * ratio)),
                        Pixmap.Format.RGBA8888);
                resized.setBlending(Pixmap.Blending.None);
                resized.drawPixmap(original, 0, 0, width, height, 0, 0, resized.getWidth(), resized.getHeight());
                source = resized;
            }
            var pixels = source.getPixels();
            for (int i = 3; i < pixels.capacity(); i += 4) pixels.put(i, (byte) 255);
            encoder.setFlipY(true);
            encoder.write(output, source);
            var result = new JsonObject();
            result.addProperty("width", source.getWidth());
            result.addProperty("height", source.getHeight());
            result.addProperty("mime_type", "image/png");
            result.addProperty("data", Base64.getEncoder().encodeToString(output.toByteArray()));
            return result;
        } finally {
            encoder.dispose();
            original.dispose();
            if (resized != null) resized.dispose();
        }
    }

    private JsonObject runtimeInfo() {
        var result = new JsonObject();
        result.addProperty("backend", Gdx.app.getType().name());
        result.addProperty("fps", Gdx.graphics.getFramesPerSecond());
        result.addProperty("width", Gdx.graphics.getWidth());
        result.addProperty("height", Gdx.graphics.getHeight());
        result.addProperty("back_buffer_width", Gdx.graphics.getBackBufferWidth());
        result.addProperty("back_buffer_height", Gdx.graphics.getBackBufferHeight());
        result.addProperty("gl_renderer", Gdx.graphics.getGLVersion().getRendererString());
        result.addProperty("play_state", playState);
        return result;
    }

    private JsonObject getSetting(JsonObject args) {
        String key = string(args, "key");
        JsonElement value = switch (key) {
            case "graphics.continuous_rendering" -> new com.google.gson.JsonPrimitive(Gdx.graphics.isContinuousRendering());
            case "graphics.width" -> new com.google.gson.JsonPrimitive(Gdx.graphics.getWidth());
            case "graphics.height" -> new com.google.gson.JsonPrimitive(Gdx.graphics.getHeight());
            case "window.title" -> settings.get("window.title");
            default -> args.get("default");
        };
        var result = new JsonObject();
        result.addProperty("key", key);
        result.add("value", value == null ? JsonNull.INSTANCE : value);
        return result;
    }

    private JsonObject setSetting(JsonObject args) throws IOException {
        String key = string(args, "key");
        JsonElement value = args.get("value");
        validateSetting(key, value);
        JsonObject updated = settings.deepCopy();
        updated.add(key, value);
        files.resolve("biome-project-settings.json"); // Recheck the public write target.
        HostFiles.atomicWrite(settingsPath, updated.toString() + System.lineSeparator());
        applySetting(key, value);
        settings.add(key, value);
        var result = new JsonObject();
        result.addProperty("key", key);
        result.add("value", value);
        result.addProperty("status", "updated");
        return result;
    }

    private static void validateSetting(String key, JsonElement value) {
        if (value == null || !value.isJsonPrimitive()) throw new IllegalArgumentException("Expected a scalar setting value");
        switch (key) {
            case "window.title" -> {
                if (!value.getAsJsonPrimitive().isString() || value.getAsString().isBlank()
                        || value.getAsString().length() > 80 || value.getAsString().chars().anyMatch(Character::isISOControl)) {
                    throw new IllegalArgumentException("Expected a window title of 1–80 printable characters");
                }
            }
            case "graphics.continuous_rendering" -> {
                if (!value.getAsJsonPrimitive().isBoolean()) throw new IllegalArgumentException("Expected a Boolean");
            }
            default -> throw new IllegalArgumentException("Unsupported setting: " + key);
        }
    }

    private static void applySetting(String key, JsonElement value) {
        switch (key) {
            case "window.title" -> Gdx.graphics.setTitle(value.getAsString());
            case "graphics.continuous_rendering" -> Gdx.graphics.setContinuousRendering(value.getAsBoolean());
            default -> throw new IllegalArgumentException("Unsupported setting: " + key);
        }
    }

    static String string(JsonObject args, String key) {
        JsonElement value = args.get(key);
        if (value == null || value.isJsonNull()) return "";
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Expected a string for " + key);
        }
        return value.getAsString();
    }

    @Override
    public void close() {
        if (Gdx.app.getApplicationLogger() == log) Gdx.app.setApplicationLogger(log.delegate);
        compilation.close();
        assets.dispose();
    }

    private static final class HostLog implements ApplicationLogger {
        private record Line(long sequence, String level, String tag, String message, long timestamp) {
            JsonObject json() {
                var out = new JsonObject();
                out.addProperty("sequence", sequence);
                out.addProperty("level", level);
                out.addProperty("tag", tag);
                out.addProperty("message", message);
                out.addProperty("timestamp", timestamp);
                return out;
            }
        }

        final ApplicationLogger delegate;
        final ArrayDeque<Line> entries = new ArrayDeque<>();
        final String generation = UUID.randomUUID().toString();
        long sequence;

        HostLog(ApplicationLogger delegate) {
            this.delegate = delegate;
        }

        private synchronized void record(String level, String tag, String message, Throwable cause) {
            String readable = message + (cause == null ? "" : " (" + cause + ")");
            if (readable.length() > 4096) readable = readable.substring(0, 4096);
            if (entries.size() == 256) entries.removeFirst();
            entries.addLast(new Line(++sequence, level, tag, readable, System.currentTimeMillis()));
        }

        @Override public void log(String tag, String msg) { log(tag, msg, null); }
        @Override public void log(String tag, String msg, Throwable error) {
            record("info", tag, msg, error);
            if (error == null) delegate.log(tag, msg); else delegate.log(tag, msg, error);
        }
        @Override public void error(String tag, String msg) { error(tag, msg, null); }
        @Override public void error(String tag, String msg, Throwable error) {
            record("error", tag, msg, error);
            if (error == null) delegate.error(tag, msg); else delegate.error(tag, msg, error);
        }
        @Override public void debug(String tag, String msg) { debug(tag, msg, null); }
        @Override public void debug(String tag, String msg, Throwable error) {
            record("debug", tag, msg, error);
            if (error == null) delegate.debug(tag, msg); else delegate.debug(tag, msg, error);
        }

        synchronized JsonObject mark() {
            var result = new JsonObject();
            result.addProperty("mark_id", generation + ":" + sequence);
            return result;
        }

        synchronized JsonObject logs(JsonObject args) {
            int count = args.get("count").getAsInt();
            if (count < 1 || count > 256) throw new IllegalArgumentException("count must be between 1 and 256");
            String level = string(args, "level").toLowerCase(Locale.ROOT);
            if (!Set.of("all", "info", "error", "debug").contains(level)) throw new IllegalArgumentException("Unknown log level");
            return collect(count, level, -1, "(no console entries)");
        }

        synchronized JsonObject since(JsonObject args) {
            String mark = string(args, "mark_id");
            if (!mark.startsWith(generation + ":")) throw new IllegalArgumentException("Unknown log mark");
            long offset = Long.parseLong(mark.substring(generation.length() + 1));
            if (offset < 0 || offset > sequence) throw new IllegalArgumentException("Unknown log mark");
            var response = collect(256, "all", offset, "(no entries since mark)");
            response.addProperty("truncated", !entries.isEmpty() && offset + 1 < entries.getFirst().sequence());
            return response;
        }

        private JsonObject collect(int limit, String level, long offset, String empty) {
            var filtered = entries.stream()
                    .filter(entry -> entry.sequence() > offset && (level.equals("all") || level.equals(entry.level())))
                    .toList();
            var items = new JsonArray();
            filtered.subList(Math.max(0, filtered.size() - limit), filtered.size())
                    .forEach(entry -> items.add(entry.json()));
            var result = new JsonObject();
            result.add("entries", items);
            if (items.isEmpty()) result.addProperty("message", empty);
            return result;
        }
    }
}
