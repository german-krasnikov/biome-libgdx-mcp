package dev.biome.gdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.EventListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.HashMap;

import static org.junit.jupiter.api.Assertions.*;

final class SceneRuntimeTest {
    @TempDir Path project;

    @Test
    void structuralEditsRefuseNativeRemovalCallbacksBeforeChangingHierarchy() throws Exception {
        Graphics previous = Gdx.graphics;
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class}, (proxy, method, args) -> 100);
        Viewport viewport = new Viewport() {
            @Override public void update(int width, int height, boolean center) {
                setScreenBounds(0, 0, width, height);
            }
        };
        Batch batch = (Batch) Proxy.newProxyInstance(Batch.class.getClassLoader(),
                new Class<?>[]{Batch.class}, (proxy, method, args) -> null);
        Stage stage = new Stage(viewport, batch);
        try {
            var scene = new SceneDomain(stage, project, new ToolCatalog(project));
            var tools = new HashMap<String, Operation>();
            scene.register(tools);
            invoke(tools, "create_node", "{\"name\":\"parent\",\"node_type\":\"Group\"}");
            invoke(tools, "create_node", "{\"name\":\"managed\",\"node_type\":\"Actor\"}");
            invoke(tools, "save_scene", "{\"path\":\"test.scene2d.json\"}");
            Actor managed = scene.actor("/managed");
            Actor parent = scene.actor("/parent");
            EventListener listener = event -> { throw new IllegalStateException("Host callback"); };

            stage.getRoot().addCaptureListener(listener);
            blocked(() -> invoke(tools, "delete_node", "{\"path\":\"/managed\"}"));
            blocked(() -> invoke(tools, "reparent_node", "{\"path\":\"/managed\",\"new_parent\":\"/parent\"}"));
            blocked(() -> invoke(tools, "undo", "{}"));
            blocked(() -> invoke(tools, "open_scene", "{\"path\":\"test.scene2d.json\"}"));
            assertSame(managed, scene.actor("/managed"));
            assertSame(parent, scene.actor("/parent"));
            assertEquals(2, stage.getActors().size);

            stage.getRoot().removeCaptureListener(listener);
            invoke(tools, "reparent_node", "{\"path\":\"/managed\",\"new_parent\":\"/parent\"}");
            assertSame(managed, scene.actor("/parent/managed"));
        } finally {
            stage.dispose();
            Gdx.graphics = previous;
        }
    }

    private static JsonObject invoke(HashMap<String, Operation> tools, String tool, String json) throws Exception {
        return tools.get(tool).run(JsonParser.parseString(json).getAsJsonObject());
    }

    private static void blocked(org.junit.jupiter.api.function.Executable action) {
        assertEquals("scene_callback_conflict", assertThrows(ToolException.class, action).code());
    }
}
