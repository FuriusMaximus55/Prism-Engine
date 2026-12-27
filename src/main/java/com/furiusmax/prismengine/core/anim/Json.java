package com.furiusmax.prismengine.core.anim;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.util.Set;

/** Strict field access shared by the animation and ability readers, every error names the field */
final class Json {
    private Json() {}

    static JsonObject root(String text) {
        try {
            return object(JsonParser.parseString(text), "root");
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("Malformed JSON: " + e.getMessage());
        }
    }

    static JsonObject object(JsonElement element, String path) {
        if (element == null || !element.isJsonObject()) fail(path, "must be an object");
        return element.getAsJsonObject();
    }

    static void keys(JsonObject o, String path, String... allowed) {
        Set<String> names = Set.of(allowed);
        for (String key : o.keySet()) {
            if (!names.contains(key)) fail(path, "unknown field '" + key + "', expected one of " + String.join(", ", allowed));
        }
    }

    static float number(JsonObject o, String key, float fallback, float min, float max, String path) {
        if (!o.has(key)) return fallback;
        JsonElement e = o.get(key);
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) fail(path + key, "must be a number");
        float value = e.getAsFloat();
        if (!(value >= min && value <= max)) fail(path + key, "must be between " + min + " and " + max);
        return value;
    }

    static boolean flag(JsonObject o, String key, boolean fallback, String path) {
        if (!o.has(key)) return fallback;
        JsonElement e = o.get(key);
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) fail(path + key, "must be true or false");
        return e.getAsBoolean();
    }

    static String text(JsonObject o, String key, String fallback, String path) {
        if (!o.has(key)) return fallback;
        JsonElement e = o.get(key);
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) fail(path + key, "must be a text");
        return e.getAsString();
    }

    /** @return the three numbers of a field, {@code null} if it is absent */
    static float[] vector(JsonObject o, String key, String path) {
        if (!o.has(key)) return null;
        JsonElement e = o.get(key);
        if (!e.isJsonArray() || e.getAsJsonArray().size() != 3) fail(path + key, "must be a list of 3 numbers");
        float[] out = new float[3];
        for (int i = 0; i < 3; i++) {
            JsonElement n = e.getAsJsonArray().get(i);
            if (!n.isJsonPrimitive() || !n.getAsJsonPrimitive().isNumber()) fail(path + key, "must be a list of 3 numbers");
            out[i] = n.getAsFloat();
            if (!Float.isFinite(out[i])) fail(path + key, "must be finite");
        }
        return out;
    }

    static <E extends Enum<E>> E choice(JsonObject o, String key, E fallback, String path) {
        String name = text(o, key, null, path);
        if (name == null) return fallback;
        for (E value : fallback.getDeclaringClass().getEnumConstants()) {
            if (value.name().equalsIgnoreCase(name)) return value;
        }
        fail(path + key, "unknown value '" + name + "'");
        return fallback;
    }

    static void fail(String path, String message) {
        throw new IllegalArgumentException(path + ": " + message);
    }
}
