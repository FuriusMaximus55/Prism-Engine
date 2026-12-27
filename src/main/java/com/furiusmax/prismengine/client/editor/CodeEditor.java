package com.furiusmax.prismengine.client.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Floating multi line editor for the code blocks
 */
final class CodeEditor {
    private static final int LINE_HEIGHT = 11, MAX_LENGTH = 4000;
    private static final String HELP = "Use a b c d, uv, Time, particleAge, particleRandom. Return a color.";

    private final PrismScreenBase screen;
    private final EditorUi ui;
    private final List<StringBuilder> lines = new ArrayList<>();
    private Consumer<String> apply;
    private Supplier<String> error;
    private int row, column, scroll, shift, visible = 10;

    CodeEditor(PrismScreenBase screen, EditorUi ui) {
        this.screen = screen;
        this.ui = ui;
    }

    boolean open() {
        return apply != null;
    }

    /**
     * @param text current code
     * @param apply receives the code whenever the user compiles it
     * @param error driver message of the applied code, {@code null} when it works
     */
    void show(String text, Consumer<String> apply, Supplier<String> error) {
        this.apply = apply;
        this.error = error;
        setText(text);
        row = column = scroll = shift = 0;
    }

    void close() {
        apply = null;
    }

    private void setText(String text) {
        lines.clear();
        for (String line : text.split("\n", -1)) lines.add(new StringBuilder(line));
    }

    private String text() {
        return String.join("\n", lines);
    }

    private void compile() {
        apply.accept(text());
    }

    void draw() {
        if (!open()) return;
        int width = Math.min(380, screen.viewWidth - 20), height = Math.min(250, screen.viewHeight - 20);
        int x = (screen.viewWidth - width) / 2, y = (screen.viewHeight - height) / 2;
        // Nothing underneath reacts while the editor is open
        ui.zones.clear();
        ui.g.pose().pushPose();
        ui.g.pose().translate(0, 0, 200);
        ui.g.fill(0, 0, screen.viewWidth, screen.viewHeight, 0xA0000000);
        ui.g.fill(x - 1, y - 1, x + width + 1, y + height + 1, ACCENT);
        ui.g.fill(x, y, x + width, y + height, PANEL);
        ui.zone(0, 0, screen.viewWidth, screen.viewHeight, () -> {});

        ui.text("Code block (GLSL)", x + 8, y + 7, ACCENT);
        ui.button(x + width - 200, y + 4, 62, "Apply", false, this::compile);
        ui.button(x + width - 134, y + 4, 42, "Copy", false,
                () -> Minecraft.getInstance().keyboardHandler.setClipboard(text()));
        ui.button(x + width - 89, y + 4, 42, "Paste", false, () -> {
            setText(clean(Minecraft.getInstance().keyboardHandler.getClipboard()));
            row = column = scroll = shift = 0;
        });
        ui.button(x + width - 44, y + 4, 40, "Close", false, this::close);
        ui.text(ui.fit(HELP, width - 16), x + 8, y + 21, DIM);

        int left = x + 6, top = y + 34, right = x + width - 6, bottom = y + height - 40;
        ui.g.fill(left, top, right, bottom, BACK);
        visible = Math.max(1, (bottom - top - 4) / LINE_HEIGHT);
        scroll = Math.max(0, Math.min(scroll, lines.size() - 1));
        // Long lines scroll sideways to keep the cursor in sight
        String current = lines.get(row).toString();
        shift = Math.min(shift, column);
        while (shift < column && ui.font.width(current.substring(shift, column)) > right - left - 30) shift++;
        for (int i = 0; i < visible && scroll + i < lines.size(); i++) {
            int line = scroll + i, ly = top + 3 + i * LINE_HEIGHT;
            String content = lines.get(line).toString();
            ui.text(Integer.toString(line + 1), left + 3, ly, DIM);
            String part = content.substring(Math.min(shift, content.length()));
            ui.text(ui.font.plainSubstrByWidth(part, right - left - 26), left + 22, ly, TEXT);
            if (line == row) {
                int cx = left + 22 + ui.font.width(content.substring(shift, column));
                if (cx < right - 2 && System.currentTimeMillis() % 1000 < 600) ui.g.fill(cx, ly - 1, cx + 1, ly + 9, TEXT);
            }
            ui.zone(left, ly - 1, right - left, LINE_HEIGHT, () -> place(line, (int) screen.mouseX() - left - 22));
        }

        String message = error.get();
        int my = bottom + 4;
        if (message == null) {
            ui.text("Ctrl+Enter applies the code", left, my, DIM);
        } else {
            // The first lines of the driver log point at the problem
            String[] parts = message.split("\n");
            for (int i = 0; i < Math.min(3, parts.length); i++) ui.text(ui.fit(parts[i], width - 16), left, my + i * 11, ERROR);
        }
        ui.g.pose().popPose();
    }

