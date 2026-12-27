package com.furiusmax.prismengine.client.editor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Common ground of the editors: their own UI scale, input routing to the zones and saved preferences
 * <p>
 * Every coordinate in an editor is in editor units rather than GUI units
 */
public abstract class PrismScreenBase extends Screen {
    static final int TOP = 22;
    /** A UI scale of 0 picks one from the window height */
    static int uiScale;
    private static Properties preferences;

    final EditorUi ui = new EditorUi();
    int viewWidth, viewHeight;
    String status = "";

    private Zone dragging, lastClicked;
    private long lastClickAt;
    private double dragged, mouseAtX, mouseAtY;
    int pressedButton;
    private boolean backgroundDrag;

    PrismScreenBase(String title) {
        super(Component.literal(title));
        ui.onError = message -> status = message;
    }

    double mouseX() {
        return mouseAtX;
    }

    double mouseY() {
        return mouseAtY;
    }

    boolean dragging() {
        return dragging != null;
    }

    // Hooks

    abstract void draw(GuiGraphics g, float partialTick, double zoom);

    /** A press that no widget claimed. Returning {@code true} keeps receiving the drag */
    abstract boolean backgroundPressed(double x, double y);

    abstract void backgroundDragged(double dx, double dy);

    abstract void wheel(double x, double y, double amount);

    abstract boolean shortcut(int key);

    /** The mouse button was let go, after any click has run */
    void released() {}

    /** Ends the undo step of the current drag */
    abstract void commit();

    // Scale

    /** @return screen pixels per editor unit */
    int pixelScale() {
        var window = minecraft.getWindow();
        int wanted = uiScale > 0 ? uiScale : Math.max(1, window.getHeight() / 420);
        // Never so large that the panels stop fitting
        return Math.max(1, Math.min(wanted, window.getWidth() / 560));
    }

    /** @return GUI units per editor unit */
    private double zoom() {
        return pixelScale() / minecraft.getWindow().getGuiScale();
    }

    void scaleButtons() {
        ui.text("UI " + pixelScale(), viewWidth - 92, 7, DIM);
        ui.button(viewWidth - 62, 4, 16, "-", false, () -> uiScale = Math.max(1, pixelScale() - 1));
        ui.button(viewWidth - 44, 4, 16, "+", false, () -> uiScale = Math.min(8, pixelScale() + 1));
        ui.button(viewWidth - 20, 4, 16, "X", false, this::onClose);
    }

    // Preferences, shared by the editors

    private Path preferencesFile() {
        return minecraft.gameDirectory.toPath().resolve("config").resolve("prismengine-editor.properties");
    }

    Properties preferences() {
        if (preferences != null) return preferences;
        preferences = new Properties();
        if (Files.exists(preferencesFile())) {
            try (var in = Files.newBufferedReader(preferencesFile())) {
                preferences.load(in);
                uiScale = Integer.parseInt(preferences.getProperty("scale", "0"));
            } catch (IOException | IllegalArgumentException e) {
                status = "Could not read the saved layout";
            }
        }
        return preferences;
    }

    double preference(String key, double def) {
        try {
            return Double.parseDouble(preferences().getProperty(key, Double.toString(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    void savePreferences() {
        preferences().setProperty("scale", Integer.toString(uiScale));
        try {
            Files.createDirectories(preferencesFile().getParent());
            try (var out = Files.newBufferedWriter(preferencesFile())) {
                preferences.store(out, "Prism Editor layout");
            }
        } catch (IOException e) {
            status = "Could not save the layout: " + e.getMessage();
        }
    }

    // Drawing

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        preferences();
        double zoom = zoom();
        viewWidth = (int) Math.ceil(width / zoom);
        viewHeight = (int) Math.ceil(height / zoom);
        ui.shift = hasShiftDown();
        ui.control = hasControlDown();
        ui.begin(g, font, (int) (mouseX / zoom), (int) (mouseY / zoom), viewWidth, viewHeight);
        g.pose().pushPose();
        g.pose().scale((float) zoom, (float) zoom, 1);
        draw(g, partialTick, zoom);
        ui.end(dragging != null);
        g.pose().popPose();
    }

    // Input

    private Zone zoneAt(double x, double y) {
        // The last zone drawn is the one on top
        for (int i = ui.zones.size() - 1; i >= 0; i--) {
            if (ui.zones.get(i).contains(x, y)) return ui.zones.get(i);
        }
        return null;
    }

    @Override
    public boolean mouseClicked(double screenX, double screenY, int button) {
        double x = screenX / zoom(), y = screenY / zoom();
        ui.finishEditing(true);
        commit();
        mouseAtX = x;
        mouseAtY = y;
        ui.mx = (int) x;
        ui.my = (int) y;
        dragged = 0;
        dragging = null;
        backgroundDrag = false;
        pressedButton = button;
        Zone zone = zoneAt(x, y);
        if (ui.menuOpen() && zone == null) {
            ui.closeMenu();
        } else if (button == 1 && zone != null && zone.context() != null) {
            ui.closeMenu();
            zone.context().run();
        } else if (button == 0 && zone != null) {
            dragging = zone;
        } else {
            backgroundDrag = !ui.menuOpen() && backgroundPressed(x, y);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double screenX, double screenY, int button, double screenDx, double screenDy) {
        double zoom = zoom(), dx = screenDx / zoom, dy = screenDy / zoom;
        mouseAtX = screenX / zoom;
        mouseAtY = screenY / zoom;
        if (dragging != null) {
            dragged += Math.abs(dx) + Math.abs(dy);
            if (dragging.drag() != null && dragged > 1) dragging.drag().move(dx, dy);
        } else if (backgroundDrag) {
            backgroundDragged(dx, dy);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double screenX, double screenY, int button) {
        mouseAtX = screenX / zoom();
        mouseAtY = screenY / zoom();
        // A press without movement is a click
        if (dragging != null && dragged <= 1) {
            long now = Util.getMillis();
            boolean twice = lastClicked != null && now - lastClickAt < 300 && dragging.twice() != null
                    && lastClicked.contains(mouseAtX, mouseAtY);
            if (twice) dragging.twice().run();
            else dragging.click().run();
            lastClicked = twice ? null : dragging;
            lastClickAt = now;
        }
        released();
        dragging = null;
        backgroundDrag = false;
        commit();
        return true;
    }

    @Override
    public boolean mouseScrolled(double screenX, double screenY, double horizontal, double vertical) {
        // Shift turns the wheel into horizontal scrolling on some systems
        double amount = vertical != 0 ? vertical : horizontal;
        if (ui.menuOpen()) ui.scrollMenu(amount);
        else wheel(screenX / zoom(), screenY / zoom(), amount);
        return true;
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        ui.type(String.valueOf(character));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (ui.menuOpen() && key == GLFW.GLFW_KEY_ESCAPE) {
            ui.closeMenu();
            return true;
        }
        if (ui.editing()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                ui.finishEditing(true);
                commit();
            } else if (key == GLFW.GLFW_KEY_ESCAPE) {
                ui.finishEditing(false);
            } else if (key == GLFW.GLFW_KEY_BACKSPACE) {
                ui.backspace();
            } else if (isPaste(key)) {
                ui.type(minecraft.keyboardHandler.getClipboard());
            }
            return true;
        }
        return shortcut(key) || super.keyPressed(key, scanCode, modifiers);
    }
}
