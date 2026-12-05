package dev.biome.gdx;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Version;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Loopback-only bridge. Create, drain and close it from the owning ApplicationListener. */
public final class BiomeRuntime implements AutoCloseable {
    private static final int MAX_FRAME = 10_000_000;
    private static final int REQUEST_TIMEOUT_MS = 8_000;
    private static final int IDLE_TIMEOUT_MS = 60_000;
    private static final int MAX_JOBS_PER_FRAME = 16;

    private final Path project;
    private final ToolCatalog catalog;
    private final Application app;
    private final Thread renderThread = Thread.currentThread();
    private final Map<String, Operation> routes;
    private final boolean worldReady;
    private final String generation = UUID.randomUUID().toString();
    private final byte[] token = new SecureRandom().generateSeed(32);
    private final ServerSocket server = new ServerSocket();
    private final Set<Socket> sockets = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicInteger clients = new AtomicInteger();
    private final ArrayBlockingQueue<Request> beforeDraw = new ArrayBlockingQueue<>(32);
    private final ArrayBlockingQueue<Request> afterDraw = new ArrayBlockingQueue<>(32);
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(
            0, 8, 30, TimeUnit.SECONDS, new SynchronousQueue<>(), runnable -> daemon("biome-client", runnable));
    private final Path discovery;

    public static BiomeRuntime start(Path project, Map<String, Operation> operations, ToolCatalog catalog)
            throws IOException {
        return start(project, operations, catalog, null);
    }

    /** Bind a native 3D world that the application renders and closes on this thread. */
    public static BiomeRuntime start(Path project, Map<String, Operation> operations, ToolCatalog catalog,
                                     WorldDomain world) throws IOException {
        return new BiomeRuntime(project, operations, catalog, world);
    }

