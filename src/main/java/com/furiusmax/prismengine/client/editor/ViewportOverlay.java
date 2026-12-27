package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.core.EditorDocument;
import com.google.gson.*;
import java.util.ArrayList;
import java.util.List;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Tools drawn over the 3D view: camera presets and the move and scale gizmos
 */
final class ViewportOverlay {
    enum Tool { VIEW, MOVE, SCALE }

    private static final int[] AXIS_COLORS = {0xFFFF5C5C, 0xFF6BDB6B, 0xFF5C9DFF};
    private static final String[] AXIS_NAMES = {"X", "Y", "Z"};
    private static final int HANDLE = 52;

    private final PrismEditorScreen editor;
    private final EditorUi ui;
    private final PreviewViewport viewport;
    Tool tool = Tool.MOVE;
    private final ToolPalette palette;

    ViewportOverlay(PrismEditorScreen editor, EditorUi ui, PreviewViewport viewport) {
        this.editor = editor;
        this.ui = ui;
        this.viewport = viewport;
        palette = new ToolPalette(editor, ui, "tools.effect");
    }

    void draw(int x, int y, int width, int height, float partial, double guiZoom) {
        int first = ui.zones.size();
        ui.g.enableScissor((int) (x * guiZoom), (int) (y * guiZoom), (int) Math.ceil((x + width) * guiZoom),
                (int) Math.ceil((y + height) * guiZoom));
        double[] origin = editor.gizmoOrigin(partial);
        if (origin != null && tool != Tool.VIEW) {
            float[] center = viewport.project(origin[0], origin[1], origin[2]);
            if (center != null) {
                if (tool == Tool.MOVE) moveGizmo(origin, center);
                else scaleGizmo(center);
            }
        }
        ui.g.disableScissor();
        ui.clip(first, x, y, x + width, y + height);
        palette.draw(x, y, width, height, tools());
        editor.scenePanel().draw(x, y, width, height);
    }

    private List<ToolPalette.Item> tools() {
        ScenePanel scene = editor.scenePanel();
        return List.of(
                new ToolPalette.Item(Icons.VIEW, "Look around (Q)", tool == Tool.VIEW, () -> tool = Tool.VIEW),
                new ToolPalette.Item(Icons.MOVE, "Move (W)", tool == Tool.MOVE, () -> tool = Tool.MOVE),
                new ToolPalette.Item(Icons.SCALE, "Scale (R)", tool == Tool.SCALE, () -> tool = Tool.SCALE),
                ToolPalette.Item.gap(),
                new ToolPalette.Item(Icons.FRONT, "Front view", false, () -> viewport.view(0, 0)),
                new ToolPalette.Item(Icons.SIDE, "Side view", false, () -> viewport.view((float) (Math.PI / 2), 0)),
                new ToolPalette.Item(Icons.TOP, "Top view", false, () -> viewport.view(0, 1.5f)),
                new ToolPalette.Item(Icons.EYE_CAMERA, "First person", viewport.firstPerson, editor::toggleFirstPerson),
                new ToolPalette.Item(Icons.RESET, "Reset camera (F)", false, viewport::reset),
                ToolPalette.Item.gap(),
                new ToolPalette.Item(editor.playing() ? Icons.PAUSE : Icons.PLAY, "Play or pause (Space)", false,
                        editor::togglePlay),
                new ToolPalette.Item(Icons.SCENE, "Scene: player, entity, block, item, shader", scene.open, scene::toggle));
    }

