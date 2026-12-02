package dev.biome.gdx;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.g3d.environment.BaseLight;
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight;
import com.badlogic.gdx.graphics.g3d.environment.PointLight;
import com.badlogic.gdx.graphics.g3d.environment.SpotLight;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Plane;
import com.badlogic.gdx.math.Vector3;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import static dev.biome.gdx.MediaValues.*;
import static dev.biome.gdx.WorldTransforms.coordinates;

final class WorldOptics {
    // Match libGDX Frustum's near, far, left, right, top and bottom planes.
    private static final int[][] CLIP_FACES = {{1, 0, 2}, {4, 5, 7}, {0, 4, 3}, {5, 1, 6}, {2, 3, 6}, {4, 0, 1}};

    private WorldOptics() {}

    static JsonObject camera(String id, PerspectiveCamera camera, boolean active) {
        var result = new JsonObject();
        result.addProperty("id", id);
        result.add("position", coordinates(camera.position));
        result.add("direction", coordinates(camera.direction));
        result.add("up", coordinates(camera.up));
        result.addProperty("fov", camera.fieldOfView);
        result.addProperty("near", camera.near);
        result.addProperty("far", camera.far);
        result.add("viewport", array(camera.viewportWidth, camera.viewportHeight));
        result.addProperty("active", active);
        return result;
    }

    static void update(PerspectiveCamera camera, JsonObject args) {
        Vector3 position = optionalVector(args, "position");
        Vector3 direction = optionalVector(args, "direction");
        Vector3 up = optionalVector(args, "up");
        float fov = optionalNumber(args, "fov", camera.fieldOfView);
        float near = optionalNumber(args, "near", camera.near);
        float far = optionalNumber(args, "far", camera.far);
        if (!(fov > 0 && fov < 180 && near > 0 && far > near && Float.isFinite(far))) {
            throw new IllegalArgumentException("Expected 0 < fov < 180 and 0 < near < far");
        }
        if (direction != null || up != null) {
            direction = unit(direction == null ? camera.direction.cpy() : direction);
            up = unit(up == null ? camera.up.cpy() : up);
            up.sub(direction.cpy().scl(direction.dot(up)));
            if (up.len2() < 0.000001f) throw new IllegalArgumentException("Camera direction and up must span a plane");
            up.nor();
        }
        var candidate = new PerspectiveCamera();
        candidate.viewportWidth = camera.viewportWidth;
        candidate.viewportHeight = camera.viewportHeight;
        candidate.position.set(position == null ? camera.position : position);
        candidate.direction.set(direction == null ? camera.direction : direction);
        candidate.up.set(up == null ? camera.up : up);
        candidate.fieldOfView = fov;
        candidate.near = near;
        candidate.far = far;
        validateProjection(candidate);

        camera.position.set(candidate.position);
        camera.direction.set(candidate.direction);
        camera.up.set(candidate.up);
        camera.fieldOfView = fov;
        camera.near = near;
        camera.far = far;
        camera.update();
    }

    private static void validateProjection(PerspectiveCamera candidate) {
        if (!(candidate.viewportWidth > 0 && candidate.viewportHeight > 0
                && Float.isFinite(candidate.viewportWidth) && Float.isFinite(candidate.viewportHeight))) {
            throw new IllegalArgumentException("Camera must have a finite positive viewport");
        }
        // Use the native camera's float matrix calculations without updating its JNI-backed frustum.
        candidate.update(false);
        Matrix4 inverse = new Matrix4(candidate.combined);
        if (!finite(candidate.projection) || !finite(candidate.view) || !finite(candidate.combined)
                || !Matrix4.inv(inverse.val) || !finite(inverse)) {
            throw new IllegalArgumentException("Camera parameters produce non-finite or singular matrices");
        }
        // Validate the clip-space corners before the host camera builds its frustum from them.
        Vector3[] corners = {
            clipCorner(inverse, -1, -1, -1), clipCorner(inverse, 1, -1, -1),
            clipCorner(inverse, 1, 1, -1), clipCorner(inverse, -1, 1, -1),
            clipCorner(inverse, -1, -1, 1), clipCorner(inverse, 1, -1, 1),
            clipCorner(inverse, 1, 1, 1), clipCorner(inverse, -1, 1, 1),
        };
        var plane = new Plane(new Vector3(), 0);
        for (int[] face : CLIP_FACES) {
            plane.set(corners[face[0]], corners[face[1]], corners[face[2]]);
            float lengthSquared = plane.normal.len2();
            if (!(lengthSquared > 0 && Float.isFinite(lengthSquared) && Float.isFinite(plane.d))) {
                throw new IllegalArgumentException("Camera parameters produce a degenerate frustum");
            }
        }
    }

