package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.core.EditorDocument;
import com.furiusmax.prismengine.core.EditorPresets;
import com.furiusmax.prismengine.core.Gradient;
import com.google.gson.*;
import java.util.*;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Colors of a layer over its life: stops placed anywhere on a bar, each with its color and opacity
 */
final class GradientWindow extends FloatingWindow {
    private static final int WIDTH = 318, HEIGHT = 224, BAR = 306, SQUARE_W = 150, SQUARE_H = 76;
    private static final int MAX_STOPS = 8;

    /** A color of the gradient, {@code color} being ARGB */
    private record Stop(float at, int color) {}

    private int selected, layer = -1;
    private float hue, saturation, value;
    /** Color the sliders were last set from, so dragging does not lose the hue on greys */
    private int shown = -1;

    GradientWindow(PrismEditorScreen editor, EditorUi ui) {
        super(editor, ui, WIDTH, HEIGHT);
    }

    /** @return whether layers of the type are tinted at all */
    static boolean colored(String type) {
        return !type.equals("sound") && !type.equals("shake") && !type.equals("distort") && !type.equals("camera") && !type.equals("force");
    }

    @Override
    String title() {
        int index = editor.selected();
        if (index < 0 || !editor.group().isEmpty() || !colored(editor.layerType(index))) return null;
        if (index != layer) {
            layer = index;
            selected = 0;
            shown = -1;
        }
        return "Color of layer " + (index + 1) + " (" + editor.layerType(index) + ") over its life";
    }

    // The document

    private static int argb(String color) {
        int rgb = Integer.parseInt(color.substring(1, 7), 16);
        int alpha = color.length() == 9 ? Integer.parseInt(color.substring(7), 16) : 255;
        return alpha << 24 | rgb;
    }

    private static String hex(int color) {
        String rgb = String.format("#%06X", color & 0xFFFFFF);
        return color >>> 24 == 255 ? rgb : rgb + String.format("%02X", color >>> 24);
    }

    private static List<String> defaults(String type) {
        return switch (type) {
            case "flash" -> List.of("#FFFFFFB0", "#FFFFFF00");
            case "light" -> List.of("#FFA040");
            case "fog" -> List.of("#C4CCD8");
            case "mark" -> List.of("#140C08E6");
            default -> List.of("#FFFFFF", "#FFFFFF00");
        };
    }

    private List<Stop> stops() {
        JsonObject json = editor.document().layers().get(layer).getAsJsonObject();
        List<String> colors = new ArrayList<>();
        if (json.has("color")) json.getAsJsonArray("color").forEach(c -> colors.add(c.getAsString()));
        else colors.addAll(defaults(editor.layerType(layer)));
        float[] at = Gradient.even(colors.size());
        JsonArray positions = json.getAsJsonArray("colorStops");
        for (int i = 0; positions != null && i < at.length; i++) at[i] = positions.get(i).getAsFloat();
        List<Stop> out = new ArrayList<>();
        for (int i = 0; i < at.length; i++) out.add(new Stop(at[i], argb(colors.get(i))));
        return out;
    }

    /** Writes both lists at once, they always have the same length */
    private void write(List<Stop> stops, String group) {
        editor.editLayer(layer, group, json -> {
            JsonArray colors = new JsonArray(), positions = new JsonArray();
            float[] at = new float[stops.size()];
            for (int i = 0; i < at.length; i++) {
                at[i] = stops.get(i).at();
                colors.add(hex(stops.get(i).color()));
                positions.add(EditorDocument.number(at[i]));
            }
            json.add("color", colors);
            if (Gradient.isEven(at)) json.remove("colorStops");
            else json.add("colorStops", positions);
        });
    }

    private static int[] colors(List<Stop> stops) {
        return stops.stream().mapToInt(Stop::color).toArray();
    }

    private static float[] positions(List<Stop> stops) {
        float[] out = new float[stops.size()];
        for (int i = 0; i < out.length; i++) out[i] = stops.get(i).at();
        return out;
    }

    private void bar(int x, int y, int w, int h, int[] colors, float[] at) {
        for (int i = 0; i < w; i += 2) {
            ui.g.fill(x + i, y, x + Math.min(w, i + 2), y + h, Gradient.sample(colors, at, (i + 1f) / w));
        }
    }

    private static float unit(double v) {
        return (float) Math.max(0, Math.min(1, v));
    }

    // Drawing