    /** Arrows along the world axes plus a center handle moving in the screen plane */
    private void moveGizmo(double[] origin, float[] center) {
        for (int axis = 0; axis < 3; axis++) {
            float[] unit = viewport.project(origin[0] + (axis == 0 ? 1 : 0), origin[1] + (axis == 1 ? 1 : 0),
                    origin[2] + (axis == 2 ? 1 : 0));
            if (unit == null) continue;
            // Screen units covered by one block along this axis
            float dx = unit[0] - center[0], dy = unit[1] - center[1];
            float length = (float) Math.sqrt(dx * dx + dy * dy);
            if (length < 2) continue;
            float ex = center[0] + dx / length * HANDLE, ey = center[1] + dy / length * HANDLE;
            ui.line(center[0], center[1], ex, ey, 2, AXIS_COLORS[axis]);
            ui.g.fill((int) ex - 4, (int) ey - 4, (int) ex + 4, (int) ey + 4, AXIS_COLORS[axis]);
            ui.text(AXIS_NAMES[axis], (int) ex + 6, (int) ey - 4, AXIS_COLORS[axis]);

            int index = axis;
            double[] start = editor.position();
            double[] moved = {0};
            ui.zone((int) ex - 7, (int) ey - 7, 14, 14, () -> {}, (mx, my) -> {
                moved[0] += (mx * dx + my * dy) / (length * length);
                double[] next = start.clone();
                next[index] += moved[0];
                editor.setPosition(next);
            }, null, null);
        }
        ui.g.fill((int) center[0] - 4, (int) center[1] - 4, (int) center[0] + 4, (int) center[1] + 4, TEXT);
        float[] right = viewport.right(), up = viewport.up();
        float[] side = viewport.project(origin[0] + right[0], origin[1] + right[1], origin[2] + right[2]);
        if (side == null) return;
        double unitsPerBlock = Math.hypot(side[0] - center[0], side[1] - center[1]);
        double[] running = editor.position();
        ui.zone((int) center[0] - 6, (int) center[1] - 6, 12, 12, () -> {}, (mx, my) -> {
            for (int i = 0; i < 3; i++) running[i] += (right[i] * mx - up[i] * my) / unitsPerBlock;
            editor.setPosition(running);
        }, null, null);
    }

    /** A single handle, the format scales layers uniformly */
    private void scaleGizmo(float[] center) {
        int cx = (int) center[0], cy = (int) center[1];
        ui.line(cx, cy, cx + 36, cy - 36, 2, TEXT);
        ui.g.fill(cx + 31, cy - 41, cx + 41, cy - 31, ACCENT);
        ui.g.fill(cx - 3, cy - 3, cx + 3, cy + 3, TEXT);
        if (editor.selected() < 0) {
            ui.text("select a layer to scale", cx + 8, cy + 6, DIM);
            return;
        }
        if (!editor.group().isEmpty()) {
            List<JsonObject> originals = new ArrayList<>();
            for (int i : editor.group()) originals.add(editor.document().layers().get(i).getAsJsonObject().deepCopy());
            double[] total = {0};
            ui.zone(cx + 28, cy - 44, 16, 16, () -> {}, (mx, my) -> {
                total[0] += (mx - my) * 0.01;
                editor.scaleGroup(originals, Math.exp(total[0]));
            }, null, null);
            return;
        }
        JsonObject original = editor.document().layers().get(editor.selected()).getAsJsonObject().deepCopy();
        String type = editor.layerType(editor.selected());
        int layer = editor.selected();
        double[] amount = {0};
        ui.zone(cx + 28, cy - 44, 16, 16, () -> {}, (mx, my) -> {
            amount[0] += (mx - my) * 0.01;
            double factor = Math.exp(amount[0]);
            editor.editLayer(layer, "scale", json -> {
                switch (type) {
                    case "sprites" -> scale(json, original, "size", factor, 0.2, 0);
                    case "trail", "beam" -> scale(json, original, "width", factor, 0.15, 0);
                    default -> {
                        scale(json, original, "radius", factor, 1, 1);
                        scale(json, original, "width", factor, 0.15, 0);
                        double height = original.has("height") ? original.get("height").getAsDouble() : 2;
                        json.add("height", EditorDocument.number(Math.min(64, height * factor)));
                    }
                }
            });
        }, null, null);
    }

    private static void scale(JsonObject target, JsonObject original, String key, double factor, double first, double second) {
        JsonArray from = original.getAsJsonArray(key);
        JsonArray next = new JsonArray();
        next.add(EditorDocument.number((from == null ? first : from.get(0).getAsDouble()) * factor));
        next.add(EditorDocument.number((from == null ? second : from.get(1).getAsDouble()) * factor));
        target.add(key, next);
    }
}
