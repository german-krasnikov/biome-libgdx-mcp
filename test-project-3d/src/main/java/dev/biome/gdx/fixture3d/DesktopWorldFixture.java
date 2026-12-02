package dev.biome.gdx.fixture3d;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight;
import com.badlogic.gdx.graphics.g3d.environment.PointLight;
import com.badlogic.gdx.graphics.g3d.model.Animation;
import com.badlogic.gdx.graphics.g3d.model.NodeAnimation;
import com.badlogic.gdx.graphics.g3d.model.NodeKeyframe;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.g3d.utils.shapebuilders.BoxShapeBuilder;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.Array;
import dev.biome.gdx.BiomeRuntime;
import dev.biome.gdx.HostServices;
import dev.biome.gdx.MediaDomain;
import dev.biome.gdx.Operation;
import dev.biome.gdx.SceneDomain;
import dev.biome.gdx.ToolCatalog;
import dev.biome.gdx.WorldDomain;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public final class DesktopWorldFixture extends ApplicationAdapter {
    private static final long VERTICES = VertexAttributes.Usage.Position | VertexAttributes.Usage.Normal;
    private static final int WIDTH = 900;
    private static final int HEIGHT = 620;
    private final Path project = Path.of(System.getProperty("biome.project", ".")).toAbsolutePath().normalize();
    private final List<Model> models = new ArrayList<>();
    private PerspectiveCamera mainCamera;
    private PerspectiveCamera detailCamera;
    private ModelBatch batch;
    private Stage mediaStage;
    private HostServices host;
    private MediaDomain media;
    private WorldDomain world;
    private BiomeRuntime bridge;

    public static void main(String[] args) {
        var config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Biome | libGDX 3D World");
        config.setWindowedMode(WIDTH, HEIGHT);
        config.setBackBufferConfig(8, 8, 8, 8, 24, 0, 0);
        config.useVsync(true);
        config.disableAudio(true);
        new Lwjgl3Application(new DesktopWorldFixture(), config);
    }

    @Override public void create() {
        try {
            ModelInstance rotor = createWorld();
            var catalog = new ToolCatalog(project);
            var operations = new LinkedHashMap<String, Operation>();
            host = new HostServices(project);
            host.register(operations);

            // The media API addresses model bindings through Actors. The Stage is never drawn.
            mediaStage = new Stage();
            Actor rotorBinding = new Actor();
            rotorBinding.setName("rotor");
            mediaStage.addActor(rotorBinding);
            var scene = new SceneDomain(mediaStage, project, catalog);
            scene.register(operations);
            media = new MediaDomain(scene, project.resolve("assets"));
            media.register(operations);
            media.bindModel(rotorBinding, rotor);
            scene.setCompilationSupplier(host::compilationStatus);
            scene.setReferenceSupplier(media::assetReferences);

            bridge = BiomeRuntime.start(project, operations, catalog, world);
            Gdx.app.log("Biome 3D fixture", "Runtime ready on loopback port " + bridge.port());
        } catch (Exception error) {
            dispose();
            throw new IllegalStateException("Could not start the libGDX 3D fixture", error);
        }
    }

    private ModelInstance createWorld() throws IOException {
        batch = new ModelBatch();
        mainCamera = camera(50, new Vector3(8, 6, 12), new Vector3(0, 1, 0));
        detailCamera = camera(43, new Vector3(4, 3, 5), new Vector3(0, 2, 0));
        Environment lighting = new Environment();
        lighting.set(new ColorAttribute(ColorAttribute.AmbientLight, .38f, .43f, .51f, 1));
        DirectionalLight key = new DirectionalLight().set(.9f, .86f, .78f, -1, -1.5f, -.7f);
        PointLight fill = new PointLight().set(Color.SKY, new Vector3(2.5f, 3.5f, 2), 5f);
        world = new WorldDomain(project, mainCamera, lighting);
        world.registerCamera("detail-camera", detailCamera);
        world.registerLight("key-light", key);
        world.registerLight("fill-light", fill);

        var builder = new ModelBuilder();
        addModel("floor", "Floor", builder.createBox(15, .25f, 12, material("35465C"), VERTICES),
                new Vector3(0, -.125f, 0), null);
        addModel("tower", "Tower", builder.createCylinder(1.7f, 2.4f, 1.7f, 24, material("26A998"), VERTICES),
                new Vector3(0, 1.2f, 0), null);
        var rotor = addModel("rotor", "Rotor", rotorModel(builder), new Vector3(0, 1.76f, 0), "tower");
        addModel("beacon", "Beacon", builder.createSphere(.48f, .48f, .48f, 16, 12, material("FFC767"), VERTICES),
                new Vector3(0, 2.68f, 0), "tower");
        addModel("boulder", "Boulder", builder.createSphere(2, 1.55f, 1.7f, 18, 12, material("CF654A"), VERTICES),
                new Vector3(-3.1f, .775f, -.45f), null);
        addModel("pylon", "Pylon", builder.createCone(1.3f, 2.1f, 1.3f, 20, material("A58AD8"), VERTICES),
                new Vector3(3.15f, 1.05f, -.8f), null);
        addRotorAnimation(rotor);
        return rotor;
    }

    private static Model rotorModel(ModelBuilder builder) {
        builder.begin();
        builder.node().id = "crossbar";
        BoxShapeBuilder.build(builder.part("horizontal", GL20.GL_TRIANGLES, VERTICES, material("F5A545")),
                2.6f, .21f, .48f);
        BoxShapeBuilder.build(builder.part("perpendicular", GL20.GL_TRIANGLES, VERTICES, material("F5A545")),
                .48f, .21f, 2.6f);
        return builder.end();
    }

    private static void addRotorAnimation(ModelInstance rotor) {
        Animation clip = new Animation();
        clip.id = "spin";
        clip.duration = 2;
        NodeAnimation track = new NodeAnimation();
        track.node = rotor.getNode("crossbar");
        track.rotation = new Array<>();
        track.rotation.add(new NodeKeyframe<>(0, new Quaternion()));
        track.rotation.add(new NodeKeyframe<>(.5f, new Quaternion(Vector3.Y, 90)));
        track.rotation.add(new NodeKeyframe<>(1, new Quaternion(Vector3.Y, 180)));
        track.rotation.add(new NodeKeyframe<>(1.5f, new Quaternion(Vector3.Y, 270)));
        track.rotation.add(new NodeKeyframe<>(2, new Quaternion()));
        clip.nodeAnimations.add(track);
        rotor.animations.add(clip);
    }

    private static PerspectiveCamera camera(float fov, Vector3 position, Vector3 target) {
        var camera = new PerspectiveCamera(fov, WIDTH, HEIGHT);
        camera.position.set(position);
        camera.lookAt(target);
        camera.near = .1f;
        camera.far = 60;
        camera.update();
        return camera;
    }

    private static Material material(String rgb) {
        return new Material(ColorAttribute.createDiffuse(Color.valueOf(rgb)));
    }

    private ModelInstance addModel(String id, String name, Model model, Vector3 position, String parentId) {
        models.add(model);
        ModelInstance instance = new ModelInstance(model);
        instance.transform.setToTranslation(position);
        world.registerModel(id, name, instance, parentId);
        return instance;
    }

    @Override public void resize(int width, int height) {
        if (width <= 0 || height <= 0) return;
        for (PerspectiveCamera camera : List.of(mainCamera, detailCamera)) {
            camera.viewportWidth = width;
            camera.viewportHeight = height;
            camera.update();
        }
    }

    @Override public void render() {
        if (bridge != null) bridge.beforeRender();
        media.tick(Gdx.graphics.getDeltaTime());
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        Gdx.gl.glClearColor(.055f, .075f, .11f, 1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        world.render(batch);
        if (bridge != null) bridge.afterRender();
    }

    @Override public void dispose() {
        if (bridge != null) bridge.close();
        if (media != null) media.close();
        if (mediaStage != null) mediaStage.dispose();
        if (host != null) host.close();
        if (world != null) world.close();
        if (batch != null) batch.dispose();
        models.forEach(Model::dispose);
    }
}
