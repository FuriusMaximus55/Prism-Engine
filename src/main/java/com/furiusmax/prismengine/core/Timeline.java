package com.furiusmax.prismengine.core;

import com.google.gson.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Timeline operations on the JSON of a layer: clips, bursts and curve keys
 */
public final class Timeline {
    /** Simulation step, every time on the timeline snaps to it */
    public static final double TICK = 0.05;

    private Timeline() {}

    public static double snap(double seconds) {
        return Math.round(seconds / TICK) * TICK;
    }

    /**
     * @param duration length of the cycle, used by layers without an explicit window
     * @return the emission windows of the layer as {@code {start, stop}}
     */
    public static List<double[]> clips(JsonObject layer, double duration) {
        List<double[]> out = new ArrayList<>();
        if (layer.has("clips")) {
            for (JsonElement clip : layer.getAsJsonArray("clips")) {
                JsonArray pair = clip.getAsJsonArray();
                out.add(new double[] {pair.get(0).getAsDouble(), pair.get(1).getAsDouble()});
            }
        } else {
            double start = layer.has("start") ? layer.get("start").getAsDouble() : 0;
            double stop = layer.has("stop") ? layer.get("stop").getAsDouble() : duration;
            out.add(new double[] {start, Math.min(stop, duration)});
        }
        return out;
    }

    /** Writes the windows back, using the short {@code start/stop} form for a single one */
    public static void setClips(JsonObject layer, List<double[]> clips) {
        layer.remove("start");
        layer.remove("stop");
        layer.remove("clips");
        if (clips.size() == 1) {
            layer.add("start", EditorDocument.number(clips.get(0)[0]));
            layer.add("stop", EditorDocument.number(clips.get(0)[1]));
            return;
        }
        JsonArray array = new JsonArray();
        for (double[] clip : clips) array.add(pair(clip[0], clip[1]));
        layer.add("clips", array);
    }

    /** Cuts the clip under the given time in two, leaving a one tick gap */
    public static void split(JsonObject layer, double duration, double time) {
        List<double[]> clips = clips(layer, duration);
        for (int i = 0; i < clips.size(); i++) {
            double[] clip = clips.get(i);
            if (time > clip[0] + TICK / 2 && time < clip[1] - TICK * 1.5) {
                clips.add(i + 1, new double[] {snap(time) + TICK, clip[1]});
                clips.set(i, new double[] {clip[0], snap(time)});
                setClips(layer, clips);
                return;
            }
        }
    }

    public static void addBurst(JsonObject layer, double time, int count) {
        if (!layer.has("bursts")) layer.add("bursts", new JsonArray());
        layer.getAsJsonArray("bursts").add(pair(snap(time), count));
    }

    public static void setBurst(JsonObject layer, int index, double time, double count) {
        layer.getAsJsonArray("bursts").set(index, pair(snap(time), Math.max(1, Math.min(2000, Math.round(count)))));
    }

    public static void removeBurst(JsonObject layer, int index) {
        JsonArray bursts = layer.getAsJsonArray("bursts");
        bursts.remove(index);
        if (bursts.isEmpty()) layer.remove("bursts");
    }

    /** @return the keys of a curve, {@code null} if the layer does not animate that channel */
    public static JsonArray keys(JsonObject layer, String channel) {
        JsonObject curves = layer.getAsJsonObject("curves");
        return curves == null ? null : curves.getAsJsonArray(channel);
    }

    /** Inserts a key keeping the curve sorted, creating the curve if needed */
    public static void addKey(JsonObject layer, String channel, double time, double value) {
        if (!layer.has("curves")) layer.add("curves", new JsonObject());
        JsonObject curves = layer.getAsJsonObject("curves");
        JsonArray old = curves.has(channel) ? curves.getAsJsonArray(channel) : new JsonArray();
        JsonArray next = new JsonArray();
        boolean added = false;
        for (JsonElement key : old) {
            if (!added && key.getAsJsonArray().get(0).getAsDouble() > time) {
                next.add(pair(time, value));
                added = true;
            }
            next.add(key);
        }
        if (!added) next.add(pair(time, value));
        curves.add(channel, next);
    }

    /** Moves a key, which can never cross its neighbours */
    public static void setKey(JsonObject layer, String channel, int index, double time, double value) {
        JsonArray keys = keys(layer, channel);
        JsonArray key = keys.get(index).getAsJsonArray();
        double min = index == 0 ? 0 : keys.get(index - 1).getAsJsonArray().get(0).getAsDouble();
        double max = index == keys.size() - 1 ? 600 : keys.get(index + 1).getAsJsonArray().get(0).getAsDouble();
        key.set(0, EditorDocument.number(Math.max(min, Math.min(max, time))));
        key.set(1, EditorDocument.number(value));
    }

    public static void setEase(JsonObject layer, String channel, int index, String ease) {
        JsonArray key = keys(layer, channel).get(index).getAsJsonArray();
        while (key.size() > 2) key.remove(2);
        if (!ease.equals("linear")) key.add(ease);
    }

    public static void removeKey(JsonObject layer, String channel, int index) {
        keys(layer, channel).remove(index);
        if (keys(layer, channel).isEmpty()) removeCurve(layer, channel);
    }

    public static void removeCurve(JsonObject layer, String channel) {
        JsonObject curves = layer.getAsJsonObject("curves");
        curves.remove(channel);
        if (curves.size() == 0) layer.remove("curves");
    }

    private static JsonArray pair(double a, double b) {
        JsonArray array = new JsonArray();
        array.add(EditorDocument.number(a));
        array.add(EditorDocument.number(b));
        return array;
    }
}
