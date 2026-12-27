package com.furiusmax.prismengine.client.editor;

import java.util.List;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * The tools of a viewport: a small bar of icons that can be dragged out of the way or folded
 */
final class ToolPalette {
    private static final int BUTTON = 15, GAP = 5, GRIP = 9;

    /**
     * @param icon what it shows, {@code null} leaves a gap
     * @param hint shown while hovering
     */
    record Item(String[] icon, String hint, boolean active, Runnable click) {
        static Item gap() {
            return new Item(null, "", false, null);
        }
    }

    private final PrismScreenBase screen;
    private final EditorUi ui;
    private final String key;
    private double x = -1, y = -1;
    private boolean folded;

    /** @param key name under which its place is remembered */
    ToolPalette(PrismScreenBase screen, EditorUi ui, String key) {
        this.screen = screen;
        this.ui = ui;
        this.key = key;
    }

    /** Draws it inside the area, at the bottom left until it is moved */
    void draw(int left, int top, int width, int height, List<Item> items) {
        if (x < 0) {
            x = screen.preference(key + ".x", 4);
            y = screen.preference(key + ".y", 1_000_000);
        }
        int w = GRIP + BUTTON + 4;
        if (!folded) {
            w = GRIP + 2;
            for (Item item : items) w += item.icon() == null ? GAP : BUTTON + 1;
            w += BUTTON + 3;
        }
        int h = BUTTON + 4;
        // Positions are relative to the viewport, which changes size with the panels
        int px = left + (int) Math.max(0, Math.min(x, width - w));
        int py = top + (int) Math.max(0, Math.min(y, height - h - 2));

        ui.g.fill(px - 1, py - 1, px + w + 1, py + h + 1, LINE);
        ui.g.fill(px, py, px + w, py + h, 0xF01B1B22);
        ui.zone(px, py, w, h, () -> {});

        for (int row = 0; row < 3; row++) {
            ui.g.fill(px + 2, py + 5 + row * 4, px + 4, py + 7 + row * 4, DIM);
            ui.g.fill(px + 5, py + 5 + row * 4, px + 7, py + 7 + row * 4, DIM);
        }
        if (ui.hover(px, py, GRIP, h)) ui.tooltip = "Drag to move the tools";
        int startX = px - left, startY = py - top;
        double[] moved = {0, 0};
        ui.zone(px, py, GRIP, h, () -> {}, (dx, dy) -> {
            moved[0] += dx;
            moved[1] += dy;
            x = Math.max(0, startX + moved[0]);
            y = Math.max(0, startY + moved[1]);
            screen.preferences().setProperty(key + ".x", Double.toString(x));
            screen.preferences().setProperty(key + ".y", Double.toString(y));
        }, null, null);

        int cx = px + GRIP + 1;
        if (!folded) {
            for (Item item : items) {
                if (item.icon() == null) {
                    ui.g.fill(cx + 2, py + 3, cx + 3, py + h - 3, LINE);
                    cx += GAP;
                    continue;
                }
                button(cx, py + 2, item.icon(), item.hint(), item.active(), item.click());
                cx += BUTTON + 1;
            }
            cx += 2;
        }
        boolean hover = ui.hover(cx, py + 2, BUTTON, BUTTON);
        ui.g.fill(cx, py + 2, cx + BUTTON, py + 2 + BUTTON, hover ? HOVER : 0x00000000);
        ui.chevron(cx + 5, py + 7, !folded, DIM);
        if (hover) ui.tooltip = folded ? "Show the tools" : "Fold the tools";
        ui.zone(cx, py + 2, BUTTON, BUTTON, () -> folded = !folded);
    }

    private void button(int bx, int by, String[] icon, String hint, boolean active, Runnable click) {
        boolean hover = ui.hover(bx, by, BUTTON, BUTTON);
        ui.g.fill(bx, by, bx + BUTTON, by + BUTTON, active ? ACCENT : hover ? HOVER : BOX);
        Icons.draw(ui.g, icon, bx + 2, by + 2, TEXT);
        if (hover) ui.tooltip = hint;
        ui.zone(bx, by, BUTTON, BUTTON, click);
    }
}
