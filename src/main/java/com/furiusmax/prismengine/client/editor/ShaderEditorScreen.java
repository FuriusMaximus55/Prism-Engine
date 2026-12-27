package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.client.PrismLibrary;
import com.furiusmax.prismengine.client.shader.PrismShaders;
import com.furiusmax.prismengine.client.shader.ScreenEffects;
import com.furiusmax.prismengine.client.shader.ShaderPrograms;
import com.furiusmax.prismengine.client.shader.UserTextures;
import com.furiusmax.prismengine.core.shader.*;
import com.furiusmax.prismengine.core.shader.NodeType.Input;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Node editor for shader graphs: library of blocks, canvas and live preview
 */
public final class ShaderEditorScreen extends PrismScreenBase {
    private static final int LIBRARY = 108, SIDE = 200;
    private static final int NODE = 132, HEADER = 13, THUMB = 48, INPUT = 13;
    private static final int WIRE = 0xFF9C8CFF, NODE_BACK = 0xFF23232D;

    /** Where a wire can be dropped, in editor units */
    private record Port(String node, String input, float x, float y) {}

    private final Screen parent;
    private final ShaderPreview preview = new ShaderPreview();
    private final ScenePanel scenePicker = new ScenePanel(ui);
    private final ColorPicker picker = new ColorPicker(this, ui);
    private final CodeEditor code = new CodeEditor(this, ui);
    private final CascadeMenu menu = new CascadeMenu(this, ui);
    private final Set<String> selection = new LinkedHashSet<>();
    /** Canvas position where a box selection started, {@code null} when none is being drawn */
    private float[] box;
    private final Set<String> closedCategories = new HashSet<>(List.of("Noise", "Movement", "Color", "Combine", "Screen", "Math"));
    /** Nodes showing their advanced inputs while in simple mode */
    private final Set<String> expanded = new HashSet<>();
    private boolean advanced, modeLoaded;
    private String search = "";
    private final List<Port> ports = new ArrayList<>();
    private final Map<String, float[]> outputs = new HashMap<>();

    private ShaderDocument document = ShaderDocument.blank(ShaderGraph.Kind.MATERIAL);
    private ShaderGraph graph = document.graph();
    private String name = "mymod:new_shader";
    private String savedText = document.text();
    private boolean confirmDiscard, needsFraming = true;

    private String selected;
    private float panX, panY, scale = 1;
    private int libraryScroll, libraryMax;
    private ShaderPreview.Mode mode = ShaderPreview.Mode.FLAT;

    // Wire being dragged: either from an output, or backwards from an unwired input
    private String wireFrom, wireTo, wireInput;
    private boolean panning, orbiting;

    public ShaderEditorScreen(Screen parent) {
        super("Prism Shader Editor");
        this.parent = parent;
    }

    // Document

    private void changed(boolean applied) {
        if (applied) graph = document.graph();
    }

    private boolean screenKind() {
        return graph.kind() == ShaderGraph.Kind.SCREEN;
    }

    void open(String id) {
        if (!mayDiscard()) return;
        String source = PrismLibrary.INSTANCE.shaderSource(ResourceLocation.parse(id));
        if (source == null) {
            status = "Not found: " + id;
            return;
        }
        load(new ShaderDocument(source), id);
    }

    private void load(ShaderDocument next, String nextName) {
        document = next;
        graph = next.graph();
        name = nextName;
        savedText = next.text();
        confirmDiscard = false;
        status = "";
        select(null);
        menu.close();
        mode = ShaderPreview.Mode.FLAT;
        needsFraming = true;
        picker.close();
        code.close();
        expanded.clear();
    }

    private boolean mayDiscard() {
        if (document.text().equals(savedText) || confirmDiscard) return true;
        confirmDiscard = true;
        status = "Unsaved changes: repeat the action to discard them";
        return false;
    }

    private void newShader(String choice) {
        if (!mayDiscard()) return;
        if (choice.equals("Empty material")) {
            load(ShaderDocument.blank(ShaderGraph.Kind.MATERIAL), "mymod:new_material");
        } else if (choice.equals("Empty screen effect")) {
            load(ShaderDocument.blank(ShaderGraph.Kind.SCREEN), "mymod:new_screen");
        } else {
            String source = PrismLibrary.INSTANCE.shaderSource(ResourceLocation.parse(choice));
            load(new ShaderDocument(source), "mymod:my_" + choice.substring(choice.indexOf(':') + 1));
            // A copy of a template counts as unsaved work only once it is touched
        }
    }

