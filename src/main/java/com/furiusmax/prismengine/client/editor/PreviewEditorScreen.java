package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.client.PrismLibrary;
import com.furiusmax.prismengine.core.anim.JsonDocument;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Common ground of the ability and animation editors: the player on the scene, playback, a time ruler,
 * undo and saving
 */
abstract class PreviewEditorScreen extends PrismScreenBase {
    static final int TRANSPORT = 18, RULER = 12, LANE = 13;
    static final double SNAP = 0.05;

    final Screen parent;
    final PreviewViewport viewport = new PreviewViewport();
    final ScenePanel scenePanel = new ScenePanel(ui);
    double time;
    boolean playing;
    private boolean confirmDiscard;

    private final boolean sceneVisible = SceneSettings.visible;
    private final SceneSettings.Source sceneSource = SceneSettings.source;

    PreviewEditorScreen(String name, Screen parent) {
        super(name);
        this.parent = parent;
        SceneSettings.visible = true;
        SceneSettings.source = SceneSettings.Source.PLAYER;
        scenePanel.withSources = false;
        scenePanel.withAnimation = false;
        scenePanel.withShader = false;
        resetCamera();
    }

    void resetCamera() {
        viewport.reset();
        viewport.distance(3.6f);
    }

    // What each editor provides

    /** @return the file being edited */
    abstract JsonDocument document();

    abstract boolean unsaved();

    /** @return whether everything was written */
    abstract boolean save();

    /** @return the command that shows in game what was saved, without the slash */
    abstract String testCommand();

    /** @return seconds covered by the timeline */
    abstract double span();

    /** Moves the preview to a second */
    abstract void seek(double seconds);

    /** Moves the preview one tick forward while playing */
    abstract void advance(double seconds);

    /** Runs after the document changes */
    abstract void documentChanged();

    abstract void deleteSelected();

    // Editing

    void edit(String group, Consumer<JsonObject> change) {
        if (document().edit(group, change)) {
            status = "";
            confirmDiscard = false;
            documentChanged();
        } else if (!document().error().isEmpty()) {
            status = document().error();
        }
    }

    void history(boolean undo) {
        if (undo) document().undo();
        else document().redo();
        documentChanged();
    }

    /** @return whether unsaved work may be thrown away, asking once before doing so */
    boolean mayDiscard() {
        if (!unsaved() || confirmDiscard) return true;
        confirmDiscard = true;
        status = "Unsaved changes: repeat the action to discard them";
        return false;
    }

    void forgetWarning() {
        confirmDiscard = false;
    }

    /** @return the identifier typed as a name, {@code null} if it cannot be a file */
    ResourceLocation fileName(String name) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id == null || !name.contains(":") || id.getPath().contains("..")) {
            status = "Invalid name, use modid:name in lowercase";
            return null;
        }
        return id;
    }

    /** Saves, leaves the editors and runs it in game, which needs operator permission */
    private void test() {
        if (minecraft.player == null) {
            status = "Testing needs a world";
            return;
        }
        // Leaving drops whatever editor is behind this one
        for (Screen s = parent; s != null; s = s instanceof PreviewEditorScreen p ? p.parent : null) {
            if (s instanceof PreviewEditorScreen p && p.unsaved() || s instanceof PrismEditorScreen e && e.unsaved()) {
                status = "The editor behind this one has unsaved changes, save them first (Back)";
                return;
            }
        }
        if (!save()) return;
        // The folder is read every few calls, make sure the new files are in before the command arrives
        for (int i = 0; i < 10; i++) PrismLibrary.INSTANCE.pollFolder();
        String command = testCommand();
        for (Screen s = this; s != null; s = s instanceof PreviewEditorScreen p ? p.parent : null) {
            if (s instanceof PreviewEditorScreen p) p.leave();
            if (s instanceof PrismEditorScreen e) e.release();
        }
        minecraft.setScreen(null);
        minecraft.player.connection.sendCommand(command);
    }

    private void leave() {
        SceneSettings.visible = sceneVisible;
        SceneSettings.source = sceneSource;
        savePreferences();
        viewport.close();
    }

    @Override
    public void onClose() {
        if (!mayDiscard()) return;
        leave();
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    // Playback

    @Override
    public void tick() {
        if (!playing) return;
        if (time + 0.05 > span()) seek(0);
        else advance(time + 0.05);
    }

    void togglePlay() {
        playing = !playing;
        seek(playing && time >= span() - 0.01 ? 0 : time);
    }

    // Shared parts of the layout

    /**
     * The buttons of the top bar both editors have
     *
     * @return where the free room starts
     */
    int fileButtons(int x) {
        ui.button(x, 4, 34, "Save", false, this::save);
        ui.button(x + 37, 4, 30, "Test", false, this::test);
        if (ui.hover(x + 37, 4, 30, 13)) ui.tooltip = "Save and try it in the world";
        ui.button(x + 70, 4, 34, "Undo", false, () -> history(true));
        ui.button(x + 107, 4, 34, "Redo", false, () -> history(false));
        return x + 145;
    }

    void topBackground(String name) {
        ui.g.fill(0, 0, viewWidth, TOP, PANEL);
        ui.g.fill(0, TOP - 1, viewWidth, TOP, LINE);
        ui.text(name, 6, 7, ACCENT);
    }

    /** @return the horizontal position of a second on a timeline */
    int at(double seconds, int x0, int width) {
        return x0 + (int) (seconds / span() * width);
    }

    /** @return the second under the mouse, snapped */
    double mouseSecond(int x0, int width) {
        return Math.round(Math.max(0, (mouseX() - x0) / width * span()) / SNAP) * SNAP;
    }

    void scrub(int x0, int width) {
        playing = false;
        seek(mouseSecond(x0, width));
    }

    void ruler(int x0, int y, int width) {
        double span = span();
        ui.g.fill(x0, y, x0 + width, y + RULER - 1, BOX);
        double step = span > 6 ? 1 : span > 2.5 ? 0.5 : 0.25;
        for (double t = 0; t <= span + 1e-6; t += step) {
            int x = at(t, x0, width);
            ui.g.fill(x, y + 7, x + 1, y + RULER - 1, DIM);
            ui.text(EditorUi.format(t) + "s", x + 2, y + 2, DIM);
        }
        // Held down, the preview follows the mouse
        ui.zone(x0, y, width + 1, RULER, () -> scrub(x0, width), (dx, dy) -> scrub(x0, width), null, null);
    }

    void cursor(int x0, int width, int top, int bottom) {
        int x = at(time, x0, width);
        ui.g.fill(x, top, x + 1, bottom, 0xFFFF5C5C);
    }

    void pickRow(int x, int y, int w, String label, String key, String current, List<String> values,
                 Consumer<String> pick) {
        ui.text(label, x, y + 3, DIM);
        ui.dropdown(x + 56, y, w - 56, key, current, values, java.util.Collections.nCopies(values.size(), ""), pick);
    }

    @Override
    boolean shortcut(int key) {
        if (hasControlDown() && key == GLFW.GLFW_KEY_Z) history(true);
        else if (hasControlDown() && key == GLFW.GLFW_KEY_Y) history(false);
        else if (hasControlDown() && key == GLFW.GLFW_KEY_S) save();
        else if (key == GLFW.GLFW_KEY_SPACE) togglePlay();
        else if (key == GLFW.GLFW_KEY_DELETE) deleteSelected();
        else if (key == GLFW.GLFW_KEY_F) resetCamera();
        else return false;
        return true;
    }

    @Override
    void commit() {
        if (document() != null) document().commit();
    }
}
