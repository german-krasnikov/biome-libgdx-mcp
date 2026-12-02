package dev.biome.gdx.fixture;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.utils.viewport.FitViewport;
import dev.biome.gdx.BiomeRuntime;
import dev.biome.gdx.HostServices;
import dev.biome.gdx.MediaDomain;
import dev.biome.gdx.Operation;
import dev.biome.gdx.SceneDomain;
import dev.biome.gdx.ToolCatalog;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;

public final class DesktopFixture extends ApplicationAdapter {
    private static final float WIDTH = 800;
    private static final float HEIGHT = 460;
    private final Path project = Path.of(System.getProperty("biome.project", ".")).toAbsolutePath().normalize();
    private Stage stage;
    private ShapeRenderer shapes;
    private BitmapFont font;
    private Texture markerTexture;
    private Image marker;
    private Label status;
    private HostServices host;
    private MediaDomain media;
    private MediaFixture mediaFixture;
    private BiomeRuntime bridge;
    private float playSeconds;

    public static void main(String[] args) {
        var config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Biome | libGDX Runtime");
        config.setWindowedMode((int) WIDTH, (int) HEIGHT);
        config.setWindowSizeLimits(480, 276, -1, -1);
        config.useVsync(true);
        config.setForegroundFPS(60);
        config.disableAudio(true);
        new Lwjgl3Application(new DesktopFixture(), config);
    }

    @Override
    public void create() {
        Gdx.app.setLogLevel(Application.LOG_DEBUG);
        stage = new Stage(new FitViewport(WIDTH, HEIGHT));
        stage.getViewport().update(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), true);
        Gdx.input.setInputProcessor(stage);
        shapes = new ShapeRenderer();
        font = new BitmapFont();
        markerTexture = new Texture(Gdx.files.absolute(project.resolve("assets/marker.png").toString()));
        markerTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);

        Group world = new Group();
        world.setName("world");
        world.setSize(WIDTH, HEIGHT);
        stage.addActor(world);
        Label title = new Label("Biome / libGDX live preview", labelStyle(Color.WHITE));
        title.setName("title");
        title.setFontScale(1.7f);
        title.setPosition(32, 404);
        world.addActor(title);
        Label instructions = new Label("F8  Toggle bridge status   •   F9  Restart bridge", labelStyle(Color.valueOf("8CA7B5")));
        instructions.setName("instructions");
        instructions.setPosition(32, 372);
        world.addActor(instructions);
        marker = new Image(markerTexture);
        marker.setName("marker");
        marker.setPosition(136, 132);
        marker.setSize(128, 128);
        marker.setOrigin(64, 64);
        world.addActor(marker);
        status = new Label("", labelStyle(Color.valueOf("7AF5BD")));
        status.setName("status");
        status.setPosition(32, 36);
        stage.addActor(status);

        try {
            var catalog = new ToolCatalog(project);
            var operations = new LinkedHashMap<String, Operation>();
            host = new HostServices(project);
            host.register(operations);
            var scene = new SceneDomain(stage, project, catalog);
            scene.register(operations);
            media = new MediaDomain(scene, project.resolve("assets"));
            media.register(operations);
            scene.setCompilationSupplier(host::compilationStatus);
            scene.setReferenceSupplier(media::assetReferences);
            media.bindAssetReferences(marker, List.of("assets/marker.png"));
            mediaFixture = new MediaFixture(media, scene);
            bridge = BiomeRuntime.start(project, operations, catalog);
            this.catalog = catalog;
            this.operations = operations;
            Gdx.app.log("Biome fixture", "Runtime ready on loopback port " + bridge.port());
        } catch (Exception error) {
            dispose();
            throw new IllegalStateException("Could not start the libGDX fixture", error);
        }
    }

    private ToolCatalog catalog;
    private LinkedHashMap<String, Operation> operations;

    private Label.LabelStyle labelStyle(Color color) {
        return new Label.LabelStyle(font, color);
    }

    @Override
    public void render() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.F8)) status.setVisible(!status.isVisible());
        if (Gdx.input.isKeyJustPressed(Input.Keys.F9)) restartBridge();
        if (bridge != null) bridge.beforeRender();
        float delta = Gdx.graphics.getDeltaTime();
        if (host.isPlaying()) {
            playSeconds += delta;
            marker.setColor(1f, 0.9f + 0.1f * (float) Math.sin(playSeconds * 3f), 1f, 1f);
            stage.act(delta);
        }
        media.tick(delta);
        var viewport = stage.getViewport();
        viewport.apply();
        Gdx.gl.glClearColor(0.06f, 0.09f, 0.12f, 1);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);
        shapes.setProjectionMatrix(stage.getCamera().combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(Color.valueOf("132737"));
        shapes.rect(24, 80, 752, 272);
        shapes.setColor(Color.valueOf("10202C"));
        for (int x = 32; x < 776; x += 24) shapes.rect(x, 80, 1, 272);
        for (int y = 88; y < 352; y += 24) shapes.rect(24, y, 752, 1);
        shapes.end();
        mediaFixture.draw(stage);
        viewport.apply();
        status.setText(bridge == null ? "BRIDGE  OFF" : "BRIDGE  " + bridge.state().toUpperCase(java.util.Locale.ROOT)
                + "     PORT  " + bridge.port() + "     CLIENTS  " + bridge.connectedClients());
        stage.draw();
        if (bridge != null) bridge.afterRender();
    }

    private void restartBridge() {
        if (bridge != null) bridge.close();
        bridge = null;
        try {
            bridge = BiomeRuntime.start(project, operations, catalog);
            Gdx.app.log("Biome fixture", "Runtime restarted on loopback port " + bridge.port());
        } catch (IOException error) {
            Gdx.app.error("Biome fixture", "Could not restart runtime", error);
        }
    }

    @Override
    public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
    }

    @Override
    public void dispose() {
        if (bridge != null) {
            bridge.close();
            bridge = null;
        }
        if (media != null) media.close();
        if (mediaFixture != null) mediaFixture.close();
        if (host != null) host.close();
        if (stage != null) stage.dispose();
        if (font != null) font.dispose();
        if (markerTexture != null) markerTexture.dispose();
        if (shapes != null) shapes.dispose();
    }
}
