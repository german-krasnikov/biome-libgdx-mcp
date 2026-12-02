package dev.biome.gdx;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class HostFiles {
    private static final long TEXT_MAX = 128 * 1024;
    private static final int SCAN_LIMIT = 4_096;
    private static final int RESULT_LIMIT = 256;
    private static final Set<String> PRIVATE = Set.of(".git", ".gradle", ".idea", ".vscode", "build", "temp");
    private static final Set<String> TEXT_ASSETS = Set.of("txt", "json", "csv", "md");
    private final Path project;

    HostFiles(Path project) throws IOException {
        this.project = project.toRealPath();
    }

    Path resolve(String name) throws IOException {
        if (!project.equals(project.toRealPath())) {
            throw new IllegalArgumentException("Project root changed its canonical path");
        }
        Path relative = Path.of(name.isBlank() ? "." : name);
        if (relative.getRoot() != null || name.contains("\\")) throw new IllegalArgumentException("Expected a project-relative path");
        Path cursor = project;
        for (Path piece : relative) {
            String part = piece.toString();
            if (part.equals(".")) continue;
            if (!visible(part)) {
                throw new IllegalArgumentException("Path is outside the visible project");
            }
            cursor = cursor.resolve(part);
            try {
                var attrs = Files.readAttributes(cursor, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (attrs.isSymbolicLink() || attrs.isOther()) {
                    throw new IllegalArgumentException("Symbolic link and special file paths are unavailable");
                }
            } catch (NoSuchFileException ignored) {
                // A missing entry can be a new write target.
            }
        }
        return cursor;
    }

    private static boolean visible(String part) {
        return !part.startsWith(".") && !PRIVATE.contains(part.toLowerCase(Locale.ROOT));
    }

    String relative(Path path) {
        return project.relativize(path).toString().replace(java.io.File.separatorChar, '/');
    }

    JsonObject list(JsonObject args) throws IOException {
        return items("entries", scan(resolve(HostServices.string(args, "path")), 1, "*", false));
    }

    JsonObject search(JsonObject args) throws IOException {
        var items = new JsonArray();
        for (Path file : scan(resolve(HostServices.string(args, "in_path")), 12,
                HostServices.string(args, "pattern"), true)) items.add(relative(file));
        var result = new JsonObject();
        result.add("paths", items);
        return result;
    }

    List<Path> scan(Path base, int depth, String pattern, boolean filesOnly) throws IOException {
        if (!Files.isDirectory(base)) throw new IllegalArgumentException("Expected a directory");
        if (pattern.isBlank()) pattern = "*";
        if (pattern.length() > 128) throw new IllegalArgumentException("Pattern exceeds 128 characters");
        var matcher = FileSystems.getDefault().getPathMatcher("glob:" + pattern);
        var results = new ArrayList<Path>();
        Files.walkFileTree(base, Set.of(), depth, new SimpleFileVisitor<>() {
            int scanned;

            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) {
                if (directory.equals(base)) return FileVisitResult.CONTINUE;
                count();
                if (!visible(directory.getFileName().toString()) || attributes.isOther()) return FileVisitResult.SKIP_SUBTREE;
                visit(directory, !filesOnly);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                count();
                if (visible(file.getFileName().toString()) && !attributes.isSymbolicLink() && !attributes.isOther()) {
                    visit(file, !filesOnly || attributes.isRegularFile());
                }
                return FileVisitResult.CONTINUE;
            }

            private void count() {
                if (++scanned > SCAN_LIMIT) {
                    throw new IllegalArgumentException("Search exceeds scan limit; narrow the path");
                }
            }

            private void visit(Path path, boolean accepted) {
                if (!accepted || !matcher.matches(path.getFileName())) return;
                if (results.size() >= RESULT_LIMIT) {
                    throw new IllegalArgumentException("Search exceeds result limit; narrow the pattern");
                }
                results.add(path);
            }
        });
        results.sort(Comparator.comparing(this::relative));
        return results;
    }

    JsonObject read(JsonObject args) throws IOException {
        Path path = resolve(HostServices.string(args, "path"));
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > TEXT_MAX) {
            throw new IllegalArgumentException("Expected a project text file up to 128 KiB");
        }
        var result = new JsonObject();
        result.addProperty("path", relative(path));
        try (var input = Files.newInputStream(path)) {
            byte[] data = input.readNBytes((int) TEXT_MAX + 1);
            if (data.length > TEXT_MAX) throw new IllegalArgumentException("Text exceeds 128 KiB");
            result.addProperty("content", java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(data)).toString());
        }
        return result;
    }

    JsonObject write(JsonObject args) throws IOException {
        Path path = resolve(HostServices.string(args, "path"));
        String name = relative(path);
        String content = HostServices.string(args, "content");
        if (!name.startsWith("assets/") || !TEXT_ASSETS.contains(extension(name))) {
            throw new IllegalArgumentException("Writes are limited to .txt, .json, .md and .csv inside assets");
        }
        int bytes = content.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        if (bytes > TEXT_MAX) throw new IllegalArgumentException("Text exceeds 128 KiB");
        if (!Files.isDirectory(path.getParent())) throw new IllegalArgumentException("Parent directory does not exist");
        atomicWrite(path, content);
        var result = new JsonObject();
        result.addProperty("path", name);
        result.addProperty("bytes", bytes);
        result.addProperty("status", "written");
        return result;
    }

    static void atomicWrite(Path path, String content) throws IOException {
        Path partial = Files.createTempFile(path.getParent(), ".biome-write-", ".tmp");
        try {
            Files.writeString(partial, content);
            Files.move(partial, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(partial);
        }
    }

    JsonObject items(String field, List<Path> paths) throws IOException {
        var array = new JsonArray();
        for (Path path : paths) array.add(info(path));
        var result = new JsonObject();
        result.add(field, array);
        return result;
    }

    JsonObject info(Path path) throws IOException {
        boolean directory = Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS);
        var result = new JsonObject();
        result.addProperty("path", relative(path));
        result.addProperty("name", path.getFileName().toString());
        result.addProperty("directory", directory);
        result.addProperty("bytes", directory ? 0 : Files.size(path));
        result.addProperty("extension", extension(path.getFileName().toString()));
        return result;
    }

    static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
