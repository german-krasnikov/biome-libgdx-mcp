package dev.biome.gdx;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.google.gson.JsonObject;

import static dev.biome.gdx.MediaValues.array;

final class WorldTransforms {
    private static final float AXIS_EPSILON = 0.00001f;
    // Leave room for determinant products, mesh transforms, and squared ray distances.
    private static final float MAX_COMPONENT = 1.0e12f;

    private WorldTransforms() {}

    static Matrix4 compose(Matrix4 parent, Matrix4 local) {
        return parent == null ? new Matrix4(local) : new Matrix4(parent).mul(local);
    }

    static Matrix4 relative(Matrix4 parent, Matrix4 world) {
        if (parent == null) return new Matrix4(world);
        try {
            Matrix4 local = new Matrix4(parent).inv().mul(world);
            // The input matrices are affine. Reset the homogeneous row after floating-point inversion.
            local.val[Matrix4.M30] = 0;
            local.val[Matrix4.M31] = 0;
            local.val[Matrix4.M32] = 0;
            local.val[Matrix4.M33] = 1;
            return validate(local);
        } catch (com.badlogic.gdx.utils.GdxRuntimeException ex) {
            throw new IllegalArgumentException("The parent world matrix must be invertible", ex);
        }
    }

    static Matrix4 trs(Vector3 position, Vector3 rotation, Vector3 scale) {
        Quaternion quaternion = new Quaternion(Vector3.Z, rotation.z)
                .mul(new Quaternion(Vector3.Y, rotation.y))
                .mul(new Quaternion(Vector3.X, rotation.x));
        return validate(new Matrix4(position, quaternion, scale));
    }

    static Matrix4 validate(Matrix4 matrix) {
        for (float value : matrix.val) {
            if (!Float.isFinite(value) || Math.abs(value) > MAX_COMPONENT) {
                throw new IllegalArgumentException("Transform matrix components must be finite and within ±1e12");
            }
        }
        if (matrix.val[Matrix4.M30] != 0 || matrix.val[Matrix4.M31] != 0 || matrix.val[Matrix4.M32] != 0
                || matrix.val[Matrix4.M33] != 1) throw new IllegalArgumentException("Expected an affine transform matrix");
        validateLinear(matrix);
        return matrix;
    }

    private static void validateLinear(Matrix4 matrix) {
        float determinant = matrix.det3x3();
        if (!Float.isFinite(determinant) || determinant == 0) {
            throw new IllegalArgumentException("Expected an invertible linear transform");
        }
    }

    private static final class Basis {
        final Vector3 x;
        final Vector3 y;
        final Vector3 z;
        final Vector3 scale;
        final boolean shear;

        Basis(Matrix4 matrix) {
            float[] m = matrix.val;
            x = new Vector3(m[Matrix4.M00], m[Matrix4.M10], m[Matrix4.M20]);
            y = new Vector3(m[Matrix4.M01], m[Matrix4.M11], m[Matrix4.M21]);
            z = new Vector3(m[Matrix4.M02], m[Matrix4.M12], m[Matrix4.M22]);
            scale = new Vector3(length(x), length(y), length(z));
            if (matrix.det3x3() < 0) scale.x = -scale.x;
            x.set(x.x / scale.x, x.y / scale.x, x.z / scale.x);
            y.set(y.x / scale.y, y.y / scale.y, y.z / scale.y);
            z.set(z.x / scale.z, z.y / scale.z, z.z / scale.z);
            shear = Math.abs(x.dot(y)) > AXIS_EPSILON || Math.abs(x.dot(z)) > AXIS_EPSILON
                    || Math.abs(y.dot(z)) > AXIS_EPSILON;
        }

        private static float length(Vector3 v) {
            return (float) Math.hypot(Math.hypot(v.x, v.y), v.z);
        }

        Vector3 rotation() {
            if (shear) return null;
            // Extract extrinsic XYZ angles from Rz * Ry * Rx.
            double yRadians = Math.asin(Math.max(-1, Math.min(1, -x.z)));
            double xRadians = Math.abs(Math.cos(yRadians)) < AXIS_EPSILON ? 0 : Math.atan2(y.z, z.z);
            double zRadians = Math.abs(Math.cos(yRadians)) < AXIS_EPSILON
                    ? Math.atan2(-y.x, y.y) : Math.atan2(x.y, x.x);
            return new Vector3((float) Math.toDegrees(xRadians), (float) Math.toDegrees(yRadians),
                    (float) Math.toDegrees(zRadians));
        }
    }

    static Matrix4 edit(Matrix4 current, Vector3 position, Vector3 rotation, Vector3 scale) {
        if (rotation == null && scale == null) {
            Matrix4 translated = new Matrix4(current);
            if (position != null) translated.setTranslation(position);
            return validate(translated);
        }
        Basis basis = new Basis(current);
        if (basis.shear && (rotation == null || scale == null)) {
            throw new IllegalArgumentException("Specify both rotation and scale when replacing a sheared basis");
        }
        return trs(position == null ? current.getTranslation(new Vector3()) : position,
                rotation == null ? basis.rotation() : rotation, scale == null ? basis.scale : scale);
    }

    static JsonObject describe(Matrix4 matrix) {
        var result = new JsonObject();
        Basis basis = new Basis(matrix);
        result.add("position", coordinates(matrix.getTranslation(new Vector3())));
        Vector3 rotation = basis.rotation();
        result.add("rotation", rotation == null ? com.google.gson.JsonNull.INSTANCE : coordinates(rotation));
        result.add("scale", basis.shear ? com.google.gson.JsonNull.INSTANCE : coordinates(basis.scale));
        result.addProperty("sheared", basis.shear);
        result.add("matrix", array(matrix.val));
        return result;
    }

    static com.google.gson.JsonArray coordinates(Vector3 vector) {
        return array(vector.x, vector.y, vector.z);
    }
}
