package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.core.Curve;
import com.furiusmax.prismengine.core.EditorPresets;
import com.furiusmax.prismengine.core.Timeline;
import com.google.gson.*;
import java.util.*;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Large graph of the curves of a layer: drag the points, double click to add one, or start from a preset
 */
final class CurveWindow extends FloatingWindow {
    private static final int WIDTH = 440, HEIGHT = 246, TABS = 62, GRAPH_W = 340, GRAPH_H = 150;
    private static final String[] CHANNELS = {"rate", "speed", "size", "alpha", "x", "y", "z"};
    private static final String[] MEANING = {"Times the particles per second", "Times the launch speed",
            "Times the size or width", "Times the opacity, or the strength", "Blocks moved sideways",
            "Blocks moved up", "Blocks moved forward"};
    private static final int[] COLORS = {0xFFF4A259, 0xFFFF6B9A, 0xFFB48CFF, 0xFFE6E6EE, 0xFFFF5C5C, 0xFF6BDB6B, 0xFF5C9DFF};

    private String channel = "alpha";
    private int selected = -1, layer = -1;
    /** Range of the graph, held still while a point is dragged */
    private double high = 2, low;

    CurveWindow(PrismEditorScreen editor, EditorUi ui) {
        super(editor, ui, WIDTH, HEIGHT);
    }

    void show(String channel) {
        if (channel != null) this.channel = channel;
        selected = -1;
        show();
    }

    @Override
    String title() {
        int index = editor.selected();
        if (index < 0 || !editor.group().isEmpty()) return null;
        if (index != layer) {
            layer = index;
            selected = -1;
        }
        return "Curves of layer " + (index + 1) + " (" + editor.layerType(index) + ") over the effect";
    }

    private boolean offset() {
        return channel.equals("x") || channel.equals("y") || channel.equals("z");
    }

    private double duration() {
        return editor.cycleTicks() / 20.0;
    }

    private JsonObject json() {
        return editor.document().layers().get(layer).getAsJsonObject();
    }

    private static Curve curve(JsonArray keys) {
        float[] times = new float[keys.size()], values = new float[keys.size()];
        Curve.Ease[] eases = new Curve.Ease[keys.size()];
        for (int i = 0; i < keys.size(); i++) {
            JsonArray key = keys.get(i).getAsJsonArray();
            times[i] = key.get(0).getAsFloat();
            values[i] = key.get(1).getAsFloat();
            eases[i] = key.size() > 2 ? Curve.Ease.valueOf(key.get(2).getAsString().toUpperCase(Locale.ROOT)) : Curve.Ease.LINEAR;
        }
        return new Curve(times, values, eases);
    }

    private double limit(double value) {
        double rounded = Math.round(value * 20) / 20.0;
        return Math.max(offset() ? -64 : 0, Math.min(offset() ? 64 : 10, rounded));
    }

    @Override
    void content(int x, int y) {
        boolean sprites = editor.layerType(layer).equals("sprites");
        if (!sprites && (channel.equals("rate") || channel.equals("speed"))) channel = "alpha";
        int current = Arrays.asList(CHANNELS).indexOf(channel);
        int tab = y;
        for (int c = sprites ? 0 : 2; c < CHANNELS.length; c++) {
            String name = CHANNELS[c];
            ui.button(x, tab, TABS, name, name.equals(channel), () -> {
                channel = name;
                selected = -1;
            });
            if (Timeline.keys(json(), name) != null) ui.g.fill(x + 3, tab + 5, x + 7, tab + 9, COLORS[c]);
            if (ui.hover(x, tab, TABS, ROW - 2)) ui.tooltip = MEANING[c];
            tab += ROW;
        }
        graph(x + TABS + 26, y, current);
        below(x + TABS + 26, y + GRAPH_H + 16, current);
    }

