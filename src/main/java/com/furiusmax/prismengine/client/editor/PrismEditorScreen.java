package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.client.PrismInstance;
import com.furiusmax.prismengine.client.PrismLibrary;
import com.furiusmax.prismengine.client.PrismManager;
import com.furiusmax.prismengine.core.CostEstimate;
import com.furiusmax.prismengine.core.EditorDocument;
import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.core.PrismDefinition.At;
import com.furiusmax.prismengine.core.PrismDefinition.Channel;
import com.furiusmax.prismengine.core.PrismParser;
import com.google.gson.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Effect editor: layer list, 3D viewport, inspector and timeline
 */
public final class PrismEditorScreen extends PrismScreenBase {
    /** Ticks simulated to rebuild the preview after a change */
    private static final int WARMUP = 100;

    private final Screen parent;
    private final PreviewViewport viewport = new PreviewViewport();
    private final InspectorPanel inspector = new InspectorPanel(this, ui);
    private final TimelinePanel timeline = new TimelinePanel(this, ui);
    private final ViewportOverlay overlay = new ViewportOverlay(this, ui, viewport);
    private final Set<Integer> hidden = new HashSet<>();
    private final ScenePanel scenePanel = new ScenePanel(ui);
    private final CurveWindow curves = new CurveWindow(this, ui);
    private final GradientWindow gradient = new GradientWindow(this, ui);
    private final CostPanel costPanel = new CostPanel(ui);
    /** Cost of the effect in the preview, worked out again whenever it is rebuilt */
    private CostEstimate cost;

    private EditorDocument document = EditorDocument.blank();
    private String name = "mymod:new_effect";
    private String savedText = document.text();
    private boolean confirmDiscard;

    private PrismInstance preview;
    private int selected, ticks;
    /** Layers edited together, empty while working on a single one */
    private final Set<Integer> group = new TreeSet<>();
    private boolean playing = true, moving, dirty;
    private long lastTick;

    // Layout, persisted between sessions
    private double leftWidth = 120, rightWidth = 200, bottomHeight = 130;
    private boolean layoutLoaded, viewportDrag;

    public PrismEditorScreen(Screen parent) {
        super("Prism Editor");
        this.parent = parent;
        scenePanel.changed = () -> dirty = true;
        refresh(0);
    }

    // State shared with the panels

    EditorDocument document() {
        return document;
    }

    int selected() {
        return selected;
    }

    Set<Integer> hidden() {
        return hidden;
    }

    boolean playing() {
        return playing;
    }

    void openCurves(String channel) {
        gradient.close();
        curves.show(channel);
    }

    void openGradient() {
        curves.close();
        gradient.show();
    }

    ScenePanel scenePanel() {
        return scenePanel;
    }

    void toggleFirstPerson() {
        viewport.firstPerson = !viewport.firstPerson;
        if (viewport.firstPerson) SceneSettings.visible = true;
        dirty = true;
    }

    boolean moving() {
        return moving;
    }

    /** @return seconds within the cycle shown by the preview */
    double time() {
        return (ticks % cycleTicks()) / 20.0;
    }

    int cycleTicks() {
        JsonElement duration = document.root().get("duration");
        return Math.max(1, Math.round((duration == null ? 1 : duration.getAsFloat()) * 20));
    }

    String layerType(int index) {
        JsonObject layer = document.layers().get(index).getAsJsonObject();
        return layer.has("type") ? layer.get("type").getAsString() : "sprites";
    }

    static int typeColor(String type) {
        return switch (type) {
            case "trail" -> 0xFF2EC4B6;
            case "beam" -> 0xFF4DA3FF;
            case "mesh" -> 0xFFE76F9B;
            case "scan" -> 0xFF8AE66E;
            case "sound" -> 0xFFE9D66B;
            case "shake" -> 0xFFC0785A;
            case "flash" -> 0xFFF5F5F5;
            case "light" -> 0xFFFFC04D;
            case "distort" -> 0xFFB58CFF;
            case "blade" -> 0xFFD0E8FF;
            case "ghost" -> 0xFF7C8CFF;
            case "fog" -> 0xFFA8B4C4;
            case "mark" -> 0xFF9C6B4A;
            case "camera" -> 0xFF5FD0C0;
            case "force" -> 0xFF9FE6FF;
            case "domain" -> 0xFF8A4DFF;
            case "screen" -> 0xFF4DE0B0;
            case "shatter" -> 0xFFBFE8FF;
            case "time" -> 0xFFC8A2FF;
            case "debris" -> 0xFF8C7A5B;
            case "creature" -> 0xFFFF6A3D;
            default -> 0xFFF4A259;
        };
    }