    private void place(int line, int pixel) {
        row = line;
        String content = lines.get(line).toString();
        int start = Math.min(shift, content.length());
        column = start + ui.font.plainSubstrByWidth(content.substring(start), Math.max(0, pixel)).length();
    }

    void wheel(double amount) {
        scroll = Math.max(0, Math.min(lines.size() - 1, scroll - (int) (amount * 3)));
    }

    private static String clean(String text) {
        String out = text.replace("\r", "").replace("\t", "  ");
        return out.length() > MAX_LENGTH ? out.substring(0, MAX_LENGTH) : out;
    }

    private void insert(String text) {
        if (text().length() + text.length() > MAX_LENGTH) return;
        String[] parts = text.split("\n", -1);
        StringBuilder line = lines.get(row);
        String tail = line.substring(column);
        line.setLength(column);
        line.append(parts[0]);
        for (int i = 1; i < parts.length; i++) lines.add(++row, new StringBuilder(parts[i]));
        column = lines.get(row).length();
        lines.get(row).append(tail);
        follow();
    }

    void type(char character) {
        if (character >= ' ') insert(String.valueOf(character));
    }

    private void follow() {
        if (row < scroll) scroll = row;
        if (row >= scroll + visible) scroll = row - visible + 1;
    }

    /** Handles every key while open */
    void key(int key, boolean control, boolean paste) {
        StringBuilder line = lines.get(row);
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return;
        }
        if (paste) {
            insert(clean(Minecraft.getInstance().keyboardHandler.getClipboard()));
        } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (control) compile();
            else insert("\n");
        } else if (key == GLFW.GLFW_KEY_TAB) {
            insert("  ");
        } else if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (column > 0) {
                line.deleteCharAt(--column);
            } else if (row > 0) {
                column = lines.get(row - 1).length();
                lines.get(row - 1).append(line);
                lines.remove(row--);
            }
        } else if (key == GLFW.GLFW_KEY_DELETE) {
            if (column < line.length()) line.deleteCharAt(column);
            else if (row + 1 < lines.size()) line.append(lines.remove(row + 1));
        } else if (key == GLFW.GLFW_KEY_LEFT) {
            if (column > 0) column--;
            else if (row > 0) column = lines.get(--row).length();
        } else if (key == GLFW.GLFW_KEY_RIGHT) {
            if (column < line.length()) column++;
            else if (row + 1 < lines.size()) {
                row++;
                column = 0;
            }
        } else if (key == GLFW.GLFW_KEY_UP && row > 0) {
            row--;
        } else if (key == GLFW.GLFW_KEY_DOWN && row + 1 < lines.size()) {
            row++;
        } else if (key == GLFW.GLFW_KEY_HOME) {
            column = 0;
        } else if (key == GLFW.GLFW_KEY_END) {
            column = lines.get(row).length();
        }
        column = Math.min(column, lines.get(row).length());
        follow();
    }
}
