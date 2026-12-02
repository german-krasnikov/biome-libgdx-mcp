package dev.biome.gdx;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

final class ActorProperties {
    static final List<String> FIELDS = List.of("name", "position", "rotation", "scale", "origin",
            "size", "color", "visible", "touchable", "debug");
    static final List<String> TRANSFORM_FIELDS = List.of("position", "rotation", "scale", "origin");

    private ActorProperties() {}

    static Map<String, Object> readAll(Actor actor, List<String> fields) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (String field : fields) result.put(field, read(actor, field));
        return result;
    }

    static Object read(Actor actor, String key) {
        return switch (key) {
            case "name" -> actor.getName();
            case "text" -> {
                if (!(actor instanceof Label label)) throw new IllegalArgumentException("Text requires a Scene2D Label");
                yield label.getText().toString();
            }
            case "position" -> List.of(actor.getX(), actor.getY());
            case "rotation" -> actor.getRotation();
            case "scale" -> List.of(actor.getScaleX(), actor.getScaleY());
            case "origin" -> List.of(actor.getOriginX(), actor.getOriginY());
            case "size" -> List.of(actor.getWidth(), actor.getHeight());
            case "color" -> List.of(actor.getColor().r, actor.getColor().g, actor.getColor().b, actor.getColor().a);
            case "visible" -> actor.isVisible();
            case "touchable" -> actor.getTouchable().name();
            case "debug" -> actor.getDebug();
            case "group_transform" -> {
                if (!(actor instanceof Group group)) throw new IllegalArgumentException("Expected Group");
                yield group.isTransform();
            }
            default -> throw new IllegalArgumentException("Unknown Actor property " + key);
        };
    }

    static Runnable edit(Actor actor, String key, JsonElement value) {
        return switch (key) {
            case "name" -> {
                String name = value == null || value instanceof JsonNull ? null : name(string(value));
                yield () -> actor.setName(name);
            }
            case "text" -> {
                if (!(actor instanceof Label label)) throw new IllegalArgumentException("Text requires a Scene2D Label");
                String text = string(value);
                if (text.length() > 4096) throw new IllegalArgumentException("Label text supports up to 4096 characters");
                yield () -> label.setText(text);
            }
            case "position" -> vectorEdit(value, v -> actor.setPosition(v[0], v[1]));
            case "rotation" -> {
                float angle = number(value);
                yield () -> actor.setRotation(angle);
            }
            case "scale" -> vectorEdit(value, v -> actor.setScale(v[0], v[1]));
            case "origin" -> vectorEdit(value, v -> actor.setOrigin(v[0], v[1]));
            case "size" -> {
                float[] size = vector(value, 2);
                if (size[0] < 0 || size[1] < 0) throw new IllegalArgumentException("Size cannot be negative");
                yield () -> actor.setSize(size[0], size[1]);
            }
            case "color" -> {
                float[] rgba = vector(value, 4);
                for (float channel : rgba) {
                    if (channel < 0 || channel > 1) throw new IllegalArgumentException("Color channels must be in [0, 1]");
                }
                yield () -> actor.setColor(rgba[0], rgba[1], rgba[2], rgba[3]);
            }
            case "visible" -> {
                boolean flag = bool(value);
                yield () -> actor.setVisible(flag);
            }
            case "touchable" -> {
                Touchable mode = Touchable.valueOf(string(value));
                yield () -> actor.setTouchable(mode);
            }
            case "debug" -> {
                boolean flag = bool(value);
                yield () -> actor.setDebug(flag);
            }
            case "group_transform" -> {
                if (!(actor instanceof Group group)) throw new IllegalArgumentException("Expected Group");
                boolean flag = bool(value);
                yield () -> group.setTransform(flag);
            }
            default -> throw new IllegalArgumentException("Unknown Actor property " + key);
        };
    }

    static JsonObject object(JsonElement value) {
        if (value == null || !value.isJsonObject()) throw new IllegalArgumentException("Expected JSON object");
        return value.getAsJsonObject();
    }

    static String string(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
            throw new IllegalArgumentException("Expected string");
        return value.getAsString();
    }

    static String string(JsonObject args, String key, String fallback) {
        return args.has(key) ? string(args.get(key)) : fallback;
    }

    static String name(String value) {
        if (value.isBlank() || value.length() > 200 || value.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Actor name must be nonblank, at most 200 characters, and contain no control characters");
        return value;
    }

    static float number(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Expected number");
        float number = value.getAsFloat();
        if (!Float.isFinite(number)) throw new IllegalArgumentException("Expected finite number");
        return number;
    }

    static int integer(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Expected integer");
        try {
            return value.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException invalid) {
            throw new IllegalArgumentException("Expected 32-bit integer", invalid);
        }
    }

    static boolean bool(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean())
            throw new IllegalArgumentException("Expected boolean");
        return value.getAsBoolean();
    }

    static float[] vector(JsonElement value, int size) {
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().size() != size)
            throw new IllegalArgumentException("Expected " + size + " coordinates");
        float[] result = new float[size];
        for (int i = 0; i < size; i++) result[i] = number(value.getAsJsonArray().get(i));
        return result;
    }

    private static Runnable vectorEdit(JsonElement value, Consumer<float[]> setter) {
        float[] coordinates = vector(value, 2);
        return () -> setter.accept(coordinates);
    }
}