    private boolean save() {
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id == null || !name.contains(":") || id.getPath().contains("..")) {
            status = "Invalid name, use modid:shader in lowercase";
            return false;
        }
        Path file = Minecraft.getInstance().gameDirectory.toPath().resolve("prisms").resolve(id.getNamespace())
                .resolve(id.getPath() + ".prismshader");
        try {
            Files.createDirectories(file.getParent());
            String text = document.text();
            Files.writeString(file, text);
            PrismLibrary.INSTANCE.putShader(id, text);
            savedText = text;
            confirmDiscard = false;
            status = "Saved to prisms/" + id.getNamespace() + "/" + id.getPath() + ".prismshader";
            return true;
        } catch (IOException e) {
            status = "Could not save: " + e.getMessage();
            return false;
        }
    }

    private void history(boolean undo) {
        if (undo) document.undo();
        else document.redo();
        graph = document.graph();
        selection.retainAll(graph.nodes().keySet());
        if (selected != null && !graph.nodes().containsKey(selected)) selected = null;
        picker.close();
    }

    /** Selects one node, or nothing */
    private void select(String id) {
        selected = id;
        selection.clear();
        if (id != null) selection.add(id);
    }

    private void toggle(String id) {
        if (!selection.remove(id)) {
            selection.add(id);
            selected = id;
        } else if (id.equals(selected)) {
            selected = selection.isEmpty() ? null : selection.iterator().next();
        }
    }

    private void deleteSelection() {
        Set<String> ids = new LinkedHashSet<>(selection);
        if (ids.remove(graph.output())) status = "The result node cannot be deleted";
        if (ids.isEmpty()) return;
        changed(document.remove(ids));
        select(null);
        picker.close();
    }

    private void duplicate(String id) {
        String copy = document.duplicate(id);
        changed(copy != null);
        if (copy != null) select(copy);
    }

    private String add(String type, float x, float y) {
        String id = document.add(type, x, y);
        changed(id != null);
        if (id != null) select(id);
        return id;
    }

    // Groups

    private String freeGroupName() {
        Set<String> taken = new HashSet<>(SavedBlocks.names());
        taken.addAll(graph.groups().keySet());
        int n = 1;
        while (taken.contains("block_" + n)) n++;
        return "block_" + n;
    }

    private void group() {
        Set<String> ids = new LinkedHashSet<>(selection);
        ids.remove(graph.output());
        if (ids.isEmpty()) {
            status = "Select some blocks first (Ctrl+click or Shift+drag)";
            return;
        }
        String id = document.group(ids, freeGroupName());
        changed(id != null);
        if (id != null) {
            select(id);
            status = "";
        }
    }

    private void ungroup(String id) {
        changed(document.ungroup(id));
        select(null);
    }

    private static String groupName(ShaderGraph.Node node) {
        String type = node.type().id();
        return type.startsWith(ShaderGraph.GROUP) ? type.substring(ShaderGraph.GROUP.length()) : null;
    }

    private void keep(String name) {
        try {
            SavedBlocks.save(name, document.definition(name));
            status = "Saved to My blocks: " + name;
        } catch (IOException e) {
            status = "Could not save: " + e.getMessage();
        }
    }

    private String insertSaved(String name, float x, float y) {
        // A group of this shader wins over the saved one of the same name
        var definition = document.definition(name) != null ? document.definition(name) : SavedBlocks.load(name);
        if (definition == null) return null;
        String id = document.insertGroup(name, definition, x, y);
        changed(id != null);
        if (id != null) select(id);
        return id;
    }

    // Layout

    private int canvasLeft() {
        return LIBRARY;
    }

    private int canvasRight() {
        return viewWidth - SIDE;
    }

    private boolean inCanvas(double x, double y) {
        return x >= canvasLeft() && x < canvasRight() && y >= TOP && y < viewHeight;
    }

    private float toCanvasX(double x) {
        return (float) ((x - canvasLeft()) / scale - panX);
    }

    private float toCanvasY(double y) {
        return (float) ((y - TOP) / scale - panY);
    }

    /** Advanced inputs stay hidden in simple mode unless expanded, but never one that is changing the result */
    private List<Input> shown(ShaderGraph.Node node) {
        boolean all = advanced || expanded.contains(node.id());
        return node.type().inputs().stream().filter(i -> all || !i.advanced() || node.links().containsKey(i.name())
                || node.values().containsKey(i.name()) || node.choices().containsKey(i.name())).toList();
    }

    private int height(ShaderGraph.Node node) {
        return HEADER + THUMB + 4 + shown(node).size() * INPUT + 3;
    }

    private boolean listed(NodeType type) {
        return type.scope().allows(graph.kind()) && !type.category().equals("Output") && (advanced || !type.advanced());
    }

    /** Centers the graph in the canvas, zooming out until it fits */
    private void frame() {
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (ShaderGraph.Node node : graph.nodes().values()) {
            minX = Math.min(minX, node.x());
            minY = Math.min(minY, node.y());
            maxX = Math.max(maxX, node.x() + NODE);
            maxY = Math.max(maxY, node.y() + height(node));
        }
        float width = canvasRight() - canvasLeft(), height = viewHeight - TOP;
        scale = Math.max(0.35f, Math.min(1, Math.min((width - 30) / (maxX - minX), (height - 30) / (maxY - minY))));
        panX = width / scale / 2 - (minX + maxX) / 2;
        panY = height / scale / 2 - (minY + maxY) / 2;
        needsFraming = false;
    }

    // Drawing

    @Override
    void draw(GuiGraphics g, float partialTick, double zoom) {
        if (!modeLoaded) {
            modeLoaded = true;
            advanced = preferences().getProperty("shaderMode", "simple").equals("advanced");
        }
        g.flush();
        preview.captureGame();
        ShaderPrograms.override(ResourceLocation.parse(ShaderPreview.EDITING), document.text());
        if (needsFraming) frame();
        g.fill(0, 0, viewWidth, viewHeight, BACK);
        canvas(zoom);
        library(zoom);
        side(zoom);
        topBar();
        picker.draw();
        menu.draw();
        code.draw();
        scenePicker.draw(0, TOP, viewWidth - SIDE, viewHeight - TOP);
    }

    private void topBar() {
        ui.g.fill(0, 0, viewWidth, TOP, PANEL);
        ui.g.fill(0, TOP - 1, viewWidth, TOP, LINE);

        List<String> starts = new ArrayList<>(List.of("Empty material", "Empty screen effect"));
        List<String> hints = new ArrayList<>(List.of("for particles", "for the player view"));
        List<String> ids = new ArrayList<>(), kinds = new ArrayList<>();
        for (ResourceLocation id : PrismLibrary.INSTANCE.shaderIds()) {
            String kind = PrismLibrary.INSTANCE.shaderKind(id).name().toLowerCase(Locale.ROOT);
            ids.add(id.toString());
            kinds.add(kind);
            if (id.getNamespace().equals("prismengine")) {
                starts.add(id.toString());
                hints.add(kind + " template");
            }
        }
        ui.dropdown(4, 4, 42, "new", "New", starts, hints, this::newShader);
        ui.dropdown(49, 4, 46, "open", "Open", ids, kinds, this::open);
        ui.button(98, 4, 34, "Save", false, this::save);
        ui.button(135, 4, 34, "Undo", false, () -> history(true));
        ui.button(172, 4, 34, "Redo", false, () -> history(false));
        int nameWidth = Math.max(90, Math.min(180, viewWidth - 370));
        ui.textBox(212, 4, nameWidth, "name", name, value -> name = value);
        ui.button(216 + nameWidth, 4, 52, "Effects", false, this::effects);
        scaleButtons();
    }

    private void effects() {
        ResourceLocation editing = ResourceLocation.parse(ShaderPreview.EDITING);
        ShaderPrograms.override(editing, null);
        preview.close();
        minecraft.setScreen(parent instanceof PrismEditorScreen ? parent : new PrismEditorScreen(parent));
    }

    private void setMode(boolean value) {
        advanced = value;
        preferences().setProperty("shaderMode", value ? "advanced" : "simple");
        libraryScroll = 0;
    }

    private void library(double zoom) {
        ui.g.fill(0, TOP, LIBRARY, viewHeight, PANEL);
        ui.button(4, TOP + 4, 42, "Simple", !advanced, () -> setMode(false));
        ui.button(48, TOP + 4, LIBRARY - 52, "Advanced", advanced, () -> setMode(true));
        ui.textBox(5, TOP + 20, LIBRARY - 10, "search", search.isEmpty() ? "search..." : search, value -> {
            search = value.equals("search...") ? "" : value.replace("search...", "").strip();
            libraryScroll = 0;
        });

        int top = TOP + 37;
        ui.g.enableScissor(0, (int) (top * zoom), (int) Math.ceil(LIBRARY * zoom), (int) Math.ceil(viewHeight * zoom));
        int first = ui.zones.size();
        int y = top - libraryScroll;
        String wanted = search.toLowerCase(Locale.ROOT);
        Map<String, List<NodeType>> categories = new LinkedHashMap<>();
        for (NodeType type : NodeTypes.all()) {
            String text = (type.title() + " " + type.help() + " " + type.category()).toLowerCase(Locale.ROOT);
            if (listed(type) && text.contains(wanted)) {
                categories.computeIfAbsent(type.category(), c -> new ArrayList<>()).add(type);
            }
        }
        // Saved groups are listed as one more category
        for (String saved : SavedBlocks.names()) {
            if (!saved.contains(wanted)) continue;
            categories.computeIfAbsent("My blocks", c -> new ArrayList<>()).add(new NodeType(ShaderGraph.GROUP + saved,
                    saved, "My blocks", "Your own block", NodeType.Scope.ANY, List.of(), ""));
        }
        for (var entry : categories.entrySet()) {
            String title = entry.getKey();
            // While searching every match is visible
            boolean open = !wanted.isEmpty() || !closedCategories.contains(title);
            ui.chevron(6, y + 4, open, ACCENT);
            ui.text(title, 15, y + 3, ACCENT);
            ui.zone(2, y, LIBRARY - 4, INPUT, () -> {
                if (!closedCategories.remove(title)) closedCategories.add(title);
            });
            y += INPUT + 1;
            if (!open) continue;
            for (NodeType type : entry.getValue()) {
                if (ui.hover(6, y, LIBRARY - 10, INPUT - 1) && my(y, top)) ui.tooltip = type.help();
                ui.button(6, y, LIBRARY - 12, type.title(), false, () -> {
                    float cx = toCanvasX((canvasLeft() + canvasRight()) / 2.0) - NODE / 2f;
                    float cy = toCanvasY((TOP + viewHeight) / 2.0) - 40;
                    float ox = cx + (graph.nodes().size() % 5) * 8, oy = cy + (graph.nodes().size() % 5) * 8;
                    if (type.id().startsWith(ShaderGraph.GROUP)) insertSaved(type.title(), ox, oy);
                    else add(type.id(), ox, oy);
                });
                y += INPUT;
            }
        }
        ui.g.disableScissor();
        ui.clip(first, 0, top, LIBRARY, viewHeight);
        libraryMax = Math.max(0, y + libraryScroll - viewHeight + 4);
        libraryScroll = Math.min(libraryScroll, libraryMax);
    }

    /** Scrolled away entries must not show their tooltip */
    private boolean my(int y, int top) {
        return ui.my >= top && y + INPUT > top;
    }

    private void side(double zoom) {
        int x = viewWidth - SIDE;
        ui.g.fill(x, TOP, viewWidth, viewHeight, PANEL);
        int left = x + 6, width = SIDE - 12, y = TOP + 6;
        ui.text(screenKind() ? "Screen effect" : "Particle material", left, y, ACCENT);
        y += 13;

        int height = screenKind() ? width * 9 / 16 : width;
        int pixels = pixelScale();
        if (screenKind() || mode == ShaderPreview.Mode.FLAT) {
            preview.node(ui.g, graph, graph.output(), left, y, width, height, width * pixels, height * pixels);
        } else {
            preview.effect(ui.g, mode, left, y, width, height, pixels);
        }
        y += height + 5;

        if (screenKind()) {
            ResourceLocation id = ResourceLocation.tryParse(name);
            boolean active = id != null && id.equals(ScreenEffects.active());
            ui.button(left, y, width, active ? "Remove from game" : "Apply in game", active, () -> {
                if (active) ScreenEffects.clear();
                else if (save()) ScreenEffects.set(id);
            });
            y += INPUT + 4;
        } else {
            ShaderPreview.Mode[] modes = ShaderPreview.Mode.values();
            String[] names = {"Flat", "Particles", "Ring", "Sphere", "Beam", "Block", "Item", "Entity", "Player"};
            int[] widths = {32, 56, 30, 40, 30, 36, 30, 40, 40};
            int bx = left - 1;
            for (int i = 0; i < modes.length; i++) {
                ShaderPreview.Mode value = modes[i];
                if (value == ShaderPreview.Mode.BLOCK) {
                    bx = left - 1;
                    y += ROW;
                }
                ui.button(bx, y, widths[i], names[i], mode == value, () -> mode = value);
                bx += widths[i] + 1;
            }
            y += ROW;
            SceneSettings.Source subject = mode.subject();
            if (subject != null && subject != SceneSettings.Source.PLAYER) {
                ResourceLocation shown = switch (subject) {
                    case BLOCK -> SceneSettings.block;
                    case ITEM -> SceneSettings.item;
                    default -> SceneSettings.entity;
                };
                ui.button(left, y, width, "Change: " + shown.getPath(), false, () -> scenePicker.choose(subject));
                y += ROW;
            }
            ui.text("layer color", left, y + 2, DIM);
            int[] tints = {0xFFFFFF, 0x46C8FF, 0xFF7A00, 0x8B5CF6, 0x4CD964, 0xFF3B30};
            for (int i = 0; i < tints.length; i++) {
                int color = tints[i], sx = left + 72 + i * 16;
                ui.g.fill(sx, y, sx + 13, y + 13, preview.tint == color ? 0xFFFFFFFF : LINE);
                ui.g.fill(sx + 1, y + 1, sx + 12, y + 12, 0xFF000000 | color);
                ui.zone(sx, y, 13, 13, () -> preview.tint(color));
            }
            y += 18;
            y = useOn(left, y, width);
        }

        ui.g.fill(left, y, left + width, y + 1, LINE);
        y += 5;
        ShaderGraph.Node node = selected == null ? null : graph.nodes().get(selected);
        String group = node == null ? null : groupName(node);
        if (group != null) {
            ui.textBox(left, y, width, "group." + group, group, value -> {
                if (!value.equals(group)) changed(document.renameGroup(group, value));
            });
            y += INPUT + 3;
            ui.button(left, y, width / 2 - 2, "Save block", false, () -> keep(group));
            ui.button(left + width / 2 + 2, y, width / 2 - 2, "Ungroup", false, () -> ungroup(node.id()));
            y += INPUT + 5;
        }
        List<String> help = node != null
                ? List.of(node.type().title(), node.type().help(), "Delete removes it, Ctrl+D copies, Ctrl+G groups")
                : List.of("How it works", "1. Click a block on the left", "2. Drag from its dot to another",
                        "3. Drop a wire on empty space", "   to get suggestions", "Right click: add menu",
                        "Shift+drag: select several", "+ on a block shows more settings",
                        screenKind() ? "Apply in game to see it live" : "Pick it as material of a layer");
        for (String line : help) {
            // Wrap to the width of the panel
            String rest = line;
            while (!rest.isEmpty() && y < viewHeight - 22) {
                String part = ui.fit(rest, width);
                if (part.length() < rest.length() && part.lastIndexOf(' ') > 0) part = part.substring(0, part.lastIndexOf(' '));
                if (part.isEmpty()) break;
                ui.text(part, left, y, DIM);
                rest = rest.substring(part.length()).stripLeading();
                y += 11;
            }
        }
        if (!status.isEmpty()) ui.text(ui.fit(status, width), left, viewHeight - 12, ERROR);
        if (!document.error().isEmpty()) ui.text(ui.fit(document.error(), width), left, viewHeight - 22, ERROR);
    }

    /** Puts the material on things of the world being looked at */
    private int useOn(int left, int y, int width) {
        ui.text("use on", left, y + 3, DIM);
        String[] names = {"Item", "Block", "Mob", "Me", "Off"};
        int[] widths = {30, 34, 28, 24, 24};
        int bx = left + 40;
        for (int i = 0; i < names.length; i++) {
            String target = names[i];
            ui.button(bx, y, widths[i], target, false, () -> bind(target));
            bx += widths[i] + 2;
        }
        return y + INPUT + 4;
    }

    private void bind(String target) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            status = "Join a world to put materials on things";
            return;
        }
        if (target.equals("Off")) {
            ResourceLocation id = ResourceLocation.tryParse(name);
            if (id != null) PrismShaders.unbindShader(id);
            status = "Removed from everything";
            return;
        }
        if (!save()) return;
        ResourceLocation shader = ResourceLocation.parse(name);
        switch (target) {
            case "Item" -> {
                var stack = mc.player.getMainHandItem();
                if (stack.isEmpty()) status = "Hold an item first";
                else bindType(PrismShaders.Target.ITEM, BuiltInRegistries.ITEM.getKey(stack.getItem()), shader);
            }
            case "Block" -> {
                if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                    var block = mc.level.getBlockState(hit.getBlockPos()).getBlock();
                    bindType(PrismShaders.Target.BLOCK, BuiltInRegistries.BLOCK.getKey(block), shader);
                } else {
                    status = "Look at a block before opening the editor";
                }
            }
            case "Mob" -> {
                if (mc.crosshairPickEntity == null) status = "Look at a mob before opening the editor";
                else bindType(PrismShaders.Target.ENTITY,
                        BuiltInRegistries.ENTITY_TYPE.getKey(mc.crosshairPickEntity.getType()), shader);
            }
            default -> {
                PrismShaders.bind(mc.player, shader);
                status = "Applied to you (press F5 to see it)";
            }
        }
    }

    private void bindType(PrismShaders.Target target, ResourceLocation id, ResourceLocation shader) {
        PrismShaders.bind(target, id, shader);
        status = "Applied to every " + id.getPath();
    }

    /** Position of the output dot of a node, in canvas units */
    private static float[] outputDot(ShaderGraph.Node node) {
        return new float[] {node.x() + NODE, node.y() + 7};
    }

    private static float[] inputDot(ShaderGraph.Node node, int index) {
        return new float[] {node.x(), node.y() + HEADER + THUMB + 4 + index * INPUT + 5};
    }

    private void canvas(double zoom) {
        int left = canvasLeft(), right = canvasRight();
        ui.g.enableScissor((int) (left * zoom), (int) (TOP * zoom), (int) Math.ceil(right * zoom),
                (int) Math.ceil(viewHeight * zoom));
        // Dotted grid following the pan
        float step = 24 * scale;
        for (float x = left + (panX * scale) % step; x < right; x += step) {
            for (float y = TOP + (panY * scale) % step; y < viewHeight; y += step) {
                ui.g.fill((int) x, (int) y, (int) x + 1, (int) y + 1, LINE);
            }
        }

        ports.clear();
        outputs.clear();
        int first = ui.zones.size();
        int mouseX = ui.mx, mouseY = ui.my;
        // Widgets are laid out in canvas units, their zones are converted afterwards
        ui.mx = inCanvas(mouseX, mouseY) && !picker.contains(mouseX, mouseY) ? Math.round(toCanvasX(mouseX)) : -100000;
        ui.my = Math.round(toCanvasY(mouseY));
        ui.g.pose().pushPose();
        ui.g.pose().translate(left + panX * scale, TOP + panY * scale, 0);
        ui.g.pose().scale(scale, scale, 1);

        for (ShaderGraph.Node node : graph.nodes().values()) {
            List<Input> inputs = shown(node);
            for (int i = 0; i < inputs.size(); i++) {
                String source = node.links().get(inputs.get(i).name());
                if (source == null) continue;
                float[] from = outputDot(graph.nodes().get(source)), to = inputDot(node, i);
                wire(from[0], from[1], to[0], to[1], selection.contains(source) || selection.contains(node.id()));
            }
        }
        for (ShaderGraph.Node node : graph.nodes().values()) node(node, zoom);

        ui.g.pose().popPose();
        ui.mx = mouseX;
        ui.my = mouseY;
        for (int i = first; i < ui.zones.size(); i++) {
            Zone z = ui.zones.get(i);
            ui.zones.set(i, new Zone(Math.round(left + (z.x() + panX) * scale), Math.round(TOP + (z.y() + panY) * scale),
                    Math.round(z.w() * scale), Math.round(z.h() * scale), z.click(), z.drag(), z.context(), z.twice()));
        }
        ui.clip(first, left, TOP, right, viewHeight);

        // The wire being dragged follows the mouse
        float[] anchor = wireFrom != null ? outputs.get(wireFrom) : null;
        if (wireTo != null) {
            for (Port port : ports) {
                if (port.node().equals(wireTo) && port.input().equals(wireInput)) anchor = new float[] {port.x(), port.y()};
            }
        }
        if (anchor != null) ui.line(anchor[0], anchor[1], (float) mouseX(), (float) mouseY(), 2, 0xFFFFFFFF);
        if (box != null) {
            int x0 = Math.round(left + (box[0] + panX) * scale), y0 = Math.round(TOP + (box[1] + panY) * scale);
            int x1 = (int) mouseX(), y1 = (int) mouseY();
            ui.g.fill(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1), Math.max(y0, y1), 0x336C5CE7);
        }
        ui.g.disableScissor();
    }

    private void wire(float x0, float y0, float x1, float y1, boolean bright) {
        float bend = Math.max(20, Math.abs(x1 - x0) * 0.4f);
        float px = x0, py = y0;
        for (int i = 1; i <= 16; i++) {
            float t = i / 16f, u = 1 - t;
            float x = u * u * u * x0 + 3 * u * u * t * (x0 + bend) + 3 * u * t * t * (x1 - bend) + t * t * t * x1;
            float y = u * u * u * y0 + 3 * u * u * t * y0 + 3 * u * t * t * y1 + t * t * t * y1;
            ui.line(px, py, x, y, 2, bright ? 0xFFFFFFFF : WIRE);
            px = x;
            py = y;
        }
    }

    private void dot(float x, float y, boolean wired) {
        int cx = Math.round(x), cy = Math.round(y);
        ui.g.fill(cx - 3, cy - 3, cx + 3, cy + 3, wired ? WIRE : DIM);
        ui.g.fill(cx - 1, cy - 1, cx + 1, cy + 1, wired ? TEXT : BACK);
    }

    private void node(ShaderGraph.Node node, double zoom) {
        NodeType type = node.type();
        String id = node.id();
        int x = Math.round(node.x()), y = Math.round(node.y()), h = height(node);
        boolean result = id.equals(graph.output());

        if (selection.contains(id)) ui.g.fill(x - 1, y - 1, x + NODE + 1, y + h + 1, ACCENT);
        ui.g.fill(x, y, x + NODE, y + h, NODE_BACK);
        ui.g.fill(x, y, x + NODE, y + HEADER, result ? ACCENT : HOVER);
        ui.text(ui.fit(type.title(), NODE - 12), x + 5, y + 3, TEXT);

        // Dragging anywhere that is not a widget moves the node
        Map<String, float[]> moving = new HashMap<>();
        ui.zone(x, y, NODE, h, () -> {
            if (ui.control || ui.shift) toggle(id);
            else select(id);
        }, (dx, dy) -> {
            if (!selection.contains(id)) select(id);
            // Every selected node follows the one being dragged
            if (moving.isEmpty()) {
                for (String other : selection) {
                    var n = graph.nodes().get(other);
                    moving.put(other, new float[] {n.x(), n.y()});
                }
            }
            moving.values().forEach(p -> {
                p[0] += (float) dx / scale;
                p[1] += (float) dy / scale;
            });
            changed(document.move(moving));
        }, () -> nodeMenu(id), null);

        int thumb = screenKind() ? THUMB * 16 / 9 : THUMB;
        int resolution = Math.max(32, Math.round(THUMB * scale * pixelScale()));
        preview.node(ui.g, graph, id, x + (NODE - thumb) / 2, y + HEADER + 2, thumb, THUMB,
                resolution * thumb / THUMB, resolution);

        int row = y + HEADER + THUMB + 4;
        List<Input> inputs = shown(node);
        for (int i = 0; i < inputs.size(); i++, row += INPUT) input(node, inputs.get(i), i, x, row);

        // Switch between the simple and the full version of this block
        if (!advanced && type.inputs().stream().anyMatch(Input::advanced)) {
            boolean open = expanded.contains(id);
            int bx = x + NODE - (result ? 14 : 24);
            ui.text(open ? "-" : "+", bx + 2, y + 3, TEXT);
            ui.zone(bx - 2, y, 12, HEADER, () -> {
                if (!expanded.remove(id)) expanded.add(id);
            });
        }

        if (result) return;
        float[] dot = outputDot(node);
        dot(dot[0], dot[1], graph.nodes().values().stream().anyMatch(other -> other.links().containsValue(id)));
        outputs.put(id, new float[] {canvasLeft() + (dot[0] + panX) * scale, TOP + (dot[1] + panY) * scale});
        ui.zone(x + NODE - 8, y, 16, HEADER, () -> select(id), (dx, dy) -> {
            wireFrom = id;
        }, null, null);
    }

    private void input(ShaderGraph.Node node, Input input, int index, int x, int y) {
        String id = node.id(), key = id + "." + input.name();
        String source = node.links().get(input.name());
        int box = x + 70, width = NODE - 74;
        ui.text(ui.fit(input.label(), 62), x + 7, y + 2, DIM);

        if (input.linkable()) {
            float[] dot = inputDot(node, index);
            dot(dot[0], dot[1], source != null);
            float px = canvasLeft() + (dot[0] + panX) * scale, py = TOP + (dot[1] + panY) * scale;
            ports.add(new Port(id, input.name(), px, py));
            ui.zone(x - 7, y - 1, 14, INPUT, () -> select(id), (dx, dy) -> {
                String current = graph.nodes().get(id).links().get(input.name());
                if (wireFrom != null || wireTo != null) return;
                if (current != null) {
                    // Picks the wire up from its source
                    changed(document.unlink(id, input.name()));
                    wireFrom = current;
                } else {
                    wireTo = id;
                    wireInput = input.name();
                }
            }, () -> changed(document.unlink(id, input.name())), null);
        }
        if (source != null) {
            ui.text(ui.fit(graph.nodes().get(source).type().title(), width), box, y + 2, WIRE);
            return;
        }
        switch (input.type()) {
            case NUMBER -> {
                double value = node.value(input)[0], range = input.max() - input.min();
                ui.numberBox(box, y, width, key, value, range / 120, v -> changed(document.setNumber(id, input.name(),
                        Math.max(input.min(), Math.min(input.max(), v)))));
                int filled = (int) (width * Math.max(0, Math.min(1, (value - input.min()) / range)));
                ui.g.fill(box, y + INPUT - 2, box + filled, y + INPUT - 1, WIRE);
            }
            case COLOR -> {
                float[] c = node.value(input);
                int rgb = Math.round(c[0] * 255) << 16 | Math.round(c[1] * 255) << 8 | Math.round(c[2] * 255);
                ui.g.fill(box, y, box + width, y + INPUT - 2, LINE);
                ui.g.fill(box + 1, y + 1, box + width - 1, y + INPUT - 3, 0xFF000000 | rgb);
                ui.zone(box, y, width, INPUT - 2, () -> {
                    select(id);
                    picker.show((int) mouseX() + 10, (int) mouseY() - 20, rgb,
                            hex -> changed(document.setText(id, input.name(), hex)));
                });
            }
            case CHOICE, TEXTURE -> {
                String current = node.choice(input);
                ui.button(box, y, width, current.substring(current.indexOf(':') + 1), false, () -> {
                    select(id);
                    List<String> options = input.type() == NodeType.Type.CHOICE ? input.options() : UserTextures.list();
                    ui.popup(options, picked -> changed(document.setText(id, input.name(), picked)));
                });
            }
            case CODE -> ui.button(box, y, width, "edit code", false, () -> {
                select(id);
                editCode(id, input);
            });
            case COORDS -> ui.text("normal", box, y + 2, LINE);
            case SOURCE -> ui.text(ui.fit("(wire)", width), box, y + 2, LINE);
            case NAME -> ui.textBox(box, y, width, key, node.choice(input), text -> changed(document.setText(id, input.name(), text)));
        }
    }

    private void editCode(String id, Input input) {
        code.show(graph.nodes().get(id).choice(input), text -> changed(document.setText(id, input.name(), text)), () -> {
            if (!document.error().isEmpty()) return document.error();
            try {
                var program = GlslCompiler.compile(graph, id);
                ShaderPrograms.link(program, ShaderPrograms.Stage.SCREEN);
                return ShaderPrograms.error(program, ShaderPrograms.Stage.SCREEN);
            } catch (IllegalArgumentException e) {
                return e.getMessage();
            }
        });
    }

    private void nodeMenu(String id) {
        if (!selection.contains(id)) select(id);
        ShaderGraph.Node node = graph.nodes().get(id);
        List<CascadeMenu.Item> items = new ArrayList<>();
        String group = groupName(node);
        if (!id.equals(graph.output())) {
            items.add(CascadeMenu.Item.of("Copy", "Ctrl+D", () -> duplicate(id)));
            items.add(CascadeMenu.Item.of("Delete", "Delete key", this::deleteSelection));
        }
        if (group != null) {
            items.add(CascadeMenu.Item.of("Ungroup", "Ctrl+Shift+G", () -> ungroup(id)));
            items.add(CascadeMenu.Item.of("Save to My blocks", "Usable in other shaders", () -> keep(group)));
        } else if (!id.equals(graph.output())) {
            items.add(CascadeMenu.Item.of("Make a group", "Ctrl+G", this::group));
        }
        items.add(CascadeMenu.Item.folder("Add block", addItems(toCanvasX(mouseX()), toCanvasY(mouseY()), null, null, null)));
        menu.show((int) mouseX(), (int) mouseY(), items);
    }

    /** Offers the blocks that can go where a wire was dropped, or anywhere on right click */
    private void addMenu(float x, float y, String from, String to, String input) {
        List<CascadeMenu.Item> items = addItems(x, y, from, to, input);
        if (from == null && to == null && selection.stream().anyMatch(id -> !id.equals(graph.output()))) {
            items.add(CascadeMenu.Item.of("Group selected", "Ctrl+G", this::group));
        }
        menu.show((int) mouseX(), (int) mouseY(), items);
    }

    /** One folder per category, and one for the saved blocks */
    private List<CascadeMenu.Item> addItems(float x, float y, String from, String to, String input) {
        Map<String, List<CascadeMenu.Item>> folders = new LinkedHashMap<>();
        for (NodeType type : NodeTypes.all()) {
            if (!listed(type)) continue;
            // Feeding an existing wire needs a block with somewhere to put it
            if (from != null && type.inputs().stream().noneMatch(Input::linkable)) continue;
            folders.computeIfAbsent(type.category(), c -> new ArrayList<>()).add(CascadeMenu.Item.of(type.title(),
                    type.help(), () -> connect(add(type.id(), x, y), from, to, input)));
        }
        for (String saved : SavedBlocks.names()) {
            folders.computeIfAbsent("My blocks", c -> new ArrayList<>()).add(CascadeMenu.Item.of(saved,
                    "Your own block", () -> connect(insertSaved(saved, x, y), from, to, input)));
        }
        List<CascadeMenu.Item> items = new ArrayList<>();
        folders.forEach((title, content) -> items.add(CascadeMenu.Item.folder(title, content)));
        return items;
    }

    /** Wires a block that was just added to the wire that asked for it */
    private void connect(String id, String from, String to, String input) {
        if (id == null) return;
        if (to != null) {
            changed(document.link(id, to, input));
            return;
        }
        if (from == null) return;
        List<Input> inputs = graph.nodes().get(id).type().inputs();
        // The main input first, position only when there is nothing else
        inputs.stream().filter(i -> i.type() == NodeType.Type.SOURCE).findFirst()
                .or(() -> inputs.stream().filter(Input::linkable).findFirst())
                .ifPresent(i -> changed(document.link(from, id, i.name())));
    }

    // Input

    @Override
    public boolean mouseClicked(double screenX, double screenY, int button) {
        boolean handled = super.mouseClicked(screenX, screenY, button);
        if (picker.open() && !picker.contains(mouseX(), mouseY())) picker.close();
        return handled;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (menu.open() && key == GLFW.GLFW_KEY_ESCAPE) {
            menu.close();
            return true;
        }
        if (!code.open()) return super.keyPressed(key, scanCode, modifiers);
        code.key(key, hasControlDown(), isPaste(key));
        return true;
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        if (!code.open()) return super.charTyped(character, modifiers);
        code.type(character);
        return true;
    }

    @Override
    boolean backgroundPressed(double x, double y) {
        panning = orbiting = false;
        if (code.open()) return false;
        if (inCanvas(x, y)) {
            if (pressedButton == 1) {
                ui.mx = (int) x;
                ui.my = (int) y;
                addMenu(toCanvasX(x), toCanvasY(y), null, null, null);
                return false;
            }
            if (ui.shift) {
                box = new float[] {toCanvasX(x), toCanvasY(y)};
                return false;
            }
            select(null);
            panning = true;
        } else if (x >= canvasRight() && !screenKind() && mode != ShaderPreview.Mode.FLAT) {
            orbiting = true;
        }
        return panning || orbiting;
    }

    @Override
    void backgroundDragged(double dx, double dy) {
        if (panning) {
            panX += (float) dx / scale;
            panY += (float) dy / scale;
        } else if (orbiting) {
            preview.orbit(dx * 2, dy * 2);
        }
    }

    @Override
    void released() {
        if (box != null) {
            float x1 = toCanvasX(mouseX()), y1 = toCanvasY(mouseY());
            for (ShaderGraph.Node node : graph.nodes().values()) {
                if (node.x() < Math.max(box[0], x1) && node.x() + NODE > Math.min(box[0], x1)
                        && node.y() < Math.max(box[1], y1) && node.y() + height(node) > Math.min(box[1], y1)) {
                    selection.add(node.id());
                    selected = node.id();
                }
            }
            box = null;
        }
        if (wireFrom == null && wireTo == null) return;
        double x = mouseX(), y = mouseY();
        ui.mx = (int) x;
        ui.my = (int) y;
        String target = null;
        float cx = toCanvasX(x), cy = toCanvasY(y);
        for (ShaderGraph.Node node : graph.nodes().values()) {
            if (cx >= node.x() - 6 && cx < node.x() + NODE + 6 && cy >= node.y() && cy < node.y() + height(node)) {
                target = node.id();
            }
        }
        if (wireFrom != null) {
            Port best = null;
            for (Port port : ports) {
                if (Math.abs(port.y() - y) <= INPUT * scale / 2 + 1 && x >= port.x() - 8 && x <= port.x() + NODE * scale
                        && !port.node().equals(wireFrom)) best = port;
            }
            if (best != null) {
                changed(document.link(wireFrom, best.node(), best.input()));
            } else if (target == null && inCanvas(x, y)) {
                addMenu(cx, cy - 7, wireFrom, null, null);
            } else if (target != null && !target.equals(wireFrom)) {
                // Dropped on the block itself: use its main input
                List<Input> inputs = shown(graph.nodes().get(target));
                String to = target, from = wireFrom;
                inputs.stream().filter(i -> i.type() == NodeType.Type.SOURCE || i.type() == NodeType.Type.COLOR).findFirst()
                        .or(() -> inputs.stream().filter(Input::linkable).findFirst())
                        .ifPresent(i -> changed(document.link(from, to, i.name())));
            }
        } else if (target != null && !target.equals(wireTo) && !target.equals(graph.output())) {
            changed(document.link(target, wireTo, wireInput));
        } else if (target == null && inCanvas(x, y)) {
            addMenu(cx - NODE, cy - 7, null, wireTo, wireInput);
        }
        wireFrom = wireTo = wireInput = null;
    }

    @Override
    void wheel(double x, double y, double amount) {
        if (menu.open() || scenePicker.wheel(x, y, amount)) return;
        if (code.open()) {
            code.wheel(amount);
        } else if (inCanvas(x, y)) {
            float cx = toCanvasX(x), cy = toCanvasY(y);
            scale = (float) Math.max(0.35, Math.min(2, scale * Math.pow(1.12, amount)));
            // Keeps the point under the mouse in place
            panX = (float) ((x - canvasLeft()) / scale) - cx;
            panY = (float) ((y - TOP) / scale) - cy;
        } else if (x < canvasLeft()) {
            libraryScroll = Math.max(0, Math.min(libraryMax, libraryScroll - (int) (amount * INPUT * 2)));
        } else if (x >= canvasRight()) {
            preview.zoom(amount);
        }
    }

    @Override
    boolean shortcut(int key) {
        if (hasControlDown() && key == GLFW.GLFW_KEY_Z) history(true);
        else if (hasControlDown() && key == GLFW.GLFW_KEY_Y) history(false);
        else if (hasControlDown() && key == GLFW.GLFW_KEY_S) save();
        else if (hasControlDown() && key == GLFW.GLFW_KEY_D && selected != null && !selected.equals(graph.output())) {
            duplicate(selected);
        } else if (hasControlDown() && hasShiftDown() && key == GLFW.GLFW_KEY_G) {
            if (selected != null && groupName(graph.nodes().get(selected)) != null) ungroup(selected);
        } else if (hasControlDown() && key == GLFW.GLFW_KEY_G) {
            group();
        } else if (hasControlDown() && key == GLFW.GLFW_KEY_A) {
            selection.addAll(graph.nodes().keySet());
        } else if (hasShiftDown() && key == GLFW.GLFW_KEY_A && inCanvas(mouseX(), mouseY())) {
            addMenu(toCanvasX(mouseX()), toCanvasY(mouseY()), null, null, null);
        } else if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
            deleteSelection();
        } else if (key == GLFW.GLFW_KEY_F) {
            needsFraming = true;
        } else {
            return false;
        }
        return true;
    }

    @Override
    void commit() {
        document.commit();
    }

    @Override
    public void tick() {
        preview.tick();
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    @Override
    public void onClose() {
        if (!mayDiscard()) return;
        savePreferences();
        ShaderPrograms.override(ResourceLocation.parse(ShaderPreview.EDITING), null);
        preview.close();
        minecraft.setScreen(parent);
    }
}