    @Override
    void content(int x, int y) {
        List<Stop> stops = stops();
        selected = Math.max(0, Math.min(selected, stops.size() - 1));
        checker(x, y, BAR, 24);
        bar(x, y, BAR, 24, colors(stops), positions(stops));
        ui.zone(x, y, BAR, 24, () -> add(unit((editor.mouseX() - x) / BAR)));
        if (ui.hover(x, y, BAR, 24) && stops.size() < MAX_STOPS) ui.tooltip = "Click to add a color here";
        ui.text("birth", x, y + 37, DIM);
        ui.text("death", x + BAR - ui.font.width("death"), y + 37, DIM);
        handles(x, y + 25, stops);
        chosen(x, y + 50, stops);
        presets(x, y + 50 + SQUARE_H + 22);
    }

    private void add(float at) {
        List<Stop> stops = stops();
        if (stops.size() >= MAX_STOPS) return;
        int color = Gradient.sample(colors(stops), positions(stops), at);
        int index = 0;
        while (index < stops.size() && stops.get(index).at() <= at) index++;
        stops.add(index, new Stop(at, color));
        selected = index;
        write(stops, null);
    }

    private void handles(int x, int y, List<Stop> stops) {
        for (int i = 0; i < stops.size(); i++) {
            int index = i;
            Stop stop = stops.get(i);
            int px = x + Math.round(stop.at() * (BAR - 1));
            ui.g.fill(px - 1, y, px + 2, y + 3, TEXT);
            ui.g.fill(px - 4, y + 3, px + 5, y + 12, i == selected ? 0xFFFFFFFF : LINE);
            ui.g.fill(px - 3, y + 4, px + 4, y + 11, 0xFF000000 | stop.color());
            ui.zone(px - 4, y, 9, 12, () -> selected = index, (dx, dy) -> {
                selected = index;
                List<Stop> now = stops();
                float min = index == 0 ? 0 : now.get(index - 1).at();
                float max = index == now.size() - 1 ? 1 : now.get(index + 1).at();
                float at = Math.round(unit((editor.mouseX() - x) / BAR) * 100) / 100f;
                now.set(index, new Stop(Math.max(min, Math.min(max, at)), now.get(index).color()));
                write(now, "stop" + index);
            }, () -> {
                selected = index;
                delete();
            }, null);
        }
    }

    private void recolor(int color, String group) {
        List<Stop> stops = stops();
        stops.set(selected, new Stop(stops.get(selected).at(), color));
        shown = color;
        write(stops, group);
    }