    Set<Integer> group() {
        return group;
    }

    boolean isSelected(int layer) {
        return group.isEmpty() ? selected == layer : group.contains(layer);
    }

    /** Adds or removes a layer from the set edited together */
    void toggleGroup(int layer) {
        if (group.isEmpty() && selected >= 0) group.add(selected);
        if (!group.remove(layer)) group.add(layer);
        if (group.size() <= 1) {
            int only = group.isEmpty() ? -1 : group.iterator().next();
            group.clear();
            select(only);
        } else {
            selected = group.iterator().next();
        }
    }

    void selectAll() {
        group.clear();
        if (document.layers().size() < 2) return;
        for (int i = 0; i < document.layers().size(); i++) group.add(i);
        selected = 0;
    }

    /** Scales the selected layers together, both their sizes and the distances between them */
    void scaleGroup(List<JsonObject> originals, double factor) {
        List<Integer> indices = new ArrayList<>(group);
        if (document.editLayers(indices, "scale", (i, json) -> Scaling.all(json, originals.get(indices.indexOf(i)), factor))) {
            dirty = true;
        }
    }

    void select(int layer) {
        if (!group.isEmpty()) {
            group.clear();
        } else if (selected == layer) {
            return;
        }
        selected = layer;
        inspector.selectionChanged();
    }

    void set(String path, JsonElement value) {
        boolean applied = path.equals("type") && selected >= 0
                ? document.setType(selected, value.getAsString()) : document.set(selected, path, value);
        if (applied) dirty = true;
    }

    void setRoot(String path, JsonElement value) {
        if (document.set(-1, path, value)) dirty = true;
    }

    void editLayer(int layer, String group, Consumer<JsonObject> edit) {
        if (document.editLayer(layer, group, edit)) dirty = true;
    }

    void toggleHidden(int layer) {
        if (!hidden.remove(layer)) hidden.add(layer);
        dirty = true;
    }

    // Transport

    void togglePlay() {
        playing = !playing;
    }

    void toggleMove() {
        moving = !moving;
        if (moving) playing = true;
        dirty = true;
    }

    void stop() {
        playing = false;
        refresh(0);
    }

    void step(int amount) {
        playing = false;
        refresh(Math.floorMod(ticks + amount, cycleTicks()));
    }

    void seek(double seconds) {
        playing = false;
        refresh(Math.max(0, Math.min(cycleTicks() - 1, (int) Math.round(seconds * 20))));
    }

    // Gizmo target: the selected layers, or the anchor offset for the effect

    private static double[] read(JsonObject target, String key) {
        JsonArray array = target == null ? null : target.getAsJsonArray(key);
        double[] out = new double[3];
        for (int i = 0; array != null && i < 3; i++) out[i] = array.get(i).getAsDouble();
        return out;
    }

    private static JsonArray write(double[] value) {
        JsonArray array = new JsonArray();
        for (double v : value) array.add(EditorDocument.number(Math.max(-64, Math.min(64, v))));
        return array;
    }

    /** @return the position moved by the gizmo, the center of the layers when several are selected */
    double[] position() {
        if (selected < 0) return read(document.root().getAsJsonObject("anchor"), "offset");
        if (group.isEmpty()) return read(document.layers().get(selected).getAsJsonObject(), "position");
        double[] center = new double[3];
        for (int i : group) {
            double[] p = read(document.layers().get(i).getAsJsonObject(), "position");
            for (int k = 0; k < 3; k++) center[k] += p[k] / group.size();
        }
        return center;
    }

    void setPosition(double[] value) {
        if (selected < 0) {
            set("anchor.offset", write(value));
        } else if (group.isEmpty()) {
            set("position", write(value));
        } else {
            double[] center = position();
            if (document.editLayers(group, "gizmo", (i, json) -> {
                double[] p = read(json, "position");
                for (int k = 0; k < 3; k++) p[k] += value[k] - center[k];
                json.add("position", write(p));
            })) dirty = true;
        }
    }

