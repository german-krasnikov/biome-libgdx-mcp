package dev.biome.gdx;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

final class HostRuntimeTest {
    @TempDir Path project;

    @Test
    void disconnectCancelsQueuedMutationAndRestartInvalidatesOldDiscovery() throws Exception {
        Application previous = Gdx.app;
        var posted = new LinkedBlockingQueue<Boolean>();
        Gdx.app = stubApplication(posted);
        try {
            var catalog = new ToolCatalog(project);
            var operations = stubOperations(catalog);
            var mutations = new AtomicInteger();
            operations.put("enter_play_mode", args -> {
                mutations.incrementAndGet();
                return new JsonObject();
            });

            JsonObject first;
            Path oldDiscovery;
            try (var runtime = BiomeRuntime.start(project, operations, catalog)) {
                oldDiscovery = discovery();
                first = readJson(oldDiscovery);
                assertEquals(runtime.port(), first.get("port").getAsInt());
                invalidToken(runtime.port(), "0".repeat(64));
                assertEquals("Listen", runtime.state());

                try (var client = new Client(runtime.port())) {
                    assertEquals(first.get("generation"), client.hello(first.get("token").getAsString())
                            .getAsJsonObject("result").get("generation"));
                    assertEquals("Up", runtime.state());
                    client.send("enter_play_mode", new JsonObject());
                    assertEquals(true, posted.poll(2, TimeUnit.SECONDS));
                    // Simulate stopping render callbacks while a client disconnects.
                }
                assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
                    while (runtime.connectedClients() != 0) Thread.sleep(5);
                });
                runtime.beforeRender();
                assertEquals(0, mutations.get());
            }
            assertFalse(Files.exists(oldDiscovery));

