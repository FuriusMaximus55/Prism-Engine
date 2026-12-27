package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.client.PrismRenderer;
import com.furiusmax.prismengine.core.CostEstimate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Small meter in a corner of the viewport with what the effect being edited costs, opening into the details
 */
final class CostPanel {
    private static final int WIDTH = 172, LINE_HEIGHT = 10;

    private final EditorUi ui;
    boolean open;

    CostPanel(EditorUi ui) {
        this.ui = ui;
    }

    /**
     * @param right right edge of the viewport
     * @param top top edge of the viewport
     * @param cost estimate of the effect, {@code null} if it has nothing to show
     * @param sprites particles alive in the preview right now
     */
    void draw(int right, int top, CostEstimate cost, int sprites) {
        if (cost == null) return;
        int color = switch (cost.level()) {
            case LIGHT -> 0xFF8AE66E;
            case MEDIUM -> 0xFFF4C659;
            case HEAVY -> 0xFFF4685A;
        };
        String name = switch (cost.level()) {
            case LIGHT -> "light";
            case MEDIUM -> "medium";
            case HEAVY -> "heavy";
        };
        int x = right - WIDTH - 5, y = top + 17;
        ui.button(x, y, WIDTH, "Cost: " + name + " (" + cost.score() + ")  " + (open ? "-" : "+"), false,
                () -> open = !open);
        ui.g.fill(x + 3, y + 4, x + 8, y + 9, color);
        if (!open) return;

        List<String> lines = new ArrayList<>();
        lines.add("Particles: " + sprites + " now, " + cost.particles() + " peak");
        lines.add("Draw calls: " + PrismRenderer.previewDraws() + "   glow blurs: " + cost.glowPasses());
        lines.add("Overdraw: " + cost.fill() + " blocks\u00b2");
        lines.add("Fog: " + cost.fog() + "   screen: " + cost.screen() + "   lights: " + cost.lights());
        if (cost.reactions() > 0) lines.add("Reactions: up to " + cost.reactions() + " more effects");
        lines.add(String.format(Locale.ROOT, "Preview CPU: %.2f ms", PrismRenderer.previewMillis()));
        int details = lines.size();
        for (String tip : cost.tips()) wrap("! " + tip, lines);
        y += EditorUi.ROW - 1;
        ui.g.fill(x, y, x + WIDTH, y + lines.size() * LINE_HEIGHT + 6, 0xE01B1B22);
        for (int i = 0; i < lines.size(); i++) {
            ui.text(lines.get(i), x + 4, y + 4 + i * LINE_HEIGHT, i < details ? EditorUi.TEXT : color);
        }
    }

    private void wrap(String text, List<String> lines) {
        while (!text.isEmpty()) {
            String part = ui.fit(text, WIDTH - 8);
            int cut = part.length() == text.length() ? part.length() : part.lastIndexOf(' ');
            if (cut <= 0) cut = Math.max(1, part.length());
            lines.add(text.substring(0, cut));
            text = text.substring(cut).trim();
        }
    }
}