    /** @return where the gizmo sits in the preview world, {@code null} without a preview */
    double[] gizmoOrigin(float partial) {
        if (preview == null) return null;
        if (selected < 0) {
            var point = preview.renderPoint(At.ANCHOR, partial);
            return new double[] {point.x, point.y, point.z};
        }
        var layers = PrismParser.parse(document.root().toString()).layers();
        if (!group.isEmpty()) {
            double[] center = position();
            var base = preview.renderPoint(layers.get(selected).at(), partial);
            return new double[] {base.x + center[0], base.y + center[1], base.z + center[2]};
        }
        var layer = layers.get(selected);
        var point = preview.renderPoint(layer.at(), partial);
        float time = (float) time();
        return new double[] {point.x + layer.position()[0] + layer.value(Channel.X, time),
                point.y + layer.position()[1] + layer.value(Channel.Y, time),
                point.z + layer.position()[2] + layer.value(Channel.Z, time)};
    }

    // Preview

    private PrismDefinition definition() {
        JsonObject copy = document.root().deepCopy();
        JsonArray layers = copy.getAsJsonArray("layers");
        for (int i = layers.size() - 1; i >= 0; i--) if (hidden.contains(i)) layers.remove(i);
        return layers.isEmpty() ? null : PrismParser.parse(copy.toString());
    }

    /** Rebuilds the preview as it would look at the given tick of the cycle */
    private void refresh(int tick) {
        ticks = tick;
        dirty = false;
        PrismDefinition definition = definition();
        cost = definition == null ? null : CostEstimate.of(definition);
        if (definition == null) {
            preview = null;
            return;
        }
        int cycle = cycleTicks();
        int from = definition.loop() ? Math.floorMod(tick % cycle - WARMUP, cycle) : Math.max(0, tick - WARMUP);
        int steps = definition.loop() ? WARMUP : tick - from;
        preview = PrismInstance.preview(definition, moving, from / 20f);
        preview.dummy(SceneSettings.visible);
        PrismInstance instance = preview;
        viewport.anchor(instance, seconds -> {
            SceneRenderer.Pose pose = SceneRenderer.pose(instance, 1);
            return new SceneRenderer.Pose(pose.animation(), (float) seconds, pose.raise(), pose.left());
        });
        for (int i = 0; i <= steps; i++) {
            preview.mute(i < steps || !playing);
            preview.tick(PrismManager.MAX_SPRITES);
            // The last tick is left to the renderer, which interpolates it
            if (i < steps) preview.sampleTrails(false, 1);
        }
    }

    @Override
    public void tick() {
        lastTick = Util.getMillis();
        if (!playing || preview == null) return;
        ticks++;
        // Finished one shot effects start over so they can keep being edited
        if (!preview.tick(PrismManager.MAX_SPRITES)) refresh(0);
    }

    // Layout

    private void clampLayout() {
        leftWidth = Math.max(90, Math.min(leftWidth, viewWidth * 0.3));
        rightWidth = Math.max(150, Math.min(rightWidth, viewWidth - leftWidth - 80));
        bottomHeight = Math.max(60, Math.min(bottomHeight, viewHeight - TOP - 80));
    }

    @Override
    protected void init() {
        if (layoutLoaded) return;
        layoutLoaded = true;
        leftWidth = preference("left", 120);
        rightWidth = preference("right", 200);
        bottomHeight = preference("bottom", 130);
        costPanel.open = preference("cost", 0) > 0;
        for (String title : preferences().getProperty("sections", "").split(";")) {
            if (!title.isEmpty()) inspector.open.add(title);
        }
    }

    private void saveLayout() {
        preferences().setProperty("left", Double.toString(leftWidth));
        preferences().setProperty("right", Double.toString(rightWidth));
        preferences().setProperty("bottom", Double.toString(bottomHeight));
        preferences().setProperty("cost", costPanel.open ? "1" : "0");
        preferences().setProperty("sections", String.join(";", inspector.open));
        savePreferences();
    }

    // Drawing

