package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.core.Curve;
import com.furiusmax.prismengine.core.Timeline;
import com.google.gson.*;
import java.util.*;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Bottom panel: transport controls, ruler, one track per layer with its clips and bursts, and curve lanes
 */
final class TimelinePanel {
    private static final int LANE = 36, TRACK = 15;
    private static final String[] CHANNELS = {"rate", "speed", "size", "alpha", "x", "y", "z"};
    private static final List<String> HINTS = List.of("emission multiplier", "launch speed multiplier",
            "size and width multiplier", "opacity multiplier", "moves sideways", "moves up and down", "moves forward and back");
    private static final int[] CURVE_COLORS = {0xFFF4A259, 0xFFFF6B9A, 0xFFB48CFF, 0xFFE6E6EE, 0xFFFF5C5C, 0xFF6BDB6B, 0xFF5C9DFF};

    private final PrismEditorScreen editor;
    private final EditorUi ui;
    /** Layers showing their curves, by index */
    final Set<Integer> expanded = new HashSet<>();
    final Set<Integer> locked = new HashSet<>();
    private int scroll, maxScroll;
    private double zoom = 1, viewStart;

    // Ruler mapping of the current frame
    private int rulerX, rulerWidth;
    private double duration;

    TimelinePanel(PrismEditorScreen editor, EditorUi ui) {
        this.editor = editor;
        this.ui = ui;
    }

    void reset() {
        expanded.clear();
        locked.clear();
        scroll = 0;
        zoom = 1;
        viewStart = 0;
    }

