package com.furiusmax.prismengine.client.editor;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * A window over the editor, moved by its title bar, so the preview stays in sight while working in it
 */
abstract class FloatingWindow {
    private static final int TITLE = 16;

    final PrismEditorScreen editor;
    final EditorUi ui;
    private final int width, height;
    private double left = -1, top = -1;
    private boolean open;

    FloatingWindow(PrismEditorScreen editor, EditorUi ui, int width, int height) {
        this.editor = editor;
        this.ui = ui;
        this.width = width;
        this.height = height;
    }

    void show() {
        open = true;
    }

    void close() {
        open = false;
    }

    boolean isOpen() {
        return open;
    }

    boolean contains(double x, double y) {
        return open && x >= left && x < left + width && y >= top && y < top + height;
    }

    /** @return title of the window, {@code null} if what it was editing is gone */
    abstract String title();

    abstract void content(int x, int y);

    /** @return whether something selected was deleted */
    abstract boolean delete();

    void draw() {
        if (!open) return;
        String title = title();
        if (title == null) {
            open = false;
            return;
        }
        if (left < 0) {
            left = (ui.viewWidth - width) / 2.0;
            top = ui.viewHeight - height - 8;
        }
        left = Math.max(0, Math.min(ui.viewWidth - width, left));
        top = Math.max(PrismScreenBase.TOP, Math.min(ui.viewHeight - height, top));
        int x = (int) left, y = (int) top;
        // Nothing underneath reacts
        if (contains(ui.mx, ui.my)) ui.tooltip = null;
        ui.g.pose().pushPose();
        ui.g.pose().translate(0, 0, 200);
        ui.g.fill(x - 1, y - 1, x + width + 1, y + height + 1, ACCENT);
        ui.g.fill(x, y, x + width, y + height, PANEL);
        ui.zone(x, y, width, height, () -> {}, (dx, dy) -> {}, () -> {}, null);
        ui.g.fill(x, y, x + width, y + TITLE, BOX);
        ui.zone(x, y, width - 18, TITLE, () -> {}, (dx, dy) -> {
            left += dx;
            top += dy;
        }, null, null);
        ui.text(title, x + 6, y + 4, TEXT);
        ui.button(x + width - 17, y + 2, 14, "x", false, this::close);
        content(x + 6, y + TITLE + 5);
        ui.g.pose().popPose();
    }

    /** Grey squares, so transparency can be seen */
    void checker(int x, int y, int w, int h) {
        for (int i = 0; i < w; i += 6) {
            for (int j = 0; j < h; j += 6) {
                ui.g.fill(x + i, y + j, x + Math.min(w, i + 6), y + Math.min(h, j + 6),
                        (i + j) / 6 % 2 == 0 ? 0xFF55555F : 0xFF3A3A42);
            }
        }
    }
}
