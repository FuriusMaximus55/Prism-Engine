package com.furiusmax.prismengine.client.editor;

import com.mojang.math.Axis;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Immediate mode widgets shared by the editor panels
 * <p>
 * Panels draw and register their clickable zones every frame, the screen routes the mouse to them
 */
final class EditorUi {
    static final int ROW = 15;
    static final int BACK = 0xFF121218, PANEL = 0xFF1B1B22, LINE = 0xFF34343F, BOX = 0xFF2A2A35,
            HOVER = 0xFF3C3C4E, ACCENT = 0xFF6C5CE7, TEXT = 0xFFE6E6EE, DIM = 0xFF8A8A99, ERROR = 0xFFFF6B6B;

    interface Drag {
        void move(double dx, double dy);
    }

    /**
     * Clickable area
     *
     * @param click run when pressed and released without moving
     * @param drag receives the movement while held
     * @param context right click action
     * @param twice double click action
     */
    record Zone(int x, int y, int w, int h, Runnable click, Drag drag, Runnable context, Runnable twice) {
        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private record Menu(String key, int x, int y, int w, List<String> values, List<String> hints, String current,
                        Consumer<String> pick) {}

    final List<Zone> zones = new ArrayList<>();
    GuiGraphics g;
    Font font;
    int mx, my, viewWidth, viewHeight;
    String tooltip;
    Consumer<String> onError = message -> {};
    boolean shift, control;

    private Menu menu;
    private int menuScroll;
    private String editing, input = "";
    private Consumer<String> submit;

    void begin(GuiGraphics graphics, Font font, int mx, int my, int viewWidth, int viewHeight) {
        this.g = graphics;
        this.font = font;
        this.mx = mx;
        this.my = my;
        this.viewWidth = viewWidth;
        this.viewHeight = viewHeight;
        zones.clear();
        tooltip = null;
    }

    /** Draws whatever floats above the panels */
    void end(boolean dragging) {
        if (menu != null) drawMenu();
        else if (tooltip != null && !dragging) drawTooltip();
    }

    boolean hover(int x, int y, int w, int h) {
        return menu == null && mx >= x && mx < x + w && my >= y && my < y + h;
    }

    void zone(int x, int y, int w, int h, Runnable click, Drag drag, Runnable context, Runnable twice) {
        zones.add(new Zone(x, y, w, h, click, drag, context, twice));
    }

    void zone(int x, int y, int w, int h, Runnable click) {
        zone(x, y, w, h, click, null, null, null);
    }

    /** Keeps only the part of the zones added since {@code first} that lies inside the area */
    void clip(int first, int left, int top, int right, int bottom) {
        for (int i = zones.size() - 1; i >= first; i--) {
            Zone z = zones.get(i);
            int x0 = Math.max(z.x(), left), y0 = Math.max(z.y(), top);
            int x1 = Math.min(z.x() + z.w(), right), y1 = Math.min(z.y() + z.h(), bottom);
            if (x1 <= x0 || y1 <= y0) zones.remove(i);
            else zones.set(i, new Zone(x0, y0, x1 - x0, y1 - y0, z.click(), z.drag(), z.context(), z.twice()));
        }
    }

    void text(String value, int x, int y, int color) {
        g.drawString(font, value, x, y, color, false);
    }

    String fit(String value, int width) {
        return font.plainSubstrByWidth(value, Math.max(0, width));
    }

    void button(int x, int y, int w, String label, boolean active, Runnable click) {
        g.fill(x, y, x + w, y + ROW - 2, active ? ACCENT : hover(x, y, w, ROW - 2) ? HOVER : BOX);
        String shown = fit(label, w - 4);
        text(shown, x + (w - font.width(shown)) / 2, y + 3, TEXT);
        zone(x, y, w, ROW - 2, click);
    }