    @Override
    void draw(GuiGraphics g, float partialTick, double zoom) {
        // Edits are gathered and the preview rebuilt once per frame
        if (dirty) refresh(ticks);
        clampLayout();
        g.fill(0, 0, viewWidth, viewHeight, BACK);

        int left = (int) leftWidth, right = (int) rightWidth, bottom = (int) bottomHeight;
        int w = viewWidth - left - right, h = viewHeight - TOP - bottom;
        float partial = playing ? Math.min(1, (Util.getMillis() - lastTick) / 50f) : 1;
        if (preview != null) preview.sampleTrails(false, partial);
        viewport.render(g, preview, partial, left, TOP, w, h, pixelScale());
        overlay.draw(left, TOP, w, h, partial, zoom);
        costPanel.draw(left + w, TOP, cost, preview == null ? 0 : preview.sprites());
        String message = document.error().isEmpty() ? status : document.error();
        if (message.isEmpty()) message = viewport.world.problem;
        ui.text(ui.fit(message, w - 10), left + 5, TOP + 5, document.error().isEmpty() ? DIM : ERROR);

        topBar();
        layerList(left, viewHeight - bottom);
        inspector.draw(viewWidth - right, TOP, right, viewHeight - bottom, zoom);
        timeline.draw(left, viewHeight - bottom, viewWidth, bottom, zoom);
        splitters(left, viewWidth - right, viewHeight - bottom);
        // Last, so they are on top of the panels
        curves.draw();
        gradient.draw();
    }

    private void topBar() {
        ui.g.fill(0, 0, viewWidth, TOP, PANEL);
        ui.g.fill(0, TOP - 1, viewWidth, TOP, LINE);
        // An empty effect or a copy of one of the included ones
        List<String> templates = new ArrayList<>(List.of("empty"));
        PrismLibrary.INSTANCE.ids().stream().filter(id -> id.getNamespace().equals("prismengine"))
                .map(ResourceLocation::getPath).sorted().forEach(templates::add);
        ui.dropdown(4, 4, 30, "new", "New", templates, Collections.nCopies(templates.size(), ""), this::create);
        List<String> ids = new ArrayList<>();
        PrismLibrary.INSTANCE.ids().forEach(id -> ids.add(id.toString()));
        ui.dropdown(37, 4, 46, "open", "Open", ids, Collections.nCopies(ids.size(), ""), this::open);
        ui.button(86, 4, 34, "Save", false, this::save);
        ui.button(123, 4, 34, "Undo", false, () -> history(true));
        ui.button(160, 4, 34, "Redo", false, () -> history(false));
        int nameWidth = Math.max(90, Math.min(180, viewWidth - 524));
        ui.textBox(200, 4, nameWidth, "name", name, value -> name = value);
        ui.button(204 + nameWidth, 4, 50, "Shaders", false, this::openShaders);
        ui.button(256 + nameWidth, 4, 50, "Abilities", false, () -> minecraft.setScreen(new AbilityEditorScreen(this)));
        ui.button(308 + nameWidth, 4, 56, "Animations", false,
                () -> minecraft.setScreen(new AnimationEditorScreen(this, null)));
        ui.button(366 + nameWidth, 4, 48, "Triggers", false, () -> minecraft.setScreen(new TriggerEditorScreen(this)));
        scaleButtons();
    }

    private void layerList(int w, int bottomEdge) {
        ui.g.fill(0, TOP, w, bottomEdge, PANEL);
        int y = TOP + 4;
        ui.button(4, y, w - 8, "Effect settings", selected < 0, () -> select(-1));
        JsonArray layers = document.layers();
        for (int i = 0; i < layers.size(); i++) {
            int index = i;
            y += ROW;
            ui.button(4, y, w - 8, (i + 1) + " " + layerType(i), isSelected(i), () -> {
                if (hasControlDown()) toggleGroup(index);
                else select(index);
            });
            ui.g.fill(6, y + 2, 8, y + ROW - 4, typeColor(layerType(i)));
        }
        if (layers.size() > 1) {
            y += ROW;
            ui.button(4, y, w - 8, "Select all", group.size() == layers.size(), this::selectAll);
        }
        y += ROW + 6;
        List<String> types = List.of("sprites", "trail", "beam", "mesh", "scan",
                "sound", "shake", "flash", "light", "distort", "blade", "ghost", "fog", "mark", "camera", "force", "domain", "debris", "creature", "screen", "shatter", "time");
        ui.dropdown(4, y, w - 8, "add", "+ Add layer", types,
                List.of("particles", "ribbon behind movement", "lightning or laser", "ring, sphere, cylinder", "wave over blocks, turn Scene on",
                        "plays when each clip starts", "camera shake, seen in game", "screen flash, seen in game",
                        "lights up blocks, turn Scene on", "bends what is behind", "sword slash, seen in game",
                        "afterimages, seen in game", "volumetric fog or smoke",
                        "burn, crack or circle on the ground", "zoom and hitstop, seen in game",
                        "wave that blows other effects away"), type -> {
                    if (document.addLayer(type)) select(document.layers().size() - 1);
                    dirty = true;
                });
        if (selected < 0) return;
        y += ROW + 2;
        if (group.isEmpty()) {
            ui.button(4, y, w - 8, "Duplicate layer", false, () -> {
                if (document.duplicateLayer(selected)) dirty = true;
            });
        }
        ui.button(4, y + ROW, w - 8, group.isEmpty() ? "Delete layer" : "Delete " + group.size(), false, this::deleteLayer);
        ui.button(4, y + ROW * 2, w - 8, "Copy (Ctrl+C)", false, this::copyLayers);
        ui.button(4, y + ROW * 3, w - 8, "Paste (Ctrl+V)", false, this::pasteLayers);
    }

