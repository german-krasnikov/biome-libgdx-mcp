package dev.biome.gdx;

import com.google.gson.JsonObject;

import java.util.concurrent.CompletableFuture;

/** An operation bound to a specific game, executed by the bridge on its render thread. */
@FunctionalInterface
public interface Operation {
    JsonObject run(JsonObject arguments) throws Exception;

    /** An async_wait operation can return before its result is ready. This method starts on the render thread. */
    default CompletableFuture<JsonObject> start(JsonObject arguments) throws Exception {
        return CompletableFuture.completedFuture(run(arguments));
    }
}