    private void read(int color) {
        float r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), spread = max - Math.min(r, Math.min(g, b));
        value = max;
        saturation = max == 0 ? 0 : spread / max;
        if (spread == 0) return;
        float sector = max == r ? (g - b) / spread : max == g ? 2 + (b - r) / spread : 4 + (r - g) / spread;
        hue = (sector / 6 + 1) % 1;
    }

    private static int rgb(float h, float s, float v) {
        int out = 0;
        for (int i = 0; i < 3; i++) {
            float k = ((5 - i * 2) + h * 6) % 6;
            out = out << 8 | Math.round((v - v * s * Math.max(0, Math.min(1, Math.min(k, 4 - k)))) * 255);
        }
        return out;
    }

    /** Square, sliders and boxes of the selected stop */
    private void chosen(int x, int y, List<Stop> stops) {
        Stop stop = stops.get(selected);
        int color = stop.color();
        if (color != shown) {
            read(color);
            shown = color;
        }
        for (int i = 0; i < SQUARE_W; i += 5) {
            for (int j = 0; j < SQUARE_H; j += 4) {
                ui.g.fill(x + i, y + j, x + i + 5, y + j + 4,
                        0xFF000000 | rgb(hue, (i + 2.5f) / SQUARE_W, 1 - (j + 2f) / SQUARE_H));
            }
        }
        int cx = x + Math.round(saturation * (SQUARE_W - 1)), cy = y + Math.round((1 - value) * (SQUARE_H - 1));
        ui.g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFF000000);
        ui.g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFFFFF);
        Runnable square = () -> {
            saturation = unit((editor.mouseX() - x) / SQUARE_W);
            value = unit(1 - (editor.mouseY() - y) / SQUARE_H);
            recolor(color & 0xFF000000 | rgb(hue, saturation, value), "square");
        };
        ui.zone(x, y, SQUARE_W, SQUARE_H, square, (dx, dy) -> square.run(), null, null);

        int strip = y + SQUARE_H + 4;
        for (int i = 0; i < SQUARE_W; i += 2) ui.g.fill(x + i, strip, x + i + 2, strip + 10, 0xFF000000 | rgb(i / (float) SQUARE_W, 1, 1));
        int at = x + Math.round(hue * (SQUARE_W - 2));
        ui.g.fill(at, strip - 1, at + 2, strip + 11, 0xFFFFFFFF);
        Runnable pickHue = () -> {
            hue = unit((editor.mouseX() - x) / SQUARE_W);
            recolor(color & 0xFF000000 | rgb(hue, saturation, value), "hue");
        };
        ui.zone(x, strip, SQUARE_W, 10, pickHue, (dx, dy) -> pickHue.run(), null, null);

        int right = x + SQUARE_W + 10, wide = BAR - SQUARE_W - 10, box = right + 50, w = wide - 50;
        ui.text("opacity", right, y + 3, DIM);
        checker(box, y, w, 12);
        int alpha = color >>> 24;
        for (int i = 0; i < w; i += 2) {
            ui.g.fill(box + i, y, box + i + 2, y + 12, (i * 255 / w) << 24 | color & 0xFFFFFF);
        }
        int mark = box + alpha * (w - 2) / 255;
        ui.g.fill(mark, y - 1, mark + 2, y + 13, 0xFFFFFFFF);
        Runnable fade = () -> recolor((int) (unit((editor.mouseX() - box) / w) * 255) << 24 | color & 0xFFFFFF, "alpha");
        ui.zone(box, y, w, 12, fade, (dx, dy) -> fade.run(), null, null);
        int row = y + ROW + 2;
        ui.text("hex", right, row + 3, DIM);
        ui.textBox(box, row, w, "gradient.hex", hex(color), typed -> {
            String text = typed.trim().startsWith("#") ? typed.trim() : "#" + typed.trim();
            if (text.matches("#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})")) recolor(argb(text), null);
            else ui.onError.accept("Use a color like #40A0FF or #40A0FF80");
        });
        row += ROW;
        ui.text("position", right, row + 3, DIM);
        ui.numberBox(box, row, w, "gradient.at", stop.at(), 0.005, v -> {
            List<Stop> now = stops();
            float min = selected == 0 ? 0 : now.get(selected - 1).at();
            float max = selected == now.size() - 1 ? 1 : now.get(selected + 1).at();
            now.set(selected, new Stop((float) Math.max(min, Math.min(max, v)), now.get(selected).color()));
            write(now, "position");
        });
        row += ROW + 2;
        int half = (wide - 3) / 2;
        ui.button(right, row, half, "Delete", false, this::delete);
        ui.button(right + half + 3, row, half, "Reverse", false, () -> {
            List<Stop> now = stops(), reversed = new ArrayList<>();
            for (int i = now.size() - 1; i >= 0; i--) reversed.add(new Stop(1 - now.get(i).at(), now.get(i).color()));
            selected = now.size() - 1 - selected;
            write(reversed, null);
        });
        row += ROW;
        ui.button(right, row, wide, "Space evenly", false, () -> {
            List<Stop> now = stops();
            float[] even = Gradient.even(now.size());
            for (int i = 0; i < even.length; i++) now.set(i, new Stop(even[i], now.get(i).color()));
            write(now, null);
        });
    }

    private void presets(int x, int y) {
        int w = BAR / EditorPresets.GRADIENTS.size();
        for (int i = 0; i < EditorPresets.GRADIENTS.size(); i++) {
            EditorPresets.GradientPreset preset = EditorPresets.GRADIENTS.get(i);
            int px = x + i * w;
            int[] colors = Arrays.stream(preset.colors()).mapToInt(GradientWindow::argb).toArray();
            checker(px, y, w - 2, 14);
            bar(px, y, w - 2, 14, colors, preset.stops());
            if (ui.hover(px, y, w - 2, 14)) ui.tooltip = preset.name();
            ui.zone(px, y, w - 2, 14, () -> {
                List<Stop> next = new ArrayList<>();
                for (int k = 0; k < colors.length; k++) next.add(new Stop(preset.stops()[k], colors[k]));
                selected = 0;
                write(next, null);
            });
        }
    }

    @Override
    boolean delete() {
        if (layer < 0 || layer >= editor.document().layers().size()) return false;
        List<Stop> stops = stops();
        if (stops.size() <= 1 || selected >= stops.size()) return false;
        stops.remove(selected);
        selected = Math.max(0, selected - 1);
        write(stops, null);
        return true;
    }
}
