package dev.biome.gdx;

import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.environment.PointLight;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

final class WorldRuntimeTest {
    @TempDir Path project;

    @Test void worldEditsUseInverseParentAndPreserveAffinePose() throws Exception {
        try (var world = new WorldDomain(project, new PerspectiveCamera(), new Environment())) {
            String parent = group(world, "Parent", "");
            String child = group(world, "Child", parent);
            transform(world, parent, "local", "[4,5,6]", "[23,-13,51]", "[2,3,4]");
            JsonObject result = transform(world, child, "world", "[9,-8,7]", "[-35,16,5]", "[1,2,3]");
            assertCoordinates(result.getAsJsonArray("position"), 9, -8, 7);
            assertCoordinates(result.getAsJsonArray("rotation"), -35, 16, 5);
            assertCoordinates(result.getAsJsonArray("scale"), 1, 2, 3);

            JsonArray before = result.getAsJsonArray("matrix");
            JsonObject local = run(world, "get_world_transform", "{\"id\":\"" + child + "\"}");
            assertTrue(local.get("sheared").getAsBoolean());
            assertThrows(IllegalArgumentException.class, () -> run(world, "reparent_world_object",
                    "{\"id\":\"" + parent + "\",\"parent_id\":\"" + child + "\"}"));
            JsonObject detached = run(world, "reparent_world_object", "{\"id\":\"" + child + "\"}");
            assertMatrix(before, detached.getAsJsonObject("world_transform").getAsJsonArray("matrix"));

            JsonObject transform = transform(world, child, "local", "[1,2,3]", "[25,-90,40]", "[3,2,1]");
            JsonArray rotation = transform.getAsJsonArray("rotation");
            Matrix4 reconstructed = WorldTransforms.trs(new Vector3(1, 2, 3),
                    new Vector3(rotation.get(0).getAsFloat(), rotation.get(1).getAsFloat(), rotation.get(2).getAsFloat()),
                    new Vector3(3, 2, 1));
            assertMatrix(transform.getAsJsonArray("matrix"), MediaValues.array(reconstructed.val));
        }
    }

    @Test void rejectsUnsafeLocalAndCompositeTransformsBeforeMutation() throws Exception {
        try (var world = new WorldDomain(project, new PerspectiveCamera(), new Environment())) {
            String parent = group(world, "Parent", "");
            String child = group(world, "Child", parent);
            transform(world, child, "local", "[1,2,3]", "[0,0,0]", "[1000000,1,1]");
            assertThrows(IllegalArgumentException.class, () ->
                    transform(world, child, "local", "[1,2,3]", "[0,0,0]", "[1e30,1e-10,1e-10]"));
            assertThrows(IllegalArgumentException.class, () ->
                    transform(world, parent, "local", "[0,0,0]", "[0,0,0]", "[10000000,1,1]"));
            JsonObject pose = run(world, "get_world_transform",
                    "{\"id\":\"" + child + "\",\"space\":\"world\"}");
            assertCoordinates(pose.getAsJsonArray("position"), 1, 2, 3);
            assertCoordinates(pose.getAsJsonArray("scale"), 1000000, 1, 1);
        }
    }

    @Test void scenePersistsStableIdsAndValidatesBeforeOpening() throws Exception {
        String childId;
        try (var world = new WorldDomain(project, new PerspectiveCamera(), new Environment())) {
            String parent = group(world, "Parent", "");
            childId = group(world, "Child", parent);
            transform(world, childId, "local", "[1,2,3]", "[4,5,6]", "[7,8,9]");
            JsonObject tree = run(world, "get_world_tree", "{\"format\":\"text\",\"max_nodes\":1,\"include_ids\":true}");
            String text = tree.get("text").getAsString();
            assertTrue(text.contains(parent));
            assertFalse(text.contains(childId));
            assertTrue(text.contains("1 objects omitted"));
            JsonObject saved = run(world, "save_world_scene", "{\"path\":\"demo.scene3d.json\"}");
            assertFalse(saved.get("dirty").getAsBoolean());
        }
        try (var world = new WorldDomain(project, new PerspectiveCamera(), new Environment())) {
            assertEquals(2, run(world, "validate_world_scene", "{\"path\":\"demo.scene3d.json\"}").get("count").getAsInt());
            run(world, "open_world_scene", "{\"path\":\"demo.scene3d.json\"}");
            JsonObject child = run(world, "inspect_world_object", "{\"id\":\"" + childId + "\"}");
            assertEquals("Child", child.get("name").getAsString());
            assertCoordinates(child.getAsJsonObject("local_transform").getAsJsonArray("position"), 1, 2, 3);
            Files.writeString(project.resolve("bad.scene3d.json"), "{\"format\":\"biome.scene3d\",\"version\":1,\"objects\":[{}]}");
            assertThrows(IllegalArgumentException.class, () -> run(world, "open_world_scene", "{\"path\":\"bad.scene3d.json\"}"));
            assertEquals(2, run(world, "get_world_tree", "{}").get("count").getAsInt());
        }
    }

