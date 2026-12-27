package com.furiusmax.prismengine.client.editor;

import java.util.function.Consumer;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Floating color chooser: a saturation and brightness square, a hue strip and ready made swatches
 */
final class ColorPicker {
    static final int WIDTH = 132, HEIGHT = 130;
    private static final int[] SWATCHES = {0xFFFFFF, 0xFF3B30, 0xFF7A00, 0xFFD60A, 0x4CD964, 0x46C8FF, 0x3A6BFF,
            0x8B5CF6, 0xFF4FD8, 0x000000};

    private final PrismScreenBase screen;
    private final EditorUi ui;
    private Consumer<String> apply;
    private float hue, saturation, value;
    int x, y;

    ColorPicker(PrismScreenBase screen, EditorUi ui) {
        this.screen = screen;
        this.ui = ui;
    }

    boolean open() {
        return apply != null;
    }

    boolean contains(double px, double py) {
        return open() && px >= x && px < x + WIDTH && py >= y && py < y + HEIGHT;
    }

    void show(int x, int y, int rgb, Consumer<String> apply) {
        this.x = Math.max(2, Math.min(x, screen.viewWidth - WIDTH - 2));
        this.y = Math.max(2, Math.min(y, screen.viewHeight - HEIGHT - 2));
        this.apply = apply;
        read(rgb);
    }

    void close() {
        apply = null;
    }

    private void read(int rgb) {
        float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), spread = max - Math.min(r, Math.min(g, b));
        value = max;
        saturation = max == 0 ? 0 : spread / max;
        if (spread == 0) return;
        float sector = max == r ? (g - b) / spread : max == g ? 2 + (b - r) / spread : 4 + (r - g) / spread;
        hue = (sector / 6 + 1) % 1;
    }

    private static int rgb(float h, float s, float v) {
        float[] out = new float[3];
        for (int i = 0; i < 3; i++) {
            float k = ((5 - i * 2) + h * 6) % 6;
            out[i] = v - v * s * Math.max(0, Math.min(1, Math.min(k, 4 - k)));
        }
        return Math.round(out[0] * 255) << 16 | Math.round(out[1] * 255) << 8 | Math.round(out[2] * 255);
    }

    private void emit() {
        apply.accept(String.format("#%06X", rgb(hue, saturation, value)));
    }

    private static float unit(double v) {
        return (float) Math.max(0, Math.min(1, v));
    }

    void draw() {
        if (!open()) return;
        ui.g.fill(x - 1, y - 1, x + WIDTH + 1, y + HEIGHT + 1, ACCENT);
        ui.g.fill(x, y, x + WIDTH, y + HEIGHT, PANEL);
        // Swallows clicks so they do not reach whatever is underneath
        ui.zone(x, y, WIDTH, HEIGHT, () -> {});

        int left = x + 6, top = y + 6, w = 120, h = 64;
        for (int i = 0; i < w; i += 4) {
            for (int j = 0; j < h; j += 4) {
                ui.g.fill(left + i, top + j, left + i + 4, top + j + 4, 0xFF000000 | rgb(hue, (i + 2f) / w, 1 - (j + 2f) / h));
            }
        }
        int cx = left + Math.round(saturation * (w - 1)), cy = top + Math.round((1 - value) * (h - 1));
        ui.g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFF000000);
        ui.g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFFFFFFF);
        Runnable square = () -> {
            saturation = unit((screen.mouseX() - left) / w);
            value = unit(1 - (screen.mouseY() - top) / h);
            emit();
        };
        ui.zone(left, top, w, h, square, (dx, dy) -> square.run(), null, null);

        int strip = top + h + 4;
        for (int i = 0; i < w; i += 2) ui.g.fill(left + i, strip, left + i + 2, strip + 10, 0xFF000000 | rgb(i / (float) w, 1, 1));
        int at = left + Math.round(hue * (w - 2));
        ui.g.fill(at, strip - 2, at + 2, strip + 12, 0xFFFFFFFF);
        Runnable pickHue = () -> {
            hue = unit((screen.mouseX() - left) / w);
            emit();
        };
        ui.zone(left, strip, w, 10, pickHue, (dx, dy) -> pickHue.run(), null, null);

        int row = strip + 15;
        for (int i = 0; i < SWATCHES.length; i++) {
            int color = SWATCHES[i], sx = left + i * 12;
            ui.g.fill(sx, row, sx + 11, row + 11, LINE);
            ui.g.fill(sx + 1, row + 1, sx + 10, row + 10, 0xFF000000 | color);
            ui.zone(sx, row, 11, 11, () -> {
                read(color);
                emit();
            });
        }
        ui.button(left, row + 15, w, "Done", false, this::close);
    }
}
