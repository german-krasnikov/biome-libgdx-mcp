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
        Stage stage = makeStage();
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

    @Test
    void fullJsonKeepsDeepAndWideLegacyTreesWhilePlainTextHonorsItsBudget() throws Exception {
        Graphics previous = Gdx.graphics;
        Stage stage = makeStage();
        try {
            var tools = new HashMap<String, Operation>();
            new SceneDomain(stage, project, new ToolCatalog(project)).register(tools);
            var parent = stage.getRoot();
            for (int i = 0; i < 68; i++) {
                var nested = new com.badlogic.gdx.scenes.scene2d.Group();
                nested.setName("level" + i);
                parent.addActor(nested);
                parent = nested;
            }
            for (int i = 0; i < 1005; i++) {
                var actor = new Actor();
                actor.setName("row" + i);
                stage.addActor(actor);
            }
            var json = invoke(tools, "get_scene_tree", "{}");
            assertFalse(json.has("truncated"));
            var node = json.getAsJsonObject("root");
            assertEquals(1006, node.getAsJsonArray("children").size());
            for (int i = 0; i < 68; i++) node = node.getAsJsonArray("children").get(0).getAsJsonObject();
            assertEquals("level67", node.get("name").getAsString());
            var text = invoke(tools, "get_scene_tree", "{\"format\":\"text\",\"max_nodes\":10}");
            assertTrue(text.get("truncated").getAsBoolean());
            assertEquals(10, text.get("count").getAsInt());
            assertEquals("max_nodes", text.getAsJsonObject("tree_limits").getAsJsonArray("reasons").get(0).getAsString());
            var bounded = invoke(tools, "get_scene_tree", "{\"depth\":0}");
            var limits = bounded.getAsJsonObject("tree_limits");
            assertEquals("depth", limits.getAsJsonArray("reasons").get(0).getAsString());
            var rootId = bounded.getAsJsonObject("root").get("id").getAsString();
            assertEquals(rootId, limits.getAsJsonArray("resume_roots").get(0).getAsString());
            var children = invoke(tools, "get_node_children", "{\"path\":\"" + rootId + "\"}");
            assertEquals(1006, children.getAsJsonArray("nodes").size());
            String cursor = "";
            String firstCursor = null;
            int order = 0;
            do {
                var page = invoke(tools, "get_node_children", "{\"path\":\"" + rootId +
                        "\",\"page_size\":200,\"cursor\":\"" + cursor + "\"}");
                for (var child : page.getAsJsonArray("nodes")) {
                    assertEquals(children.getAsJsonArray("nodes").get(order++).getAsJsonObject().get("id"),
                            child.getAsJsonObject().get("id"));
                }
                cursor = page.has("next_cursor") ? page.get("next_cursor").getAsString() : "";
                if (firstCursor == null) firstCursor = cursor;
            } while (!cursor.isEmpty());
            assertEquals(1006, order);
            stage.getRoot().getChild(0).toFront();
            String oldCursor = firstCursor;
            assertEquals("stale_cursor", assertThrows(ToolException.class, () -> invoke(tools, "get_node_children",
                    "{\"path\":\"" + rootId + "\",\"page_size\":200,\"cursor\":\"" + oldCursor + "\"}")).code());
        } finally {
            stage.dispose();
            Gdx.graphics = previous;
        }
    }

    private static Stage makeStage() {
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class}, (proxy, method, args) -> 100);
        Viewport viewport = new Viewport() {
            @Override public void update(int width, int height, boolean center) {
                setScreenBounds(0, 0, width, height);
            }
        };
        Batch batch = (Batch) Proxy.newProxyInstance(Batch.class.getClassLoader(),
                new Class<?>[]{Batch.class}, (proxy, method, args) -> null);
        return new Stage(viewport, batch);
    }

    private static JsonObject invoke(HashMap<String, Operation> tools, String tool, String json) throws Exception {
        return tools.get(tool).run(JsonParser.parseString(json).getAsJsonObject());
    }

    private static void blocked(org.junit.jupiter.api.function.Executable action) {
        assertEquals("scene_callback_conflict", assertThrows(ToolException.class, action).code());
    }
}