            try (var runtime = BiomeRuntime.start(project, operations, catalog)) {
                JsonObject second = readJson(discovery());
                assertNotEquals(first.get("generation"), second.get("generation"));
                invalidToken(runtime.port(), first.get("token").getAsString());
                try (var client = new Client(runtime.port())) {
                    assertEquals(second.get("generation"), client.hello(second.get("token").getAsString())
                            .getAsJsonObject("result").get("generation"));
                    client.send("enter_play_mode", new JsonObject());
                    assertEquals(true, posted.poll(2, TimeUnit.SECONDS));
                    runtime.beforeRender();
                    assertTrue(client.response().has("result"));
                    runtime.beforeRender();
                    assertEquals(1, mutations.get());
                }
            }
        } finally {
            Gdx.app = previous;
        }
    }

    @Test
    void deadlineClosesClaimedMutationTransportButReportsCanceledQueuedMutation() throws Exception {
        Application previous = Gdx.app;
        var posted = new LinkedBlockingQueue<Boolean>();
        Gdx.app = stubApplication(posted);
        try {
            var catalog = new ToolCatalog(project);
            var operations = stubOperations(catalog);
            var mutations = new AtomicInteger();
            operations.put("enter_play_mode", args -> {
                mutations.incrementAndGet();
                return new JsonObject();
            });
            var claimedClient = new Client[1];
            var queuedClient = new Client[1];
            operations.put("pause_play_mode", args -> {
                assertThrows(EOFException.class, claimedClient[0]::response);
                var queuedResponse = queuedClient[0].response();
                assertEquals("timeout", queuedResponse.getAsJsonObject("error").get("code").getAsString());
                mutations.incrementAndGet();
                return new JsonObject();
            });
            try (var runtime = BiomeRuntime.start(project, operations, catalog);
                 var claimed = new Client(runtime.port());
                 var queued = new Client(runtime.port())) {
                String token = readJson(discovery()).get("token").getAsString();
                assertTrue(claimed.hello(token).has("result"));
                assertTrue(queued.hello(token).has("result"));
                claimedClient[0] = claimed;
                queuedClient[0] = queued;
                claimed.socket.setSoTimeout(12_000);
                queued.socket.setSoTimeout(12_000);
                claimed.send("pause_play_mode", new JsonObject());
                assertEquals(true, posted.poll(2, TimeUnit.SECONDS));
                queued.send("enter_play_mode", new JsonObject());
                assertEquals(true, posted.poll(2, TimeUnit.SECONDS));
                runtime.beforeRender();
                assertEquals(1, mutations.get());
            }
        } finally {
            Gdx.app = previous;
        }
    }

    @Test
    void oversizedMutationResultConfirmsCompletion() throws Exception {
        Application previous = Gdx.app;
        var posted = new LinkedBlockingQueue<Boolean>();
        Gdx.app = stubApplication(posted);
        try {
            var catalog = new ToolCatalog(project);
            var operations = stubOperations(catalog);
            operations.put("enter_play_mode", args -> {
                var response = new JsonObject();
                response.addProperty("large", "a".repeat(10_000_000));
                return response;
            });
            try (var runtime = BiomeRuntime.start(project, operations, catalog);
                 var client = new Client(runtime.port())) {
                client.hello(readJson(discovery()).get("token").getAsString());
                client.send("enter_play_mode", new JsonObject());
                assertEquals(true, posted.poll(2, TimeUnit.SECONDS));
                runtime.beforeRender();
                var result = client.response().getAsJsonObject("result");
                assertTrue(result.get("result_omitted").getAsBoolean());
                assertEquals("completed", result.get("status").getAsString());
            }
        } finally {
            Gdx.app = previous;
        }
    }

    private static Application stubApplication(LinkedBlockingQueue<Boolean> posted) {
        return (Application) Proxy.newProxyInstance(Application.class.getClassLoader(),
                new Class<?>[]{Application.class}, (ignored, method, args) -> {
                    if (method.getName().equals("postRunnable")) posted.add(true);
                    return null;
                });
    }

    private static HashMap<String, Operation> stubOperations(ToolCatalog catalog) throws Exception {
        var template = new HashMap<String, Operation>();
        catalog.register(template);
        var operations = new HashMap<String, Operation>();
        for (var entry : template.get("get_mcp_tool_names").run(new JsonObject()).getAsJsonArray("tools")) {
            String name = entry.getAsString();
            if (!name.equals("get_editor_status")) operations.put(name, args -> new JsonObject());
        }
        return operations;
    }

    @Test
    void projectScanOmitsLinksAndWriteRejectsSourceAndTraversal() throws Exception {
        Files.createDirectories(project.resolve("assets"));
        Files.createDirectories(project.resolve("build/nested"));
        Files.writeString(project.resolve("build/nested/invisible.txt"), "hidden build product");
        Files.writeString(project.resolve("assets/visible.txt"), "asset");
        var files = new HostFiles(project);
        assertEquals(1, files.scan(project, 12, "*.txt", true).size());
        assertThrows(IllegalArgumentException.class, () -> files.resolve("assets/../build"));
        assertThrows(IllegalArgumentException.class, () -> files.resolve("/etc/passwd"));
        var mutation = new JsonObject();
        mutation.addProperty("path", "src/main/java/Injected.java");
        mutation.addProperty("content", "class Injected {}");
        assertThrows(IllegalArgumentException.class, () -> files.write(mutation));
        try {
            Files.createSymbolicLink(project.resolve("assets/link.txt"), project.resolve("build/nested/invisible.txt"));
        } catch (UnsupportedOperationException | IOException ignored) {
            assumeTrue(false, "Symbolic links unsupported");
        }
        assertThrows(IllegalArgumentException.class, () -> files.resolve("assets/link.txt"));
        assertEquals(1, files.scan(project.resolve("assets"), 12, "*.txt", true).size());
    }

    @Test
    void closingCompilerStopsPublicationAndRejectsNewWork() throws Exception {
        Path directory = Files.createDirectories(project.resolve("src/main/java"));
        Files.writeString(directory.resolve("Demo.java"), "final class Demo {}");
        var compiler = new HostCompiler(new HostFiles(project));
        var args = new JsonObject();
        args.addProperty("timeout", 60.0);
        var pending = compiler.start(args);
        JsonObject started = compiler.status();
        compiler.close();
        JsonObject closed = compiler.status();
        assertFalse(closed.get("compiling").getAsBoolean());
        assertEquals(started.get("run_id"), closed.get("run_id"));
        assertThrows(IllegalStateException.class, () -> compiler.start(args));
        assertEquals(closed, pending.get(2, TimeUnit.SECONDS));
        Thread.sleep(200);
        assertEquals(closed, compiler.status());
    }

    @Test
    void compilerTimeoutOfOneWaiterDoesNotCancelSharedRun() throws Exception {
        Path directory = Files.createDirectories(project.resolve("src/main/java"));
        Files.writeString(directory.resolve("Demo.java"), "final class Demo {}");
        try (var compiler = new HostCompiler(new HostFiles(project))) {
            var brief = new JsonObject();
            brief.addProperty("timeout", 0.001);
            var patient = new JsonObject();
            patient.addProperty("timeout", 10.0);
            CompletableFuture<JsonObject> patientlyWaiting;
            String runId;
            synchronized (compiler) {
                var timingOut = compiler.start(brief);
                runId = compiler.status().get("run_id").getAsString();
                patientlyWaiting = compiler.start(patient);
                var elapsed = assertThrows(ExecutionException.class, () -> timingOut.get(10, TimeUnit.SECONDS));
                var timeout = assertInstanceOf(ToolException.class, elapsed.getCause());
                assertEquals("timeout", timeout.code());
                assertTrue(timeout.getMessage().contains(runId));
                assertTrue(compiler.status().get("compiling").getAsBoolean());
            }
            JsonObject completed = patientlyWaiting.get(10, TimeUnit.SECONDS);
            assertEquals("succeeded", completed.get("state").getAsString(), completed::toString);
            assertEquals(runId, completed.get("run_id").getAsString());
        }
    }

    private Path discovery() throws IOException {
        try (var candidates = Files.list(project.resolve("temp/biome-mcp"))) {
            return candidates.filter(path -> path.getFileName().toString().startsWith("port-")).findFirst().orElseThrow();
        }
    }

    private static JsonObject readJson(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    private static void invalidToken(int port, String token) throws IOException {
        try (var client = new Client(port)) {
            assertEquals("unauthorized", client.hello(token).getAsJsonObject("error").get("code").getAsString());
        }
    }

    private static final class Client implements AutoCloseable {
        private final Socket socket;
        private final DataOutputStream output;
        private final DataInputStream input;
        private int id;

        Client(int port) throws IOException {
            socket = new Socket("127.0.0.1", port);
            socket.setSoTimeout(2000);
            output = new DataOutputStream(socket.getOutputStream());
            input = new DataInputStream(socket.getInputStream());
        }

        JsonObject hello(String token) throws IOException {
            var args = new JsonObject();
            args.addProperty("token", token);
            send("hello", args);
            return response();
        }

        void send(String command, JsonObject args) throws IOException {
            var frame = new JsonObject();
            frame.addProperty("id", ++id);
            frame.addProperty("cmd", command);
            frame.add("args", args);
            byte[] data = frame.toString().getBytes(StandardCharsets.UTF_8);
            output.writeInt(data.length);
            output.write(data);
            output.flush();
        }

        JsonObject response() throws IOException {
            byte[] payload = new byte[input.readInt()];
            input.readFully(payload);
            JsonObject frame = JsonParser.parseString(new String(payload, StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals(id, frame.get("id").getAsInt());
            return frame;
        }

        @Override public void close() throws IOException {
            socket.close();
        }
    }
}
