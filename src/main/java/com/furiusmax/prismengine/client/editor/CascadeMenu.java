package com.furiusmax.prismengine.client.editor;

import java.util.ArrayList;
import java.util.List;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Context menu with folders that open on hover
 */
final class CascadeMenu {
    private static final int ITEM = 13, MIN_WIDTH = 90, MAX_WIDTH = 160;

    /**
     * @param hint tooltip, may be empty
     * @param action run when clicked, {@code null} for folders
     * @param children content of a folder, {@code null} for actions
     */
    record Item(String label, String hint, Runnable action, List<Item> children) {
        static Item of(String label, String hint, Runnable action) {
            return new Item(label, hint, action, null);
        }

        static Item folder(String label, List<Item> children) {
            return new Item(label, "", null, children);
        }
    }

    private final PrismScreenBase screen;
    private final EditorUi ui;
    /** Index of the open folder of every column */
    private final List<Integer> path = new ArrayList<>();
    private List<Item> items;
    private int x, y;

    CascadeMenu(PrismScreenBase screen, EditorUi ui) {
        this.screen = screen;
        this.ui = ui;
    }

    boolean open() {
        return items != null;
    }

    void show(int x, int y, List<Item> items) {
        this.items = items;
        this.x = x;
        this.y = y;
        path.clear();
    }

    void close() {
        items = null;
    }

    void draw() {
        if (!open()) return;
        // Nothing underneath reacts while the menu is open, clicking outside closes it
        ui.zones.clear();
        ui.tooltip = null;
        ui.zone(0, 0, screen.viewWidth, screen.viewHeight, this::close, null, this::close, null);
        ui.g.pose().pushPose();
        ui.g.pose().translate(0, 0, 300);

        List<Item> column = items;
        int left = x, top = y, depth = 0, previousWidth = 0;
        while (column != null) {
            int width = MIN_WIDTH;
            for (Item item : column) width = Math.max(width, ui.font.width(item.label()) + 20);
            width = Math.min(MAX_WIDTH, width);
            int height = column.size() * ITEM + 4;
            // Folders open to the right unless there is no room left
            if (depth > 0 && left + width > screen.viewWidth) left -= width + previousWidth - 2;
            int cx = Math.max(0, Math.min(left, screen.viewWidth - width));
            int cy = Math.max(0, Math.min(top, screen.viewHeight - height));

            ui.g.fill(cx - 1, cy - 1, cx + width + 1, cy + height + 1, ACCENT);
            ui.g.fill(cx, cy, cx + width, cy + height, PANEL);
            ui.zone(cx, cy, width, height, () -> {}, null, () -> {}, null);
            List<Item> next = null;
            int nextTop = 0;
            for (int i = 0; i < column.size(); i++) {
                Item item = column.get(i);
                int iy = cy + 2 + i * ITEM;
                boolean hovered = ui.mx >= cx && ui.mx < cx + width && ui.my >= iy && ui.my < iy + ITEM;
                if (hovered) {
                    while (path.size() > depth) path.remove(path.size() - 1);
                    if (item.children() != null) path.add(i);
                    if (!item.hint().isEmpty()) ui.tooltip = item.hint();
                }
                boolean expanded = path.size() > depth && path.get(depth) == i;
                if (hovered || expanded) ui.g.fill(cx + 1, iy, cx + width - 1, iy + ITEM, HOVER);
                ui.text(ui.fit(item.label(), width - 16), cx + 6, iy + 3, TEXT);
                if (item.children() != null) {
                    ui.chevron(cx + width - 9, iy + 4, false, DIM);
                    ui.zone(cx, iy, width, ITEM, () -> {});
                } else {
                    Runnable run = () -> {
                        close();
                        item.action().run();
                    };
                    ui.zone(cx, iy, width, ITEM, run, null, run, null);
                }
                if (expanded) {
                    next = item.children();
                    nextTop = iy - 2;
                }
            }
            column = next;
            left = cx + width - 1;
            previousWidth = width;
            top = nextTop;
            depth++;
        }
        ui.g.pose().popPose();
    }
}
