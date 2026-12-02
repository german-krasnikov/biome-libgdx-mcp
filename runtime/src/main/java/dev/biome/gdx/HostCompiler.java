package dev.biome.gdx;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;

final class HostCompiler implements Operation, AutoCloseable {
    private record Report(String state, JsonArray diagnostics, int sources, String runId) {}

    private final HostFiles files;
    private final ExecutorService compiler = Executors.newSingleThreadExecutor(job -> {
        Thread thread = new Thread(job, "biome-javac");
        thread.setDaemon(true);
        return thread;
    });
    private boolean closed;
    private CompletableFuture<Report> currentRun;
    private volatile Report report = new Report("idle", new JsonArray(), 0, "");

    HostCompiler(HostFiles files) throws IOException {
        this.files = files;
    }

    @Override
    public JsonObject run(JsonObject args) {
        throw new IllegalStateException("Start the Java diagnostics operation asynchronously");
    }

    @Override
    public CompletableFuture<JsonObject> start(JsonObject args) {
        double seconds = args.get("timeout").getAsDouble();
        if (!Double.isFinite(seconds) || seconds <= 0 || seconds > 300) {
            throw new IllegalArgumentException("timeout must be greater than 0 and at most 300 seconds");
        }
        var run = startRun();
        return run.completion().thenApply(HostCompiler::statusFor)
                .orTimeout(Math.max(1, (long) Math.ceil(seconds * 1000)), TimeUnit.MILLISECONDS)
                .exceptionally(error -> {
                    if (error instanceof TimeoutException) {
                        throw new ToolException("timeout", "Stopped waiting for javac run " + run.id()
                                + "; check compile_status for its outcome");
                    }
                    throw new CompletionException(error);
                });
    }

    private record Run(String id, CompletableFuture<Report> completion) {}

    private synchronized Run startRun() {
        if (closed) throw new IllegalStateException("Java diagnostics service is closed");
        if (ToolProvider.getSystemJavaCompiler() == null) {
            throw new IllegalArgumentException("Java diagnostics require a JDK with the javac compiler");
        }
        if (!report.state().equals("compiling")) {
            String runId = UUID.randomUUID().toString();
            currentRun = new CompletableFuture<>();
            report = new Report("compiling", new JsonArray(), 0, runId);
            compiler.execute(() -> compile(runId));
        }
        return new Run(report.runId(), currentRun);
    }

    JsonObject status() {
        return statusFor(report);
    }

    private static JsonObject statusFor(Report current) {
        var result = new JsonObject();
        result.addProperty("state", current.state());
        result.addProperty("compiling", current.state().equals("compiling"));
        result.addProperty("sources", current.sources());
        result.addProperty("run_id", current.runId());
        result.addProperty("compiler", "javac");
        return result;
    }

    JsonObject errors() {
        var result = new JsonObject();
        Report current = report;
        result.add("errors", current.diagnostics().deepCopy());
        result.addProperty("run_id", current.runId());
        return result;
    }

    private synchronized void publish(Report next) {
        if (!closed) {
            report = next;
            currentRun.complete(next);
        }
    }

    private void compile(String runId) {
        var diagnostics = new JsonArray();
        var collector = new DiagnosticCollector<JavaFileObject>();
        int count = 0;
        Path output = null;
        try {
            Path sources = files.resolve("src/main/java");
            List<Path> inputs = files.scan(sources, 16, "*.java", true).stream()
                    .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)).toList();
            count = inputs.size();
            if (inputs.isEmpty()) throw new IOException("No Java source files found in src/main/java");
            output = Files.createTempDirectory("biome-javac-");
            var javac = ToolProvider.getSystemJavaCompiler();
            if (Thread.currentThread().isInterrupted()) return;
            boolean compiled;
            try (var manager = javac.getStandardFileManager(collector, Locale.ROOT, null)) {
                var options = List.of("-proc:none", "-implicit:none", "-Xmaxerrs", "50", "--release", "17", "-classpath",
                        System.getProperty("java.class.path"), "-sourcepath", output.toString(), "-d", output.toString());
                compiled = javac.getTask(null, manager, collector, options, null,
                        manager.getJavaFileObjectsFromPaths(inputs)).call();
            }
            for (Diagnostic<? extends JavaFileObject> diagnostic : collector.getDiagnostics()) {
                if (diagnostic.getKind() != Diagnostic.Kind.ERROR) continue;
                var entry = new JsonObject();
                entry.addProperty("message", diagnostic.getMessage(Locale.ROOT));
                entry.addProperty("line", diagnostic.getLineNumber());
                entry.addProperty("column", diagnostic.getColumnNumber());
                if (diagnostic.getSource() != null) {
                    Path source = Path.of(diagnostic.getSource().toUri()).normalize();
                    if (source.startsWith(sources)) entry.addProperty("path", files.relative(source));
                }
                diagnostics.add(entry);
            }
            publish(new Report(compiled ? "succeeded" : "failed", diagnostics, count, runId));
        } catch (Exception error) {
            var entry = new JsonObject();
            entry.addProperty("message", error.getMessage());
            diagnostics.add(entry);
            publish(new Report("failed", diagnostics, count, runId));
        } finally {
            if (output != null) {
                try (var paths = Files.walk(output)) {
                    for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Scratch compilation output is isolated from the project.
                }
            }
        }
    }

    @Override
    public synchronized void close() {
        closed = true;
        if (report.state().equals("compiling")) {
            report = new Report("canceled", new JsonArray(), 0, report.runId());
            currentRun.complete(report);
        }
        compiler.shutdownNow();
    }
}