    private void copyLayers() {
        if (selected < 0) return;
        List<Integer> indices = new ArrayList<>();
        if (group.isEmpty()) indices.add(selected);
        else indices.addAll(group);
        Collections.sort(indices);
        minecraft.keyboardHandler.setClipboard(document.copyLayers(indices));
        status = "Copied " + indices.size() + (indices.size() == 1 ? " layer" : " layers");
    }

    private void pasteLayers() {
        int before = document.layers().size();
        if (!document.pasteLayers(minecraft.keyboardHandler.getClipboard())) return;
        group.clear();
        if (document.layers().size() > before) select(before);
        dirty = true;
    }

    private void deleteLayer() {
        if (selected < 0) return;
        if (group.isEmpty() ? !document.removeLayer(selected) : !document.removeLayers(group)) return;
        group.clear();
        // Indices shift, per layer editor state no longer matches
        hidden.clear();
        timeline.reset();
        int next = Math.min(selected, document.layers().size() - 1);
        selected = -1;
        select(next);
        dirty = true;
    }

    /** Draggable borders between the panels and the viewport */
    private void splitters(int leftEdge, int rightEdge, int bottomEdge) {
        splitter(leftEdge - 2, TOP, 4, bottomEdge - TOP, (dx, dy) -> leftWidth += dx);
        splitter(rightEdge - 2, TOP, 4, bottomEdge - TOP, (dx, dy) -> rightWidth -= dx);
        splitter(0, bottomEdge - 2, viewWidth, 4, (dx, dy) -> bottomHeight -= dy);
    }

    private void splitter(int x, int y, int w, int h, Drag drag) {
        boolean active = ui.hover(x, y, w, h);
        if (w < h) ui.g.fill(x + 1, y, x + (active ? 3 : 2), y + h, active ? ACCENT : LINE);
        else ui.g.fill(x, y + 1, x + w, y + (active ? 3 : 2), active ? ACCENT : LINE);
        ui.zone(x, y, w, h, () -> {}, drag, null, null);
    }

    // Actions

    private void openShaders() {
        minecraft.setScreen(new ShaderEditorScreen(this));
    }

    /** Opens the graph used by a layer, or starts a new material for it */
    void editShader(String id) {
        ShaderEditorScreen shaders = new ShaderEditorScreen(this);
        minecraft.setScreen(shaders);
        if (id != null) shaders.open(id);
    }

    boolean unsaved() {
        return !document.text().equals(savedText);
    }

    /** Frees the preview when the screen is left without being closed */
    void release() {
        viewport.close();
    }

    /** @return whether unsaved work may be thrown away, asking once before doing so */
    private boolean mayDiscard() {
        if (document.text().equals(savedText) || confirmDiscard) return true;
        confirmDiscard = true;
        status = "Unsaved changes: repeat the action to discard them";
        return false;
    }

    private void create(String template) {
        if (!mayDiscard()) return;
        if (template.equals("empty")) {
            load(EditorDocument.blank(), "mymod:new_effect");
            return;
        }
        try {
            String text = PrismLibrary.INSTANCE.source(ResourceLocation.fromNamespaceAndPath("prismengine", template));
            load(new EditorDocument(text), "mymod:" + template);
        } catch (IllegalArgumentException e) {
            status = e.getMessage();
        }
    }

