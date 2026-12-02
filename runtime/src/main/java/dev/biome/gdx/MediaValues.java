package dev.biome.gdx;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

final class MediaValues {
    private MediaValues() {}

    static JsonElement require(JsonObject args, String key) {
        JsonElement element = args.get(key);
        if (element == null || element.isJsonNull()) {
            throw new IllegalArgumentException("Missing argument " + key);
        }
        return element;
    }

    static JsonPrimitive primitive(JsonElement value, String type) {
        if (!value.isJsonPrimitive()) throw new IllegalArgumentException("Expected " + type);
        return value.getAsJsonPrimitive();
    }

    static String string(JsonElement value) {
        JsonPrimitive scalar = primitive(value, "string");
        if (!scalar.isString()) throw new IllegalArgumentException("Expected string");
        return scalar.getAsString();
    }

    static String string(JsonObject args, String key) {
        return string(require(args, key));
    }

    static String optionalString(JsonObject args, String key, String fallback) {
        return args.has(key) ? string(args, key) : fallback;
    }

    static float number(JsonElement value) {
        JsonPrimitive scalar = primitive(value, "finite number");
        if (!scalar.isNumber()) throw new IllegalArgumentException("Expected finite number");
        float number = scalar.getAsFloat();
        if (!Float.isFinite(number)) throw new IllegalArgumentException("Expected finite number");
        return number == 0 ? 0 : number;
    }

    static float number(JsonObject args, String key, float fallback) {
        return args.has(key) ? number(require(args, key)) : fallback;
    }

    static float nonnegative(float value, String label) {
        if (value < 0) throw new IllegalArgumentException(label + " must be nonnegative");
        return value;
    }

    static int integer(JsonElement value) {
        JsonPrimitive scalar = primitive(value, "integer");
        if (!scalar.isNumber()) throw new IllegalArgumentException("Expected integer");
        try {
            return scalar.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Expected 32-bit integer", exception);
        }
    }

    static int integer(JsonObject args, String key, int fallback) {
        return args.has(key) ? integer(require(args, key)) : fallback;
    }

    static boolean bool(JsonElement value) {
        JsonPrimitive scalar = primitive(value, "boolean");
        if (!scalar.isBoolean()) throw new IllegalArgumentException("Expected boolean");
        return scalar.getAsBoolean();
    }

    static float[] vector(JsonElement value, int size) {
        if (!value.isJsonArray() || value.getAsJsonArray().size() != size) {
            throw new IllegalArgumentException("Expected " + size + " numeric components");
        }
        float[] result = new float[size];
        for (int i = 0; i < size; i++) result[i] = number(value.getAsJsonArray().get(i));
        return result;
    }

    static JsonArray array(float... values) {
        JsonArray array = new JsonArray();
        for (float value : values) array.add(value);
        return array;
    }
}
