package dev.biome.gdx.fixture;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.ParticleEffect;
import com.badlogic.gdx.graphics.g2d.ParticleEmitter;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight;
import com.badlogic.gdx.graphics.g3d.model.Animation;
import com.badlogic.gdx.graphics.g3d.model.NodeAnimation;
import com.badlogic.gdx.graphics.g3d.model.NodeKeyframe;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.Array;
import dev.biome.gdx.MediaDomain;
import dev.biome.gdx.SceneDomain;

final class MediaFixture implements AutoCloseable {
    private final Actor marker;
    private final Model model;
    private final ModelInstance instance;
    private final ModelBatch modelBatch;
    private final PerspectiveCamera camera;
    private final Environment environment;
    private final ParticleEffect effect;
    private final Texture particleTexture;

    MediaFixture(MediaDomain media, SceneDomain scene) {
        marker = scene.actor("/world/marker");
        Actor title = scene.actor("/world/title");

        model = new ModelBuilder().createBox(1.05f, 1.05f, 1.05f,
                new Material(ColorAttribute.createDiffuse(Color.SKY)),
                VertexAttributes.Usage.Position | VertexAttributes.Usage.Normal | VertexAttributes.Usage.TextureCoordinates);
        instance = new ModelInstance(model);
        instance.transform.setToTranslation(1.9f, -0.5f, 0);
        addClip("turn", Vector3.Y, 110, 2);
        addClip("tilt", Vector3.Z, 70, 1.5f);
        modelBatch = new ModelBatch();
        camera = new PerspectiveCamera(55, 1, 1);
        camera.position.set(3.0f, 2.8f, 7.0f);
        camera.lookAt(0, 0, 0);
        camera.near = 0.1f;
        camera.far = 40f;
        environment = new Environment();
        environment.set(new ColorAttribute(ColorAttribute.AmbientLight, .66f, .66f, .66f, 1));
        environment.add(new DirectionalLight().set(.8f, .8f, .8f, -1, -.8f, -.3f));

        Pixmap pixmap = new Pixmap(16, 16, Pixmap.Format.RGBA8888);
        try {
            pixmap.setColor(1f, .68f, .22f, .35f);
            pixmap.fillCircle(8, 8, 7);
            pixmap.setColor(1f, .82f, .49f, .95f);
            pixmap.fillCircle(8, 8, 4);
            particleTexture = new Texture(pixmap);
        } finally {
            pixmap.dispose();
        }
        particleTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        effect = new ParticleEffect();
        effect.getEmitters().add(emitter("glow", 180, 34, 900, 12));
        effect.getEmitters().add(emitter("sparks", 120, 21, 550, 6));
        Vector2 position = marker.localToStageCoordinates(new Vector2(marker.getWidth() / 2, marker.getHeight() / 2));
        effect.setPosition(position.x, position.y);
        effect.reset(false, false);
        effect.allowCompletion();

        media.bindModel(marker, instance);
        media.bindParticles(marker, effect);
        media.declareSignal(marker, "pulse");
        media.bindSignalCallback(title, "rotate_title",
                (source, target, event) -> target.setRotation(target.getRotation() + 6));
        scene.setReferenceSupplier(media::assetReferences);
    }

    private ParticleEmitter emitter(String name, int maximum, float rate, float life, float size) {
        ParticleEmitter emitter = new ParticleEmitter();
        emitter.setName(name);
        emitter.setMaxParticleCount(maximum);
        emitter.setSprites(Array.with(new Sprite(particleTexture)));
        emitter.setContinuous(true);
        emitter.setAdditive(true);
        emitter.getDuration().setLow(2_000);
        emitter.getEmission().setHigh(rate);
        emitter.getLife().setHigh(life);
        emitter.getXScale().setHigh(size);
        emitter.getTransparency().setHigh(0.9f);
        emitter.getVelocity().setActive(true);
        emitter.getVelocity().setHigh(58, 105);
        emitter.getAngle().setActive(true);
        emitter.getAngle().setHigh(20, 160);
        emitter.getTint().setColors(new float[]{1, 0.83f, 0.44f});
        return emitter;
    }

    private void addClip(String name, Vector3 axis, float angle, float duration) {
        Animation clip = new Animation();
        clip.id = name;
        clip.duration = duration;
        NodeAnimation track = new NodeAnimation();
        track.node = instance.nodes.first();
        track.rotation = Array.with(new NodeKeyframe<>(0, new Quaternion()),
                new NodeKeyframe<>(duration * .5f, new Quaternion(axis, angle)),
                new NodeKeyframe<>(duration, new Quaternion()));
        clip.nodeAnimations.add(track);
        instance.animations.add(clip);
    }

    void draw(Stage stage) {
        if (marker.getStage() != stage) return;
        camera.viewportWidth = Gdx.graphics.getWidth();
        camera.viewportHeight = Gdx.graphics.getHeight();
        camera.update();
        modelBatch.begin(camera);
        modelBatch.render(instance, environment);
        modelBatch.end();
        Batch batch = stage.getBatch();
        stage.getCamera().update();
        batch.setProjectionMatrix(stage.getCamera().combined);
        batch.setColor(Color.WHITE);
        batch.begin();
        effect.draw(batch);
        batch.end();
    }

    @Override public void close() {
        effect.dispose();
        particleTexture.dispose();
        modelBatch.dispose();
        model.dispose();
    }
}