    /** Wheel: scrolls the tracks, zooms the time axis with control and pans it with shift */
    void wheel(double mouseX, double amount, boolean control, boolean shift) {
        if (control) {
            double under = timeAt(mouseX);
            zoom = Math.max(1, Math.min(16, zoom * Math.pow(1.2, amount)));
            viewStart = under - (mouseX - rulerX) / rulerWidth * span();
        } else if (shift) {
            viewStart -= amount * span() * 0.1;
        } else {
            scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (amount * TRACK)));
        }
        viewStart = Math.max(0, Math.min(duration - span(), viewStart));
    }

    private double span() {
        return duration / zoom;
    }

    private int xAt(double time) {
        return rulerX + (int) Math.round((time - viewStart) / span() * rulerWidth);
    }

    private double timeAt(double x) {
        return viewStart + (x - rulerX) / rulerWidth * span();
    }

    private double secondsPerUnit() {
        return span() / rulerWidth;
    }

    void draw(int left, int top, int width, int height, double guiZoom) {
        duration = editor.cycleTicks() / 20.0;
        viewStart = Math.max(0, Math.min(duration - span(), viewStart));
        int header = Math.max(left, 190);
        rulerX = header + 4;
        rulerWidth = Math.max(20, width - rulerX - 8);
        ui.g.fill(0, top, width, top + height, PANEL);

        transport(top + 4);
        int rulerY = top + 4 + ROW;
        ruler(rulerY);

        int tracks = rulerY + ROW, bottom = top + height;
        ui.g.enableScissor(0, (int) (tracks * guiZoom), (int) Math.ceil(width * guiZoom), (int) Math.ceil(bottom * guiZoom));
        int first = ui.zones.size();
        JsonArray layers = editor.document().layers();
        int y = tracks - scroll;
        for (int i = 0; i < layers.size(); i++) y = track(i, layers.get(i).getAsJsonObject(), y, header, tracks, bottom);
        ui.g.disableScissor();
        ui.clip(first, 0, tracks, width, bottom);
        maxScroll = Math.max(0, y + scroll - bottom);
        scroll = Math.min(scroll, maxScroll);

        int head = xAt(editor.time());
        if (head >= rulerX && head <= rulerX + rulerWidth) {
            ui.g.fill(head, rulerY, head + 1, bottom, ERROR);
            ui.g.fill(head - 3, rulerY, head + 4, rulerY + 4, ERROR);
        }
    }

    private void transport(int y) {
        ui.button(4, y, 14, "<", false, () -> editor.step(-1));
        ui.button(20, y, 38, editor.playing() ? "Pause" : "Play", editor.playing(), editor::togglePlay);
        ui.button(60, y, 14, ">", false, () -> editor.step(1));
        ui.button(78, y, 34, "Stop", false, editor::stop);
        ui.button(114, y, 34, "Move", editor.moving(), editor::toggleMove);
        ui.text(String.format(Locale.ROOT, "%.2fs", editor.time()), 156, y + 3, TEXT);

        ui.text("length", 196, y + 3, DIM);
        ui.numberBox(236, y, 32, "length", duration, 0.05,
                v -> editor.setRoot("duration", com.furiusmax.prismengine.core.EditorDocument.number(Timeline.snap(v))));
        JsonElement loop = editor.document().root().get("loop");
        boolean looping = loop != null && loop.getAsBoolean();
        ui.button(272, y, 34, "Loop", looping, () -> editor.setRoot("loop", new JsonPrimitive(!looping)));
        ui.text("right click: add clips, bursts, keys   ctrl+wheel: zoom", 314, y + 3, DIM);
    }

    private void ruler(int y) {
        ui.g.fill(rulerX, y, rulerX + rulerWidth, y + ROW - 2, BOX);
        double[] marks = {0.05, 0.1, 0.25, 0.5, 1, 2, 5, 10, 30, 60};
        double mark = marks[marks.length - 1];
        for (double candidate : marks) {
            if (candidate / span() * rulerWidth >= 34) {
                mark = candidate;
                break;
            }
        }
        for (long n = (long) Math.ceil(viewStart / mark); n * mark <= viewStart + span() + 1e-9; n++) {
            int x = xAt(n * mark);
            ui.g.fill(x, y + 8, x + 1, y + ROW - 2, DIM);
            if (x + 22 <= rulerX + rulerWidth) ui.text(EditorUi.format(n * mark), x + 2, y + 2, DIM);
        }
        ui.zone(rulerX, y, rulerWidth, ROW - 2, () -> editor.seek(timeAt(ui.mx)), (dx, dy) -> editor.seek(timeAt(editor.mouseX())),
                null, null);
    }

    private int track(int index, JsonObject layer, int y, int header, int top, int bottom) {
        boolean selected = editor.isSelected(index), open = expanded.contains(index), lock = locked.contains(index);
        boolean hidden = editor.hidden().contains(index);
        String type = editor.layerType(index);
        int color = PrismEditorScreen.typeColor(type);

        ui.g.fill(2, y, header, y + TRACK - 1, selected ? HOVER : BOX);
        ui.g.fill(2, y, 4, y + TRACK - 1, color);
        ui.zone(2, y, header - 2, TRACK - 1, () -> {
            if (ui.control) editor.toggleGroup(index);
            else editor.select(index);
        });

        ui.chevron(8, y + 5, open, TEXT);
        ui.zone(5, y, 12, TRACK - 1, () -> {
            if (!expanded.remove(index)) expanded.add(index);
        });
        eye(20, y + 3, !hidden);
        ui.zone(19, y, 14, TRACK - 1, () -> editor.toggleHidden(index));
        padlock(36, y + 2, lock);
        ui.zone(34, y, 12, TRACK - 1, () -> {
            if (!locked.remove(index)) locked.add(index);
        });
        ui.text(ui.fit((index + 1) + " " + type, header - 100), 50, y + 3, hidden ? DIM : TEXT);
        List<String> missing = new ArrayList<>(), hints = new ArrayList<>();
        for (int c = 0; c < CHANNELS.length; c++) {
            if (Timeline.keys(layer, CHANNELS[c]) != null) continue;
            missing.add(CHANNELS[c]);
            hints.add(HINTS.get(c));
        }
        if (!missing.isEmpty() && !lock) {
            ui.dropdown(header - 48, y, 46, "curve" + index, "curve", missing, hints, channel -> {
                expanded.add(index);
                double neutral = channel.equals("x") || channel.equals("y") || channel.equals("z") ? 0 : 1;
                editor.editLayer(index, null, json -> {
                    Timeline.addKey(json, channel, 0, neutral);
                    Timeline.addKey(json, channel, duration, neutral);
                });
            });
        }

        ui.g.fill(rulerX, y, rulerX + rulerWidth, y + TRACK - 1, BACK);
        clips(index, layer, y, color, lock, hidden);
        y += TRACK;
        if (!open) return y;
        for (int c = 0; c < CHANNELS.length; c++) {
            if (Timeline.keys(layer, CHANNELS[c]) != null) y = lane(index, layer, c, y, header, lock);
        }
        return y;
    }

    private void clips(int index, JsonObject layer, int y, int color, boolean lock, boolean hidden) {
        List<double[]> clips = Timeline.clips(layer, duration);
        // Background first so the clips and bursts on top of it take priority
        if (!lock) {
            ui.zone(rulerX, y, rulerWidth, TRACK - 1, () -> editor.select(index), null,
                    () -> trackMenu(index, layer, -1), () -> addClip(index, timeAt(ui.mx)));
        }
        int alpha = hidden ? 0x40000000 : editor.isSelected(index) ? 0xFF000000 : 0xA0000000;
        for (int c = 0; c < clips.size(); c++) {
            int clip = c;
            double[] window = clips.get(c);
            int from = xAt(window[0]), to = Math.max(xAt(window[1]), from + 3);
            int x0 = Math.max(from, rulerX), x1 = Math.min(to, rulerX + rulerWidth);
            if (x1 <= x0) continue;
            ui.g.fill(x0, y + 1, x1, y + TRACK - 2, color & 0xFFFFFF | alpha);
            ui.g.fill(x0, y + 1, x0 + 2, y + TRACK - 2, TEXT);
            ui.g.fill(x1 - 2, y + 1, x1, y + TRACK - 2, TEXT);
            if (lock) continue;
            clipZone(index, clips, clip, from, Math.max(2, to - from), y, true, true, layer);
            clipZone(index, clips, clip, from - 3, 6, y, true, false, layer);
            clipZone(index, clips, clip, to - 3, 6, y, false, true, layer);
        }
        JsonArray bursts = layer.getAsJsonArray("bursts");
        if (bursts == null) return;
        for (int b = 0; b < bursts.size(); b++) {
            int burst = b;
            double time = bursts.get(b).getAsJsonArray().get(0).getAsDouble();
            double count = bursts.get(b).getAsJsonArray().get(1).getAsDouble();
            int x = xAt(time), cy = y + TRACK / 2 - 1;
            if (x < rulerX || x > rulerX + rulerWidth) continue;
            diamond(x, cy, 5, BACK);
            diamond(x, cy, 4, TEXT);
            if (ui.hover(x - 5, y, 10, TRACK - 1)) ui.tooltip = "Burst of " + (int) count + " at " + EditorUi.format(time) + "s";
            if (lock) continue;
            double[] running = {time};
            ui.zone(x - 5, y, 10, TRACK - 1, () -> editor.select(index), (dx, dy) -> {
                running[0] = Math.max(0, Math.min(duration - Timeline.TICK, running[0] + dx * secondsPerUnit()));
                editor.editLayer(index, "burst" + burst, json -> Timeline.setBurst(json, burst, running[0], count));
            }, () -> ui.popup(List.of("10 particles", "50 particles", "200 particles", "delete burst"), pick -> {
                if (pick.startsWith("delete")) editor.editLayer(index, null, json -> Timeline.removeBurst(json, burst));
                else editor.editLayer(index, null, json -> Timeline.setBurst(json, burst, time,
                        Integer.parseInt(pick.split(" ")[0])));
            }), null);
        }
    }

    private void clipZone(int index, List<double[]> clips, int clip, int x, int w, int y, boolean moveStart,
                          boolean moveStop, JsonObject layer) {
        double[] original = clips.get(clip).clone();
        double[] moved = {0};
        ui.zone(x, y, w, TRACK - 1, () -> editor.select(index), (dx, dy) -> {
            moved[0] += dx * secondsPerUnit();
            double start = original[0], stop = original[1];
            if (moveStart && moveStop) {
                double shift = Math.max(-start, Math.min(duration - stop, Timeline.snap(moved[0])));
                start += shift;
                stop += shift;
            } else if (moveStart) {
                start = Math.max(0, Math.min(stop - Timeline.TICK, Timeline.snap(start + moved[0])));
            } else {
                stop = Math.max(start + Timeline.TICK, Math.min(duration, Timeline.snap(stop + moved[0])));
            }
            List<double[]> next = new ArrayList<>(clips);
            next.set(clip, new double[] {start, stop});
            editor.editLayer(index, "clip" + clip, json -> Timeline.setClips(json, next));
        }, () -> trackMenu(index, layer, clip), null);
    }

    private void trackMenu(int index, JsonObject layer, int clip) {
        double time = Math.max(0, Math.min(duration - Timeline.TICK, Timeline.snap(timeAt(ui.mx))));
        List<String> options = new ArrayList<>(List.of("add clip here"));
        if (clip >= 0) options.add("split clip here");
        if (clip >= 0 && Timeline.clips(layer, duration).size() > 1) options.add("delete clip");
        if (editor.layerType(index).equals("sprites")) options.add("add burst here");
        ui.popup(options, pick -> {
            switch (pick) {
                case "add clip here" -> addClip(index, time);
                case "split clip here" -> editor.editLayer(index, null, json -> Timeline.split(json, duration, time));
                case "delete clip" -> editor.editLayer(index, null, json -> {
                    List<double[]> next = Timeline.clips(json, duration);
                    next.remove(clip);
                    Timeline.setClips(json, next);
                });
                default -> editor.editLayer(index, null, json -> Timeline.addBurst(json, time, 50));
            }
        });
    }

    private void addClip(int index, double time) {
        double start = Math.max(0, Math.min(duration - 0.1, Timeline.snap(time)));
        double stop = Math.min(duration, start + Math.max(0.1, Timeline.snap(duration * 0.2)));
        editor.editLayer(index, null, json -> {
            List<double[]> next = Timeline.clips(json, duration);
            next.add(new double[] {start, stop});
            Timeline.setClips(json, next);
        });
    }

    private int lane(int index, JsonObject layer, int c, int y, int header, boolean lock) {
        String channel = CHANNELS[c];
        JsonArray keys = Timeline.keys(layer, channel);
        int color = CURVE_COLORS[c];
        boolean offset = c >= 4;

        float[] times = new float[keys.size()], values = new float[keys.size()];
        Curve.Ease[] eases = new Curve.Ease[keys.size()];
        double peak = 2;
        for (int k = 0; k < keys.size(); k++) {
            JsonArray key = keys.get(k).getAsJsonArray();
            times[k] = key.get(0).getAsFloat();
            values[k] = key.get(1).getAsFloat();
            eases[k] = key.size() > 2 ? Curve.Ease.valueOf(key.get(2).getAsString().toUpperCase(Locale.ROOT)) : Curve.Ease.LINEAR;
            peak = Math.max(peak, Math.ceil(Math.abs(values[k])));
        }
        Curve curve = new Curve(times, values, eases);
        double high = peak, low = offset ? -peak : 0;
        int inner = LANE - 8;

        ui.g.fill(14, y, header, y + LANE - 1, BOX);
        ui.g.fill(14, y, 16, y + LANE - 1, color);
        ui.text(channel, 22, y + 4, color);
        ui.text(EditorUi.format(high), header - 22, y + 3, DIM);
        ui.text(EditorUi.format(low), header - 22, y + LANE - 12, DIM);
        if (!lock) {
            ui.button(68, y + LANE - 16, 30, "edit", false, () -> {
                editor.select(index);
                editor.openCurves(channel);
            });
            ui.button(22, y + LANE - 16, 44, "remove", false,
                    () -> editor.editLayer(index, null, json -> Timeline.removeCurve(json, channel)));
        }
        ui.g.fill(rulerX, y, rulerX + rulerWidth, y + LANE - 1, BACK);
        int zero = y + 4 + (int) (high / (high - low) * inner);
        ui.g.fill(rulerX, zero, rulerX + rulerWidth, zero + 1, LINE);

        float lastX = 0, lastY = 0;
        for (int x = rulerX; x <= rulerX + rulerWidth; x += 3) {
            float value = curve.sample((float) timeAt(x));
            float py = (float) (y + 4 + (high - value) / (high - low) * inner);
            if (x > rulerX) ui.line(lastX, lastY, x, py, 1, color);
            lastX = x;
            lastY = py;
        }
        if (!lock) {
            Runnable add = () -> {
                double time = Math.max(0, Math.min(duration, Timeline.snap(timeAt(ui.mx))));
                double value = Math.max(low, Math.min(high, high - (ui.my - y - 4) / (double) inner * (high - low)));
                editor.editLayer(index, null, json -> Timeline.addKey(json, channel, time, value));
            };
            ui.zone(rulerX, y, rulerWidth, LANE - 1, () -> editor.select(index), null, add, add);
        }
        for (int k = 0; k < keys.size(); k++) {
            int key = k;
            int x = xAt(times[k]), py = (int) (y + 4 + (high - values[k]) / (high - low) * inner);
            if (x < rulerX - 3 || x > rulerX + rulerWidth + 3) continue;
            ui.g.fill(x - 3, py - 3, x + 3, py + 3, BACK);
            ui.g.fill(x - 2, py - 2, x + 2, py + 2, TEXT);
            if (ui.hover(x - 4, py - 4, 8, 8)) {
                ui.tooltip = channel + " " + EditorUi.format(values[k]) + " at " + EditorUi.format(times[k]) + "s, "
                        + eases[k].name().toLowerCase(Locale.ROOT);
            }
            if (lock) continue;
            double[] running = {times[k], values[k]};
            ui.zone(x - 4, py - 4, 8, 8, () -> editor.select(index), (dx, dy) -> {
                running[0] = Math.max(0, Math.min(duration, running[0] + dx * secondsPerUnit()));
                running[1] -= dy / inner * (high - low);
                double value = Math.max(offset ? -64 : 0, Math.min(offset ? 64 : 10, running[1]));
                editor.editLayer(index, channel + key, json -> Timeline.setKey(json, channel, key,
                        Timeline.snap(running[0]), Math.round(value * 20) / 20.0));
            }, () -> ui.popup(List.of("linear", "smooth", "step", "delete key"), pick -> editor.editLayer(index, null, json -> {
                if (pick.equals("delete key")) Timeline.removeKey(json, channel, key);
                else Timeline.setEase(json, channel, key, pick);
            })), null);
        }
        return y + LANE;
    }

    private void eye(int x, int y, boolean open) {
        int color = open ? TEXT : DIM;
        ui.g.fill(x + 3, y + 1, x + 9, y + 2, color);
        ui.g.fill(x + 3, y + 6, x + 9, y + 7, color);
        ui.g.fill(x + 1, y + 2, x + 3, y + 3, color);
        ui.g.fill(x + 9, y + 2, x + 11, y + 3, color);
        ui.g.fill(x + 1, y + 5, x + 3, y + 6, color);
        ui.g.fill(x + 9, y + 5, x + 11, y + 6, color);
        ui.g.fill(x, y + 3, x + 1, y + 5, color);
        ui.g.fill(x + 11, y + 3, x + 12, y + 5, color);
        if (open) ui.g.fill(x + 5, y + 3, x + 7, y + 5, color);
        else ui.line(x + 1, y + 8, x + 11, y, 1, ERROR);
    }

    private void padlock(int x, int y, boolean closed) {
        int color = closed ? 0xFFFFC857 : DIM;
        ui.g.fill(x, y + 4, x + 8, y + 10, color);
        ui.g.fill(x + 1, y + 1, x + 2, y + 4, color);
        ui.g.fill(x + 2, y, x + 6, y + 1, color);
        if (closed) ui.g.fill(x + 6, y + 1, x + 7, y + 4, color);
    }

    private void diamond(int x, int y, int r, int color) {
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            ui.g.fill(x - half, y + i, x + half + 1, y + i + 1, color);
        }
    }
}