    private void graph(int left, int top, int current) {
        JsonArray keys = Timeline.keys(json(), channel);
        if (keys == null) selected = -1;
        else if (selected >= keys.size()) selected = keys.size() - 1;
        if (!editor.dragging()) {
            double peak = 2;
            if (keys != null) {
                for (JsonElement key : keys) peak = Math.max(peak, Math.ceil(Math.abs(key.getAsJsonArray().get(1).getAsDouble())));
            }
            high = peak;
            low = offset() ? -peak : 0;
        }
        double duration = duration();

        ui.g.fill(left, top, left + GRAPH_W, top + GRAPH_H, BACK);
        for (int i = 0; i <= 4; i++) {
            int gy = top + i * (GRAPH_H - 1) / 4;
            ui.g.fill(left, gy, left + GRAPH_W, gy + 1, LINE);
            String label = EditorUi.format(Math.round((high - (high - low) * i / 4) * 100) / 100.0);
            ui.text(label, left - 4 - ui.font.width(label), Math.max(top, gy - 4), DIM);
            int gx = left + i * (GRAPH_W - 1) / 4;
            ui.g.fill(gx, top, gx + 1, top + GRAPH_H, LINE);
            String time = EditorUi.format(Math.round(duration * i / 4 * 100) / 100.0) + "s";
            ui.text(time, Math.min(gx - 4, left + GRAPH_W - ui.font.width(time)), top + GRAPH_H + 3, DIM);
        }
        // What a channel does without a curve
        int neutral = yOf(top, offset() ? 0 : 1);
        for (int i = 0; i < GRAPH_W; i += 8) ui.g.fill(left + i, neutral, left + i + 4, neutral + 1, DIM);

        // The other curves of the same kind, faint
        for (int c = 0; c < CHANNELS.length; c++) {
            JsonArray other = Timeline.keys(json(), CHANNELS[c]);
            if (other != null && c != current && (c >= 4) == offset()) plot(curve(other), left, top, COLORS[c] & 0x50FFFFFF, 1);
        }

        Runnable add = () -> {
            double time = Timeline.snap(Math.max(0, Math.min(duration, (editor.mouseX() - left) / GRAPH_W * duration)));
            double value = limit(high - (editor.mouseY() - top) / GRAPH_H * (high - low));
            editor.editLayer(layer, null, json -> Timeline.addKey(json, channel, time, value));
            JsonArray now = Timeline.keys(json(), channel);
            for (int i = 0; now != null && i < now.size(); i++) {
                if (Math.abs(now.get(i).getAsJsonArray().get(0).getAsDouble() - time) < 0.001) selected = i;
            }
        };
        ui.zone(left, top, GRAPH_W, GRAPH_H, () -> selected = -1, null, add, add);

        int head = left + (int) Math.round(editor.time() / duration * GRAPH_W);
        ui.g.fill(head, top, head + 1, top + GRAPH_H, ERROR);

        if (keys == null) {
            String hint = "Double click to add points, or pick a preset";
            ui.text(hint, left + (GRAPH_W - ui.font.width(hint)) / 2, top + 6, DIM);
            return;
        }
        plot(curve(keys), left, top, COLORS[current], 2);
        for (int k = 0; k < keys.size(); k++) {
            int key = k;
            JsonArray values = keys.get(k).getAsJsonArray();
            double time = values.get(0).getAsDouble(), value = values.get(1).getAsDouble();
            int px = left + (int) Math.round(time / duration * GRAPH_W), py = yOf(top, value);
            boolean hover = ui.hover(px - 5, py - 5, 10, 10);
            ui.g.fill(px - 4, py - 4, px + 4, py + 4, k == selected ? ACCENT : BACK);
            ui.g.fill(px - 2, py - 2, px + 2, py + 2, TEXT);
            if (hover) ui.tooltip = EditorUi.format(value) + " at " + EditorUi.format(time) + "s";
            ui.zone(px - 5, py - 5, 10, 10, () -> selected = key, (dx, dy) -> {
                selected = key;
                double to = Timeline.snap(Math.max(0, Math.min(duration, (editor.mouseX() - left) / GRAPH_W * duration)));
                double next = limit(high - (editor.mouseY() - top) / GRAPH_H * (high - low));
                editor.editLayer(layer, "curve" + channel + key, json -> Timeline.setKey(json, channel, key, to, next));
            }, () -> {
                selected = key;
                ui.popup(List.of("linear", "smooth", "step", "delete point"), pick -> {
                    if (pick.startsWith("delete")) delete();
                    else editor.editLayer(layer, null, json -> Timeline.setEase(json, channel, key, pick));
                });
            }, null);
        }
    }