    private void open(String id) {
        if (!mayDiscard()) return;
        try {
            load(new EditorDocument(PrismLibrary.INSTANCE.source(ResourceLocation.parse(id))), id);
        } catch (IllegalArgumentException e) {
            status = e.getMessage();
        }
    }

    private void load(EditorDocument next, String nextName) {
        document = next;
        name = nextName;
        savedText = next.text();
        confirmDiscard = false;
        status = "";
        hidden.clear();
        group.clear();
        timeline.reset();
        selected = -1;
        select(0);
        refresh(0);
    }

    private void save() {
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id == null || !name.contains(":") || id.getPath().contains("..")) {
            status = "Invalid name, use modid:effect in lowercase";
            return;
        }
        Path file = minecraft.gameDirectory.toPath().resolve("prisms").resolve(id.getNamespace())
                .resolve(id.getPath() + ".prism");
        try {
            Files.createDirectories(file.getParent());
            String text = document.text();
            Files.writeString(file, text);
            savedText = text;
            confirmDiscard = false;
            status = "Saved to prisms/" + id.getNamespace() + "/" + id.getPath() + ".prism";
        } catch (IOException e) {
            status = "Could not save: " + e.getMessage();
        }
    }

    private void history(boolean undo) {
        if (undo) document.undo();
        else document.redo();
        hidden.clear();
        group.clear();
        timeline.reset();
        if (selected >= document.layers().size()) {
            selected = -1;
            select(document.layers().size() - 1);
        }
        dirty = true;
    }

    // Input

    private boolean inViewport(double x, double y) {
        return x >= leftWidth && x < viewWidth - rightWidth && y >= TOP && y < viewHeight - bottomHeight;
    }

    @Override
    boolean backgroundPressed(double x, double y) {
        viewportDrag = inViewport(x, y) && !curves.contains(x, y) && !gradient.contains(x, y);
        return viewportDrag;
    }

    @Override
    void backgroundDragged(double dx, double dy) {
        if (!viewportDrag) return;
        double pixels = pixelScale();
        if (pressedButton == 0) viewport.orbit(dx * pixels / 2, dy * pixels / 2);
        else viewport.pan(dx * pixels / 2, dy * pixels / 2);
    }

    @Override
    void commit() {
        document.commit();
    }

    @Override
    void wheel(double x, double y, double amount) {
        if (curves.contains(x, y) || gradient.contains(x, y) || scenePanel.wheel(x, y, amount)) return;
        if (inViewport(x, y)) viewport.zoom(amount);
        else if (y >= viewHeight - bottomHeight) timeline.wheel(x, amount, hasControlDown(), hasShiftDown());
        else if (x >= viewWidth - rightWidth) inspector.scroll(amount);
    }

    @Override
    boolean shortcut(int key) {
        FloatingWindow window = curves.isOpen() ? curves : gradient.isOpen() ? gradient : null;
        if (window != null && key == GLFW.GLFW_KEY_ESCAPE) {
            window.close();
            return true;
        }
        if (window != null && key == GLFW.GLFW_KEY_DELETE && window.delete()) return true;
        if (hasControlDown() && key == GLFW.GLFW_KEY_Z) history(true);
        else if (hasControlDown() && key == GLFW.GLFW_KEY_Y) history(false);
        else if (hasControlDown() && key == GLFW.GLFW_KEY_S) save();
        else if (hasControlDown() && key == GLFW.GLFW_KEY_A) selectAll();
        else if (hasControlDown() && key == GLFW.GLFW_KEY_C) copyLayers();
        else if (hasControlDown() && key == GLFW.GLFW_KEY_V) pasteLayers();
        else if (key == GLFW.GLFW_KEY_SPACE) togglePlay();
        else if (key == GLFW.GLFW_KEY_Q) overlay.tool = ViewportOverlay.Tool.VIEW;
        else if (key == GLFW.GLFW_KEY_W) overlay.tool = ViewportOverlay.Tool.MOVE;
        else if (key == GLFW.GLFW_KEY_R) overlay.tool = ViewportOverlay.Tool.SCALE;
        else if (key == GLFW.GLFW_KEY_F) viewport.reset();
        else return false;
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void onClose() {
        if (!mayDiscard()) return;
        saveLayout();
        savePreferences();
        viewport.close();
        minecraft.setScreen(parent);
    }
}
