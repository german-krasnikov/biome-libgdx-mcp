package dev.biome.gdx;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener.ChangeEvent;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

final class MediaRuntimeTest {
    @TempDir Path project;

    @Test
    void rejectsAssetsSymlinkSwappedAfterStartupAndBoundsTraversal() throws Exception {
        Path assets = Files.createDirectory(project.resolve("assets"));
        Path outside = Files.createDirectory(project.resolve("outside"));
        Path previous = project.resolve("assets-original");
        try (var media = new MediaMaterials(assets, name -> null)) {
            media.call("create_material", json("{path:'fixture.material.json'}"));
            Files.move(assets, previous);
            link(assets, outside);
            assertThrows(IllegalArgumentException.class,
                    () -> media.call("create_material", json("{path:'escaped.material.json'}")));
            assertThrows(IllegalArgumentException.class,
                    () -> media.call("list_material_assets", new JsonObject()));
            assertFalse(Files.exists(outside.resolve("escaped.material.json")));

            Files.delete(assets);
            Files.move(previous, assets);
            link(assets.resolve("linked"), outside);
            assertThrows(IllegalArgumentException.class,
                    () -> media.call("create_material", json("{path:'linked/escaped.material.json'}")));
            for (int i = 0; i < 4_097; i++) Files.createFile(assets.resolve(".ignored-" + i));
            assertThrows(IllegalArgumentException.class,
                    () -> media.call("list_material_assets", new JsonObject()));
        }
    }

    @Test
    void rejectsOversizedMaterialRecipesAndImagesBeforeDecoding() throws Exception {
        Path assets = Files.createDirectory(project.resolve("assets"));
        Path recipe = assets.resolve("large.material.json");
        Files.writeString(recipe, " ".repeat(65_537));
        Path largeImage = assets.resolve("large.png");
        ImageIO.write(new BufferedImage(4_097, 1, BufferedImage.TYPE_INT_ARGB), "png", largeImage.toFile());
        Path largeFile = assets.resolve("large.jpg");
        try (var file = new RandomAccessFile(largeFile.toFile(), "rw")) {
            file.setLength(16 * 1024 * 1024 + 1);
        }

        try (var media = new MediaMaterials(assets, name -> null)) {
            var oversized = assertThrows(IllegalArgumentException.class,
                    () -> media.call("get_material", json("{path:'large.material.json'}")));
            assertTrue(oversized.getMessage().contains("64 KiB"));
            media.call("create_material", json("{path:'fixture.material.json'}"));
            var size = assertThrows(IllegalArgumentException.class,
                    () -> media.call("set_material_property",
                            json("{path:'fixture.material.json',prop:'diffuseTexture',value:'large.png'}")));
            assertTrue(size.getMessage().contains("dimension"));
            var bytes = assertThrows(IllegalArgumentException.class,
                    () -> media.call("set_material_property",
                            json("{path:'fixture.material.json',prop:'diffuseTexture',value:'large.jpg'}")));
            assertTrue(bytes.getMessage().contains("16 MiB"));
        }
    }

    @Test
    void foreignStageCannotBindOrReceiveUpdatesAndOriginalMaterialIsRestored() throws Exception {
        Path assets = Files.createDirectory(project.resolve("assets"));
        Graphics previous = Gdx.graphics;
        Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
                new Class<?>[]{Graphics.class}, (proxy, method, args) -> 64);
        try (var fixture = new Stages();
             var media = new MediaDomain(new SceneDomain(fixture.stage, project, new ToolCatalog(project)), assets)) {
            Actor source = named(fixture.stage, "source");
            Actor target = named(fixture.stage, "target");
            Actor foreign = named(fixture.foreign, "foreign");
            ModelInstance model = new ModelInstance(new Model());
            Material slot = new Material("original", ColorAttribute.createDiffuse(Color.GREEN));
            model.materials.add(slot);

            assertThrows(IllegalArgumentException.class, () -> media.bindModel(foreign, model));
            assertThrows(IllegalArgumentException.class, () -> media.declareSignal(foreign, "pulse"));
            media.bindModel(source, model);
            var events = new AtomicInteger();
            media.bindSignalCallback(target, "count", (from, to, event) -> events.incrementAndGet());
            var operations = new HashMap<String, Operation>();
            media.register(operations);

            operations.get("create_material").run(json("{path:'test.material.json'}"));
            operations.get("assign_material").run(json("{object_path:'/source',material_path:'test.material.json'}"));
            assertEquals(Color.WHITE, color(slot));
            operations.get("connect_signal").run(json("{source:'/source',signal:'change',target:'/target',method:'count'}"));
            source.fire(new ChangeEvent());
            assertEquals(1, events.get());

            var track = operations.get("add_track").run(json("{object_path:'/source',track_type:'real',target:'/target#x'}"));
            var frame = json("{object_path:'/source',time:0,value:80}");
            frame.add("track", track.get("id"));
            operations.get("set_keyframe").run(frame);
            fixture.foreign.addActor(target);
            source.fire(new ChangeEvent());
            assertEquals(1, events.get());
            operations.get("seek_timeline").run(json("{object_path:'/source',time:0}"));
            assertEquals(0f, target.getX());

            fixture.foreign.addActor(source);
            media.tick(0.1f);
            assertEquals(Color.GREEN, color(slot));
            assertTrue(media.assetReferences().isEmpty());

            fixture.stage.addActor(source);
            media.bindModel(source, model);
            operations.get("assign_material").run(json("{object_path:'/source',material_path:'test.material.json'}"));
            assertEquals(Color.WHITE, color(slot));
            media.close();
            assertEquals(Color.GREEN, color(slot));
        } finally {
            Gdx.graphics = previous;
        }
    }

    private static Color color(Material slot) {
        return slot.get(ColorAttribute.class, ColorAttribute.Diffuse).color;
    }

    private static Actor named(Stage stage, String name) {
        var actor = new Actor();
        actor.setName(name);
        stage.addActor(actor);
        return actor;
    }

    private static JsonObject json(String value) {
        return JsonParser.parseString(value).getAsJsonObject();
    }

    private static void link(Path link, Path target) {
        try {
            Files.createSymbolicLink(link, target);
        } catch (IOException | UnsupportedOperationException error) {
            assumeTrue(false, "Symbolic links unavailable: " + error.getClass().getSimpleName());
        }
    }

    private static final class Stages implements AutoCloseable {
        final Stage stage = stage();
        final Stage foreign = stage();

        private static Stage stage() {
            Viewport viewport = new Viewport() {
                @Override public void update(int width, int height, boolean center) {
                    setScreenBounds(0, 0, width, height);
                }
            };
            Batch batch = (Batch) Proxy.newProxyInstance(Batch.class.getClassLoader(), new Class<?>[]{Batch.class},
                    (proxy, method, arguments) -> null);
            return new Stage(viewport, batch);
        }

        @Override public void close() {
            foreign.dispose();
            stage.dispose();
        }
    }
}