    private int yOf(int top, double value) {
        double y = top + (high - value) / (high - low) * (GRAPH_H - 1);
        return (int) Math.round(Math.max(top, Math.min(top + GRAPH_H - 1, y)));
    }

    private void plot(Curve curve, int left, int top, int color, int thickness) {
        float lastY = yOf(top, curve.sample(0));
        for (int i = 2; i <= GRAPH_W; i += 2) {
            float y = yOf(top, curve.sample((float) (i * duration() / GRAPH_W)));
            ui.line(left + i - 2, lastY, left + i, y, thickness, color);
            lastY = y;
        }
    }

    /** The selected point, presets and removal */
    private void below(int left, int y, int current) {
        JsonArray keys = Timeline.keys(json(), channel);
        if (keys != null && selected >= 0 && selected < keys.size()) {
            int key = selected;
            JsonArray values = keys.get(key).getAsJsonArray();
            double time = values.get(0).getAsDouble(), value = values.get(1).getAsDouble();
            String ease = values.size() > 2 ? values.get(2).getAsString() : "linear";
            ui.text("time", left, y + 3, DIM);
            ui.numberBox(left + 26, y, 44, "curve.time", time, 0.02, v -> editor.editLayer(layer, "curve.time",
                    json -> Timeline.setKey(json, channel, key, Timeline.snap(Math.max(0, v)), value)));
            ui.text("value", left + 76, y + 3, DIM);
            ui.numberBox(left + 108, y, 44, "curve.value", value, 0.02, v -> editor.editLayer(layer, "curve.value",
                    json -> Timeline.setKey(json, channel, key, time, limit(v))));
            int bx = left + 160;
            for (String option : new String[] {"linear", "smooth", "step"}) {
                ui.button(bx, y, 44, option, option.equals(ease),
                        () -> editor.editLayer(layer, null, json -> Timeline.setEase(json, channel, key, option)));
                bx += 46;
            }
            ui.button(bx + 2, y, 40, "delete", false, this::delete);
        } else {
            ui.text(MEANING[current], left, y + 3, DIM);
        }
        y += ROW + 3;
        List<EditorPresets.CurvePreset> presets = offset() ? EditorPresets.OFFSETS : EditorPresets.MULTIPLIERS;
        ui.dropdown(left, y, 120, "curve.preset", "Presets", presets.stream().map(EditorPresets.CurvePreset::name).toList(),
                Collections.nCopies(presets.size(), ""), picked -> {
                    for (EditorPresets.CurvePreset preset : presets) {
                        if (!preset.name().equals(picked)) continue;
                        selected = -1;
                        editor.editLayer(layer, null, json -> EditorPresets.apply(json, channel, preset, duration()));
                    }
                });
        if (keys != null) {
            ui.button(left + 126, y, 80, "Remove curve", false, () -> {
                selected = -1;
                editor.editLayer(layer, null, json -> Timeline.removeCurve(json, channel));
            });
        }
    }

    @Override
    boolean delete() {
        JsonArray keys = layer < 0 || layer >= editor.document().layers().size() ? null : Timeline.keys(json(), channel);
        if (keys == null || selected < 0 || selected >= keys.size()) return false;
        int key = selected;
        selected = -1;
        editor.editLayer(layer, null, json -> Timeline.removeKey(json, channel, key));
        return true;
    }
}
