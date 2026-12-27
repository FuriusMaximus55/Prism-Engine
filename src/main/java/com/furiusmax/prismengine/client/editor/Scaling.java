package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.core.EditorDocument;
import com.google.gson.*;

/**
 * Uniform scaling of a whole layer, used when several are scaled together
 */
final class Scaling {
    private Scaling() {}

    /**
     * @param target layer to write into
     * @param original the layer before the drag started
     * @param factor multiplier of every distance and size
     */
    static void all(JsonObject target, JsonObject original, double factor) {
        String type = original.has("type") ? original.get("type").getAsString() : "sprites";
        array(target, original, "position", factor, 64);
        switch (type) {
            case "sprites" -> {
                array(target, original, "size", factor, 64, 0.2, 0);
                for (String key : new String[] {"velocity", "acceleration"}) array(target, original, key, factor, 64);
                for (String key : new String[] {"spread", "ring", "radial", "velocityRandom"}) single(target, original, key, factor);
            }
            case "trail" -> array(target, original, "width", factor, 64, 0.15, 0);
            case "beam" -> {
                array(target, original, "width", factor, 64, 0.15, 0);
                array(target, original, "to", factor, 64);
                for (String key : new String[] {"length", "jitter"}) single(target, original, key, factor);
            }
            case "sound", "shake", "flash", "blade", "ghost", "camera" -> {} // Nothing in them has a size
            case "force" -> {
                for (String key : new String[] {"range", "strength", "speed", "lift"}) single(target, original, key, factor);
            }
            case "light" -> array(target, original, "radius", factor, 64, 6, 6);
            case "mark" -> array(target, original, "radius", factor, 8, 1.5, 1.5);
            case "fog" -> {
                array(target, original, "radius", factor, 64, 3, 3);
                single(target, original, "height", factor);
                single(target, original, "noiseScale", factor);
            }
            case "distort" -> array(target, original, "radius", factor, 64, 0.5, 6);
            default -> {
                array(target, original, "width", factor, 64, 0.15, 0);
                array(target, original, "radius", factor, 64, 1, 1);
                single(target, original, "height", factor);
            }
        }
    }

    private static void single(JsonObject target, JsonObject original, String key, double factor) {
        if (!original.has(key)) return;
        target.add(key, EditorDocument.number(Math.max(-32, Math.min(32, original.get(key).getAsDouble() * factor))));
    }

    private static void array(JsonObject target, JsonObject original, String key, double factor, double limit,
                              double... fallback) {
        JsonArray from = original.getAsJsonArray(key);
        int size = from != null ? from.size() : fallback.length;
        if (size == 0) return;
        JsonArray next = new JsonArray();
        for (int i = 0; i < size; i++) {
            double value = (from != null ? from.get(i).getAsDouble() : fallback[i]) * factor;
            next.add(EditorDocument.number(Math.max(-limit, Math.min(limit, value))));
        }
        target.add(key, next);
    }
}