    @Test void sceneBudgetAccommodatesEscapedObjectNames() throws Exception {
        try (var world = new WorldDomain(project, new PerspectiveCamera(), new Environment())) {
            for (int i = 0; i < 900; i++) group(world, "<".repeat(200), "");
            run(world, "save_world_scene", "{\"path\":\"large.scene3d.json\"}");
            assertTrue(Files.size(project.resolve("large.scene3d.json")) > 1_048_576);
            assertEquals(900, run(world, "validate_world_scene", "{\"path\":\"large.scene3d.json\"}")
                    .get("count").getAsInt());
        }
    }

    @Test void updatesNativeLightsAtomicallyAndReportsUnboundWorlds() throws Exception {
        var light = new PointLight().set(1, 1, 1, 0, 0, 0, 4);
        var environment = new Environment();
        try (var world = new WorldDomain(project, new PerspectiveCamera(), environment)) {
            world.registerLight("lamp", light);
            run(world, "set_world_light", "{\"id\":\"lamp\",\"position\":[1,2,3],\"intensity\":10}");
            assertEquals(new Vector3(1, 2, 3), light.position);
            assertEquals(10, light.intensity);
            assertThrows(IllegalArgumentException.class, () -> run(world, "set_world_light",
                    "{\"id\":\"lamp\",\"position\":[4,5,6],\"direction\":[1,0,0]}"));
            assertEquals(new Vector3(1, 2, 3), light.position);
        }
        var absent = WorldDomain.operations(null);
        assertEquals("world_unavailable", assertThrows(ToolException.class,
                () -> absent.get("get_world_tree").run(new JsonObject())).code());
    }

    @Test void cameraClipOrFovEditsPreserveHostOrientation() throws Exception {
        var camera = new PerspectiveCamera() {
            @Override
            public void update() {
                // Matrix updates run in the desktop fixture with the libGDX natives loaded.
            }
        };
        camera.viewportWidth = 640;
        camera.viewportHeight = 480;
        camera.fieldOfView = 45;
        camera.direction.set(0, -0.5f, -1);
        var originalDirection = camera.direction.cpy();
        var originalUp = camera.up.cpy();
        try (var world = new WorldDomain(project, camera, new Environment())) {
            run(world, "set_world_camera", "{\"id\":\"main\",\"fov\":60}");
            assertEquals(60, camera.fieldOfView);
            assertEquals(originalDirection, camera.direction);
            assertEquals(originalUp, camera.up);
            JsonObject before = run(world, "list_world_cameras", "{}");
            assertThrows(IllegalArgumentException.class, () -> run(world, "set_world_camera",
                    "{\"id\":\"main\",\"position\":[1e30,1e30,1e30],\"direction\":[0,-1,-1],\"fov\":70}"));
            assertThrows(IllegalArgumentException.class, () -> run(world, "set_world_camera",
                    "{\"id\":\"main\",\"position\":[1,2,3],\"fov\":1e-43}"));
            assertThrows(IllegalArgumentException.class, () -> run(world, "set_world_camera",
                    "{\"id\":\"main\",\"position\":[1,2,3],\"far\":1e30}"));
            assertEquals(before, run(world, "list_world_cameras", "{}"));
            run(world, "set_world_camera", "{\"id\":\"main\",\"direction\":[0,-1,-1]}");
            assertEquals(0, camera.direction.dot(camera.up), 0.00001f);
        }
    }

    private static String group(WorldDomain world, String name, String parent) throws Exception {
        return run(world, "create_world_primitive", "{\"primitive\":\"group\",\"name\":\"" + name
                + "\",\"parent_id\":\"" + parent + "\"}").get("id").getAsString();
    }

    private static JsonObject transform(WorldDomain world, String id, String space, String position,
                                        String rotation, String scale) throws Exception {
        return run(world, "set_world_transform", "{\"id\":\"" + id + "\",\"space\":\"" + space
                + "\",\"position\":" + position + ",\"rotation\":" + rotation + ",\"scale\":" + scale + "}");
    }

    private static JsonObject run(WorldDomain world, String operation, String arguments) throws Exception {
        return world.operations().get(operation).run(JsonParser.parseString(arguments).getAsJsonObject());
    }

    private static void assertMatrix(JsonArray expected, JsonArray actual) {
        for (int i = 0; i < 16; i++) {
            assertEquals(expected.get(i).getAsFloat(), actual.get(i).getAsFloat(), 0.001f, "matrix component " + i);
        }
    }

    private static void assertCoordinates(JsonArray actual, float x, float y, float z) {
        assertEquals(x, actual.get(0).getAsFloat(), 0.001f);
        assertEquals(y, actual.get(1).getAsFloat(), 0.001f);
        assertEquals(z, actual.get(2).getAsFloat(), 0.001f);
    }
}