    private static boolean finite(Matrix4 matrix) {
        for (float value : matrix.val) {
            if (!Float.isFinite(value)) return false;
        }
        return true;
    }

    private static Vector3 clipCorner(Matrix4 inverse, int x, int y, int z) {
        Vector3 point = new Vector3(x, y, z).prj(inverse);
        if (!Float.isFinite(point.x) || !Float.isFinite(point.y) || !Float.isFinite(point.z)) {
            throw new IllegalArgumentException("Camera parameters produce a non-finite frustum");
        }
        return point;
    }

    static JsonObject light(String id, BaseLight<?> light) {
        var result = new JsonObject();
        result.addProperty("id", id);
        result.add("color", colorJson(light.color));
        if (light instanceof DirectionalLight directional) {
            result.addProperty("type", "directional");
            result.add("direction", coordinates(directional.direction));
        } else if (light instanceof PointLight point) {
            result.addProperty("type", "point");
            result.add("position", coordinates(point.position));
            result.addProperty("intensity", point.intensity);
        } else if (light instanceof SpotLight spot) {
            result.addProperty("type", "spot");
            result.add("position", coordinates(spot.position));
            result.add("direction", coordinates(spot.direction));
            result.addProperty("intensity", spot.intensity);
            result.addProperty("cutoff_angle", spot.cutoffAngle);
            result.addProperty("exponent", spot.exponent);
        }
        return result;
    }

    static void update(BaseLight<?> light, JsonObject args) {
        Vector3 position = optionalVector(args, "position");
        Vector3 direction = optionalVector(args, "direction");
        Color color = value(args, "color") == null ? null : color(value(args, "color"));
        Float intensity = value(args, "intensity") == null ? null
                : nonnegative(number(value(args, "intensity")), "Intensity");
        if (position != null && light instanceof DirectionalLight || intensity != null && light instanceof DirectionalLight
                || direction != null && light instanceof PointLight) {
            throw new IllegalArgumentException("This light type does not expose the requested property");
        }
        if (direction != null) unit(direction);
        if (color != null) light.color.set(color);
        if (light instanceof DirectionalLight directional && direction != null) directional.direction.set(direction);
        if (light instanceof PointLight point) {
            if (position != null) point.position.set(position);
            if (intensity != null) point.intensity = intensity;
        }
        if (light instanceof SpotLight spot) {
            if (position != null) spot.position.set(position);
            if (direction != null) spot.direction.set(direction);
            if (intensity != null) spot.intensity = intensity;
        }
    }

    static JsonElement value(JsonObject args, String key) {
        JsonElement element = args.get(key);
        return element == null || element.isJsonNull() ? null : element;
    }

    static Vector3 optionalVector(JsonObject args, String key) {
        JsonElement vector = value(args, key);
        return vector == null ? null : vector3(vector);
    }

    static float optionalNumber(JsonObject args, String key, float fallback) {
        JsonElement value = value(args, key);
        return value == null ? fallback : number(value);
    }

    static Vector3 vector3(JsonElement vector) {
        float[] components = vector(vector, 3);
        return new Vector3(components[0], components[1], components[2]);
    }

    static Vector3 positive(Vector3 vector, String role) {
        if (vector.x <= 0 || vector.y <= 0 || vector.z <= 0) {
            throw new IllegalArgumentException(role + " components must be positive");
        }
        return vector;
    }

    static Vector3 unit(Vector3 vector) {
        float max = Math.max(Math.abs(vector.x), Math.max(Math.abs(vector.y), Math.abs(vector.z)));
        if (max == 0) throw new IllegalArgumentException("Direction must be nonzero");
        vector.set(vector.x / max, vector.y / max, vector.z / max);
        return vector.nor();
    }

    static Color color(JsonElement value) {
        float[] components = vector(value, 4);
        for (float channel : components) {
            if (channel < 0 || channel > 1) throw new IllegalArgumentException("RGBA channels must be in [0, 1]");
        }
        return new Color(components[0], components[1], components[2], components[3]);
    }

    static JsonElement colorJson(Color color) {
        return array(color.r, color.g, color.b, color.a);
    }
}