    void line(float x0, float y0, float x1, float y1, int thickness, int color) {
        float dx = x1 - x0, dy = y1 - y0;
        int length = Math.round((float) Math.sqrt(dx * dx + dy * dy));
        if (length == 0) return;
        g.pose().pushPose();
        g.pose().translate(x0, y0, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        g.fill(0, -thickness / 2, length, -thickness / 2 + thickness, color);
        g.pose().popPose();
    }

    /** Small triangle pointing down when open and right when closed */
    void chevron(int x, int y, boolean open, int color) {
        for (int i = 0; i < 3; i++) {
            if (open) g.fill(x + i, y + 1 + i, x + 5 - i, y + 2 + i, color);
            else g.fill(x + 1 + i, y + i, x + 2 + i, y + 5 - i, color);
        }
    }

    // Menus

    void openMenu(String key, int x, int y, int w, List<String> values, List<String> hints, String current,
                  Consumer<String> pick) {
        menu = new Menu(key, x, y, w, values, hints, current, pick);
        menuScroll = 0;
    }

    /** Context menu at the mouse */
    void popup(List<String> values, Consumer<String> pick) {
        openMenu("popup", mx, my - ROW, 60, values, Collections.nCopies(values.size(), ""), "", pick);
    }

    boolean menuOpen() {
        return menu != null;
    }

    void closeMenu() {
        menu = null;
    }

    void scrollMenu(double amount) {
        menuScroll -= (int) Math.signum(amount);
    }

    /** A box showing the current value and a chevron, opening the list of options */
    void dropdown(int x, int y, int w, String key, String current, List<String> values, List<String> hints,
                  Consumer<String> pick) {
        boolean open = menu != null && menu.key().equals(key);
        g.fill(x, y, x + w, y + ROW - 2, open || hover(x, y, w, ROW - 2) ? HOVER : BOX);
        text(fit(current, w - 16), x + 4, y + 3, TEXT);
        chevron(x + w - 10, y + 4, true, DIM);
        zone(x, y, w, ROW - 2, () -> openMenu(key, x, y, w, values, hints, current, pick));
    }

    private void drawMenu() {
        // Only the menu reacts while it is open
        zones.clear();
        int widest = menu.w();
        for (int i = 0; i < menu.values().size(); i++) {
            String hint = menu.hints().get(i);
            int needed = font.width(menu.values().get(i)) + (hint.isEmpty() ? 14 : font.width(hint) + 26);
            widest = Math.max(widest, needed);
        }
        int rows = Math.min(menu.values().size(), (viewHeight - 20) / ROW);
        menuScroll = Math.max(0, Math.min(menuScroll, menu.values().size() - rows));
        int x = Math.max(2, Math.min(menu.x(), viewWidth - widest - 2));
        int below = menu.y() + ROW - 1;
        int y = below + rows * ROW <= viewHeight ? below : Math.max(2, menu.y() - rows * ROW - 1);

        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x - 1, y - 1, x + widest + 1, y + rows * ROW + 1, ACCENT);
        g.fill(x, y, x + widest, y + rows * ROW, PANEL);
        for (int i = 0; i < rows; i++) {
            String value = menu.values().get(menuScroll + i), hint = menu.hints().get(menuScroll + i);
            int row = y + i * ROW;
            if (mx >= x && mx < x + widest && my >= row && my < row + ROW) g.fill(x, row, x + widest, row + ROW, HOVER);
            if (value.equals(menu.current())) g.fill(x, row, x + 2, row + ROW, ACCENT);
            text(value, x + 6, row + 4, TEXT);
            if (!hint.isEmpty()) text(hint, x + widest - font.width(hint) - 6, row + 4, DIM);
            Consumer<String> pick = menu.pick();
            zone(x, row, widest, ROW, () -> {
                menu = null;
                pick.accept(value);
            });
        }
        g.pose().popPose();
    }

    private void drawTooltip() {
        int w = font.width(tooltip) + 8;
        int x = Math.max(2, Math.min(mx - w - 8, viewWidth - w - 2)), y = Math.min(my + 8, viewHeight - 16);
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x - 1, y - 1, x + w + 1, y + 14, LINE);
        g.fill(x, y, x + w, y + 13, BACK);
        text(tooltip, x + 4, y + 3, TEXT);
        g.pose().popPose();
    }

    // Value editing

    void numberBox(int x, int y, int w, String key, double value, double step, DoubleConsumer apply) {
        boolean active = key.equals(editing);
        g.fill(x, y, x + w, y + ROW - 2, active || hover(x, y, w, ROW - 2) ? HOVER : BOX);
        text(fit(active ? input + "_" : format(value), w - 5), x + 4, y + 3, TEXT);
        double[] running = {value};
        zone(x, y, w, ROW - 2, () -> edit(key, format(value), typed -> {
            try {
                apply.accept(Double.parseDouble(typed.replace(',', '.')));
            } catch (NumberFormatException e) {
                onError.accept("Not a number: " + typed);
            }
        }), (dx, dy) -> {
            running[0] += dx * step * (shift ? 0.1 : 1);
            apply.accept(running[0]);
        }, null, null);
    }

    void textBox(int x, int y, int w, String key, String value, Consumer<String> apply) {
        boolean active = key.equals(editing);
        g.fill(x, y, x + w, y + ROW - 2, active ? HOVER : BOX);
        String shown = active ? input + "_" : value;
        // While typing the end of the text is what matters
        while (font.width(shown) > w - 6 && shown.length() > 1) {
            shown = active ? shown.substring(1) : shown.substring(0, shown.length() - 1);
        }
        text(shown, x + 4, y + 3, TEXT);
        zone(x, y, w, ROW - 2, () -> edit(key, value.endsWith("...") ? "" : value, apply));
    }

    static String format(double v) {
        if (Math.abs(v - Math.rint(v)) < 1e-6) return Long.toString(Math.round(v));
        return String.format(Locale.ROOT, "%.3f", v).replaceAll("0+$", "");
    }

    private void edit(String key, String value, Consumer<String> apply) {
        editing = key;
        input = value;
        submit = apply;
    }

    boolean editing() {
        return editing != null;
    }

    /** @return what is being typed in that box, {@code null} if it is not being edited */
    String typing(String key) {
        return key.equals(editing) ? input : null;
    }

    void finishEditing(boolean apply) {
        if (editing == null) return;
        editing = null;
        if (apply) submit.accept(input);
    }

    void type(String characters) {
        if (editing != null) input += characters;
    }

    void backspace() {
        if (!input.isEmpty()) input = input.substring(0, input.length() - 1);
    }
}
