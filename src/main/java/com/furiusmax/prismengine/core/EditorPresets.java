package com.furiusmax.prismengine.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.List;

/**
 * Ready made curves and gradients of the editor
 */
public final class EditorPresets {
    /**
     * @param points pairs of fraction of the cycle and value
     * @param ease how each key blends into the next
     */
    public record CurvePreset(String name, String ease, double... points) {}

    /** @param colors colors as written in a file, birth first */
    public record GradientPreset(String name, float[] stops, String... colors) {}

    /** For rate, speed, size and alpha, which multiply */
    public static final List<CurvePreset> MULTIPLIERS = List.of(
            new CurvePreset("Fade in", "smooth", 0, 0, 1, 1),
            new CurvePreset("Fade out", "smooth", 0, 1, 1, 0),
            new CurvePreset("In and out", "smooth", 0, 0, 0.2, 1, 0.75, 1, 1, 0),
            new CurvePreset("Pop", "smooth", 0, 0, 0.2, 1.5, 0.4, 1, 1, 1),
            new CurvePreset("Burst", "smooth", 0, 2.5, 0.25, 0.6, 1, 0),
            new CurvePreset("Build up", "smooth", 0, 0.2, 0.7, 1, 1, 2),
            new CurvePreset("Pulse", "smooth", 0, 0.4, 0.17, 1.4, 0.33, 0.4, 0.5, 1.4, 0.67, 0.4, 0.83, 1.4, 1, 0.4),
            new CurvePreset("Blink", "step", 0, 1, 0.2, 0, 0.4, 1, 0.6, 0, 0.8, 1, 1, 1));

    /** For x, y and z, which move */
    public static final List<CurvePreset> OFFSETS = List.of(
            new CurvePreset("Rise", "smooth", 0, 0, 1, 2),
            new CurvePreset("Sink", "smooth", 0, 0, 1, -2),
            new CurvePreset("Slam down", "smooth", 0, 3, 0.3, 0, 1, 0),
            new CurvePreset("Hop", "smooth", 0, 0, 0.5, 1, 1, 0),
            new CurvePreset("Sway", "smooth", 0, 0, 0.25, 1, 0.75, -1, 1, 0));

    public static final List<GradientPreset> GRADIENTS = List.of(
            gradient("Fire", "#FFF6C0", "#FFB02E", "#FF4A10", "#60100000"),
            gradient("Ice", "#FFFFFF", "#A8ECFF", "#3A8BFF", "#1030A000"),
            gradient("Arcane", "#FFFFFF", "#C79BFF", "#7040FF", "#30108000"),
            gradient("Poison", "#F4FFB0", "#8CE82A", "#2E8B20", "#10300000"),
            gradient("Electric", "#FFFFFF", "#BFE9FF", "#46C8FF", "#2040FF00"),
            gradient("Gold", "#FFFFF0", "#FFE070", "#D89018", "#60380000"),
            gradient("Blood", "#FF6050", "#C01010", "#500004", "#20000000"),
            new GradientPreset("Smoke", new float[] {0, 0.15f, 0.6f, 1},
                    "#80808000", "#707078C0", "#404048A0", "#20202400"),
            new GradientPreset("Ember", new float[] {0, 0.1f, 0.5f, 1},
                    "#FFFFFF", "#FFC040", "#E03808", "#20080000"),
            gradient("Fade", "#FFFFFF", "#FFFFFF00"));

    private EditorPresets() {}

    private static GradientPreset gradient(String name, String... colors) {
        return new GradientPreset(name, Gradient.even(colors.length), colors);
    }

    /** Writes a preset as the curve of a channel, replacing what it had */
    public static void apply(JsonObject layer, String channel, CurvePreset preset, double duration) {
        if (!layer.has("curves")) layer.add("curves", new JsonObject());
        JsonArray keys = new JsonArray();
        for (int i = 0; i < preset.points().length; i += 2) {
            JsonArray key = new JsonArray();
            key.add(EditorDocument.number(Timeline.snap(preset.points()[i] * duration)));
            key.add(EditorDocument.number(preset.points()[i + 1]));
            if (!preset.ease().equals("linear")) key.add(preset.ease());
            keys.add(key);
        }
        layer.getAsJsonObject("curves").add(channel, keys);
    }
}