    private BiomeRuntime(Path project, Map<String, Operation> operations, ToolCatalog catalog,
                         WorldDomain world) throws IOException {
        this.project = project.toRealPath();
        this.catalog = catalog;
        this.worldReady = world != null;
        this.app = Gdx.app;
        if (app == null) throw new IllegalStateException("Start Biome from the application's create callback");
        var bound = new HashMap<>(operations);
        WorldDomain.operations(world).forEach((name, operation) -> {
            if (bound.putIfAbsent(name, operation) != null && world != null) {
                throw new IllegalArgumentException("Duplicate world operation " + name);
            }
        });
        catalog.register(bound);
        bound.put("get_mcp_port", args -> {
            var ports = new JsonObject();
            ports.addProperty("port", catalog.configuredPort());
            ports.addProperty("active_port", port());
            return ports;
        });
        if (bound.putIfAbsent("get_editor_status", args -> status(true)) != null) {
            throw new IllegalArgumentException("get_editor_status is reserved by the runtime");
        }
        catalog.verifyRoutes(bound);
        routes = Map.copyOf(bound);

        try {
            server.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), catalog.configuredPort()));
            discovery = publish();
        } catch (IOException | RuntimeException error) {
            server.close();
            throw error;
        }
        daemon("biome-listener", this::listen).start();
    }

    private static Thread daemon(String name, Runnable runnable) {
        var thread = new Thread(runnable, name);
        thread.setDaemon(true);
        return thread;
    }

    private Path publish() throws IOException {
        Path directory = project;
        for (String folder : new String[]{"temp", "biome-mcp"}) {
            directory = directory.resolve(folder);
            try {
                Files.createDirectory(directory);
            } catch (java.nio.file.FileAlreadyExistsException ignored) {
                if (!ToolCatalog.ordinaryDirectory(directory)) {
                    throw new IOException("Invalid discovery directory");
                }
            }
        }
        Path target = directory.resolve("port-" + generation + ".json");
        Path temporary;
        if (Files.getFileStore(directory).supportsFileAttributeView("posix")) {
            temporary = Files.createTempFile(directory, ".bridge-", null,
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } else {
            temporary = Files.createTempFile(directory, ".bridge-", null);
        }
        try {
            var data = new JsonObject();
            data.addProperty("project_path", project.toString());
            data.addProperty("port", server.getLocalPort());
            data.addProperty("pid", ProcessHandle.current().pid());
            data.addProperty("generation", generation);
            data.addProperty("token", HexFormat.of().formatHex(token));
            Files.writeString(temporary, data.toString());
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
            return target;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void listen() {
        while (!closed.get()) {
            try {
                Socket socket = server.accept();
                sockets.add(socket);
                try {
                    workers.execute(() -> serve(socket));
                } catch (RejectedExecutionException ignored) {
                    sockets.remove(socket);
                    socket.close();
                }
            } catch (IOException error) {
                if (!closed.get()) app.error("Biome", "Loopback listener failed", error);
                return;
            }
        }
    }

    private void serve(Socket socket) {
        boolean authenticated = false;
        try (socket;
             var input = new DataInputStream(socket.getInputStream());
             var output = new DataOutputStream(socket.getOutputStream())) {
            socket.setTcpNoDelay(true);
            socket.setSoTimeout(5_000);
            JsonObject hello = read(input);
            JsonElement id = hello.get("id");
            if (!validId(id)) return;
            if (!"hello".equals(string(hello.get("cmd"))) || !authorized(hello.get("args"))) {
                write(output, id, failure("unauthorized", "Valid bridge authentication is required"));
                return;
            }
            clients.incrementAndGet();
            authenticated = true;
            write(output, id, success(status(false)));
            while (!closed.get()) {
                socket.setSoTimeout(IDLE_TIMEOUT_MS);
                JsonObject message = read(input);
                id = message.get("id");
                if (!validId(id)) return;
                String name = string(message.get("cmd"));
                JsonElement args = message.get("args");
                if (name == null || args == null || !args.isJsonObject()) {
                    write(output, id, failure("invalid_request", "Expected cmd and an args object"));
                    continue;
                }
                Operation op = routes.get(name);
                if (op == null) {
                    write(output, id, failure("unknown_command", "Unknown operation: " + name));
                    continue;
                }
                var queue = ToolCatalog.tagged(name, "after_draw") ? afterDraw : beforeDraw;
                var request = new Request(name, args.getAsJsonObject(), op);
                if (!queue.offer(request)) {
                    write(output, id, failure("busy", "Render queue is full"));
                    continue;
                }
                boolean canceled;
                try {
                    app.postRunnable(() -> {});
                    socket.setSoTimeout(20);
                    awaitResponse(input, request);
                } finally {
                    canceled = request.cancelBeforeStart();
                    queue.remove(request);
                }
                JsonObject response = request.result.getNow(null);
                if (response == null) {
                    if (!canceled) return; // Execution started; a correlated timeout would misstate the outcome.
                    response = failure("timeout", "Render operation deadline expired before execution");
                }
                write(output, id, response, !ToolCatalog.isReadOnly(name));
            }
        } catch (IOException | RuntimeException ignored) {
            // The connection owns its requests and closes on malformed frames or lost clients.
        } finally {
            if (authenticated) clients.decrementAndGet();
            sockets.remove(socket);
        }
    }

    private static void awaitResponse(DataInputStream input, Request request) throws IOException {
        while (!request.result.isDone() && (request.deferred || System.nanoTime() < request.deadline)) {
            try {
                int next = input.read();
                throw new EOFException(next < 0 ? "Disconnected" : "Unexpected pipelined frame");
            } catch (SocketTimeoutException ignored) {
                // Check the deadline, result and peer at the next interval.
            }
        }
    }

    private boolean authorized(JsonElement args) {
        if (args == null || !args.isJsonObject()) return false;
        String candidate = string(args.getAsJsonObject().get("token"));
        if (candidate == null || candidate.length() != token.length * 2) return false;
        try {
            return MessageDigest.isEqual(token, HexFormat.of().parseHex(candidate));
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static String string(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : null;
    }

    private static boolean validId(JsonElement id) {
        return id != null && id.isJsonPrimitive()
                && (id.getAsJsonPrimitive().isNumber() || id.getAsJsonPrimitive().isString())
                && id.getAsString().length() <= 128;
    }

    private static JsonObject read(DataInputStream input) throws IOException {
        int length = input.readInt();
        if (length < 1 || length > MAX_FRAME) throw new IOException("Invalid frame length");
        byte[] frame = new byte[length];
        input.readFully(frame);
        return JsonParser.parseString(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(frame)).toString())
                .getAsJsonObject();
    }

    private static void write(DataOutputStream output, JsonElement id, JsonObject response) throws IOException {
        write(output, id, response, false);
    }

    private static void write(DataOutputStream output, JsonElement id, JsonObject response, boolean mutation)
            throws IOException {
        response.add("id", id);
        byte[] frame = response.toString().getBytes(StandardCharsets.UTF_8);
        if (frame.length > MAX_FRAME) {
            if (mutation && response.has("result")) {
                var completed = new JsonObject();
                completed.addProperty("status", "completed");
                completed.addProperty("result_omitted", true);
                completed.addProperty("reason", "Result exceeds the bridge frame limit");
                response = success(completed);
            } else {
                response = failure("response_too_large", "Response exceeds the bridge frame limit");
            }
            response.add("id", id);
            frame = response.toString().getBytes(StandardCharsets.UTF_8);
        }
        output.writeInt(frame.length);
        output.write(frame);
        output.flush();
    }

    private static JsonObject success(JsonObject result) {
        var response = new JsonObject();
        response.add("result", result);
        return response;
    }

    private static JsonObject failure(String code, String message) {
        var details = new JsonObject();
        details.addProperty("code", code);
        details.addProperty("message", message);
        var response = new JsonObject();
        response.add("error", details);
        return response;
    }

    public String state() {
        if (closed.get()) return "Off";
        return clients.get() > 0 ? "Up" : "Listen";
    }

    public int connectedClients() {
        return clients.get();
    }

    public int port() {
        return server.getLocalPort();
    }

    private JsonObject status(boolean detailed) {
        var status = new JsonObject();
        status.addProperty("protocol_version", 2);
        status.addProperty("project_path", project.toString());
        status.addProperty("generation", generation);
        status.addProperty("engine_version", Version.VERSION);
        status.addProperty("build_id", ToolCatalog.buildId());
        status.addProperty("stage_ready", !closed.get());
        status.addProperty("world_ready", worldReady && !closed.get());
        if (detailed) {
            status.addProperty("state", state());
            status.addProperty("port", port());
        }
        return status;
    }

    /** Dispatch queued operations before the application updates and draws. */
    public void beforeRender() {
        drain(beforeDraw);
    }

    /** Dispatch framebuffer reads after rendering and before swapping buffers. */
    public void afterRender() {
        drain(afterDraw);
    }

    private void drain(ArrayBlockingQueue<Request> queue) {
        checkRenderThread();
        for (int count = 0; count < MAX_JOBS_PER_FRAME; count++) {
            Request request = queue.poll();
            if (request == null) return;
            request.execute();
        }
    }

    private void checkRenderThread() {
        if (Thread.currentThread() != renderThread) {
            throw new IllegalStateException("This method belongs to the owning render thread");
        }
    }

    @Override
    public void close() {
        checkRenderThread();
        if (!closed.compareAndSet(false, true)) return;
        beforeDraw.forEach(Request::cancelBeforeStart);
        afterDraw.forEach(Request::cancelBeforeStart);
        beforeDraw.clear();
        afterDraw.clear();
        try {
            server.close();
        } catch (IOException error) {
            app.error("Biome", "Could not close the listener", error);
        }
        workers.shutdownNow();
        for (Socket socket : sockets) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Closing the server also prevents replacement connections.
            }
        }
        try {
            Files.deleteIfExists(discovery);
        } catch (IOException error) {
            app.error("Biome", "Could not remove discovery file", error);
        }
    }

    // A canceled queued request never starts. Once claimed by the renderer it runs once;
    // a disconnected client might not receive its outcome.
    private final class Request {
        private final String name;
        private final JsonObject args;
        private final Operation operation;
        private final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(REQUEST_TIMEOUT_MS);
        private final CompletableFuture<JsonObject> result = new CompletableFuture<>();
        private final AtomicBoolean claimed = new AtomicBoolean();
        private volatile boolean deferred;

        Request(String name, JsonObject args, Operation operation) {
            this.name = name;
            this.args = args;
            this.operation = operation;
        }

        void execute() {
            if (System.nanoTime() >= deadline || !claimed.compareAndSet(false, true)) return;
            try {
                JsonObject validated = catalog.validate(name, args);
                if (ToolCatalog.tagged(name, "async_wait")) {
                    CompletableFuture<JsonObject> completion = operation.start(validated);
                    deferred = true;
                    completion.whenComplete((value, error) -> {
                        if (error == null) result.complete(success(value)); else report(error);
                    });
                } else {
                    result.complete(success(operation.run(validated)));
                }
            } catch (Exception error) {
                report(error);
            }
        }

        private void report(Throwable error) {
            if (error instanceof CompletionException && error.getCause() != null) error = error.getCause();
            if (error instanceof ToolException expected) {
                result.complete(failure(expected.code(), expected.getMessage()));
            } else if (error instanceof IllegalArgumentException) {
                result.complete(failure("invalid_argument", error.getMessage()));
            } else {
                app.error("Biome", "Tool failed: " + name, error);
                result.complete(failure("operation_failed", "Operation failed: " + name));
            }
        }

        boolean cancelBeforeStart() {
            return claimed.compareAndSet(false, true);
        }
    }
}
