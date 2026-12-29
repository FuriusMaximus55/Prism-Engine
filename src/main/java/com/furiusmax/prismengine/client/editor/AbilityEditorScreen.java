package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.client.PrismInstance;
import com.furiusmax.prismengine.client.PrismLibrary;
import com.furiusmax.prismengine.client.PrismManager;
import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.core.anim.AnimationEdits;
import com.furiusmax.prismengine.core.anim.JsonDocument;
import com.furiusmax.prismengine.core.anim.PrismAbilityDefinition;
import com.furiusmax.prismengine.core.anim.PrismAnimation;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Editor of abilities: which animation plays and what happens at each moment, one timeline row per action
 */
final class AbilityEditorScreen extends PreviewEditorScreen {
    private static final int LIST = 118, PANEL_WIDTH = 190, LABEL = 160, ROWS = 7;
    private static final String NONE = "none";

    private final ToolPalette palette = new ToolPalette(this, ui, "tools.ability");
    private JsonDocument document;
    private String name, saved;
    /** Animation of the ability, {@code null} if it has none */
    private PrismAnimation animation;
    /** Name of an animation being created for this ability in the other editor */
    private String creating;
    private int action = -1, listScroll, rowScroll;
    private boolean viewportDrag;
    /** Effects of the ability alive at the current time, by action */
    private final Map<Integer, PrismInstance> effects = new LinkedHashMap<>();

    AbilityEditorScreen(Screen parent) {
        super("Prism Ability Editor", parent);
        if (!open(ResourceLocation.fromNamespaceAndPath("prismengine", "igni"), false)) blank();
    }

    // The file

    private static JsonDocument read(String text) {
        return new JsonDocument(text, PrismAbilityDefinition::parse);
    }

    private void load(JsonDocument next, String nextName) {
        document = next;
        name = nextName;
        saved = next.text();
        action = -1;
        rowScroll = 0;
        forgetWarning();
        documentChanged();
        seek(0);
    }

    private void blank() {
        load(read("{\"format\":1,\"cooldown\":1,\"actions\":[]}"), "mymod:new_ability");
    }

    private boolean open(ResourceLocation id, boolean report) {
        try {
            load(read(EditorFiles.read(id, ".prismability")), id.toString());
            return true;
        } catch (IOException | RuntimeException e) {
            if (report) status = "Could not open: " + e.getMessage();
            return false;
        }
    }

    private String animationName() {
        var reference = document.root().get("animation");
        return reference == null || reference.isJsonNull() ? null : reference.getAsString();
    }

    private void readAnimation() {
        animation = null;
        String id = animationName();
        if (id == null) return;
        try {
            animation = PrismAnimation.parse(EditorFiles.read(ResourceLocation.parse(id), ".prismanim"));
        } catch (IOException | RuntimeException e) {
            status = "Cannot show the animation: " + e.getMessage();
        }
    }

    /** Coming back from the animation editor, its file may have changed */
    @Override
    protected void init() {
        if (document == null) return;
        ResourceLocation made = creating == null ? null : ResourceLocation.tryParse(creating);
        if (made != null && EditorFiles.list(".prismanim").contains(made)) {
            String created = creating;
            edit(null, json -> json.addProperty("animation", created));
        }
        creating = null;
        readAnimation();
        seek(time);
    }

    private void editAnimation() {
        String id = animationName();
        if (id == null) {
            creating = name + "_cast";
            id = creating;
        }
        playing = false;
        minecraft.setScreen(new AnimationEditorScreen(this, id));
    }

    @Override
    JsonDocument document() {
        return document;
    }

    @Override
    boolean unsaved() {
        return !document.text().equals(saved);
    }

    @Override
    boolean save() {
        ResourceLocation id = fileName(name);
        if (id == null) return false;
        try {
            EditorFiles.write(id, ".prismability", document.text());
        } catch (IOException e) {
            status = "Could not save: " + e.getMessage();
            return false;
        }
        saved = document.text();
        forgetWarning();
        status = "Saved to prisms/. In game: /prism cast " + name;
        return true;
    }

    @Override
    String testCommand() {
        return "prism cast " + name;
    }

    @Override
    void documentChanged() {
        if (action >= actions().size()) action = -1;
        readAnimation();
        seek(time);
    }

    // Actions and preview

    private JsonArray actions() {
        JsonArray actions = document.root().getAsJsonArray("actions");
        return actions == null ? new JsonArray() : actions;
    }

    private JsonObject action(int index) {
        return actions().get(index).getAsJsonObject();
    }

    private static double number(JsonObject o, String key, double def) {
        return o.has(key) ? o.get(key).getAsDouble() : def;
    }

    private static String text(JsonObject o, String key, String def) {
        return o.has(key) ? o.get(key).getAsString() : def;
    }

    private static PrismDefinition prism(JsonObject action) {
        if (!text(action, "type", "prism").equals("prism") || !action.has("prism")) return null;
        ResourceLocation id = ResourceLocation.tryParse(action.get("prism").getAsString());
        return id == null ? null : PrismLibrary.INSTANCE.get(id);
    }

    @Override
    double span() {
        double span = animation == null ? 1 : animation.length();
        for (int i = 0; i < actions().size(); i++) {
            PrismDefinition prism = prism(action(i));
            span = Math.max(span, number(action(i), "at", 0) + (prism == null ? 0.2 : Math.min(3, prism.duration())));
        }
        return span;
    }

    private SceneRenderer.Pose pose(double seconds) {
        PrismAnimation shown = animation == null || playing ? animation
                : new PrismAnimation(animation.length(), animation.loop(), 0, 0, animation.offHand(), animation.parts());
        return new SceneRenderer.Pose(shown, (float) Math.max(0, seconds), 0, false);
    }

    /** Parsed form of one action, in the order of the file so rows stay put while dragging */
    private PrismAbilityDefinition.Action step(int index) {
        JsonObject single = new JsonObject();
        single.addProperty("format", 1);
        JsonArray array = new JsonArray();
        array.add(action(index).deepCopy());
        single.add("actions", array);
        return PrismAbilityDefinition.parse(single.toString()).actions().get(0);
    }

    /** @return the effect of an action as it is at the current time, {@code null} if it shows nothing */
    private PrismInstance spawn(PrismAbilityDefinition.Action step) {
        ResourceLocation id = ResourceLocation.tryParse(step.prism());
        PrismDefinition definition = id == null ? null : PrismLibrary.INSTANCE.get(id);
        if (definition == null) return null;
        PrismInstance instance = PrismInstance.preview(step.cast().apply(definition), false, 0);
        instance.dummy(true);
        float start = step.at();
        // Without a world the enemy stands five blocks ahead
        if (step.target() == PrismAbilityDefinition.Target.FRONT || step.target() == PrismAbilityDefinition.Target.LOOK) {
            instance.previewAnchor((at, anchor, seconds) -> new Vec3(0, 1.5, 3));
        } else if (step.target() == PrismAbilityDefinition.Target.ENEMY) {
            instance.previewAnchor((at, anchor, seconds) -> new Vec3(0, 1, 5));
        } else {
            viewport.anchor(instance, seconds -> pose(start + seconds));
        }
        instance.mute(true);
        int ticks = (int) Math.min(100, Math.round((time - start) * 20));
        for (int i = 0; i <= ticks; i++) {
            if (!instance.tick(PrismManager.MAX_SPRITES)) return null;
            if (i < ticks) instance.sampleTrails(false, 1);
        }
        return instance;
    }

    @Override
    void seek(double seconds) {
        time = Math.max(0, Math.min(span(), seconds));
        effects.clear();
        for (int i = 0; i < actions().size(); i++) {
            var step = step(i);
            if (step.kind() != PrismAbilityDefinition.Kind.PRISM || step.at() > time + 1e-3) continue;
            PrismInstance instance = spawn(step);
            if (instance != null) effects.put(i, instance);
        }
    }

    @Override
    void advance(double seconds) {
        time = seconds;
        effects.values().removeIf(instance -> !instance.tick(PrismManager.MAX_SPRITES));
        for (int i = 0; i < actions().size(); i++) {
            var step = step(i);
            if (step.kind() != PrismAbilityDefinition.Kind.PRISM || effects.containsKey(i)) continue;
            if (step.at() <= time + 1e-3 && step.at() > time - 0.05 + 1e-3) {
                PrismInstance instance = spawn(step);
                if (instance != null) effects.put(i, instance);
            }
        }
    }

    private void add(String type) {
        double at = Math.round(time / SNAP) * SNAP;
        int[] added = {-1};
        edit(null, json -> added[0] = AnimationEdits.addAction(json, at, type));
        if (added[0] < 0) return;
        action = added[0];
        rowScroll = Math.max(0, action - ROWS + 1);
    }

    @Override
    void deleteSelected() {
        if (action < 0) return;
        int index = action;
        action = -1;
        edit(null, json -> json.getAsJsonArray("actions").remove(index));
    }

    private void change(int index, String group, java.util.function.Consumer<JsonObject> change) {
        edit(group, json -> change.accept(json.getAsJsonArray("actions").get(index).getAsJsonObject()));
    }

    // Drawing

    private static int color(String type) {
        return type.equals("push") ? 0xFF9FE6FF : type.equals("event") ? 0xFF8AE66E : type.equals("projectile") ? 0xFF4DA3FF : 0xFFF4A259;
    }

    private static String kind(String type) {
        return type.equals("blocks") ? "Blocks" : type.equals("push") ? "Push" : type.equals("event") ? "Event" : type.equals("projectile") ? "Projectile" : "Effect";
    }

    /** @return the name shown for an action, without the namespace */
    private static String label(JsonObject a) {
        String type = text(a, "type", "prism");
        String what = type.equals("blocks") ? text(a, "move", "raise") : type.equals("push") ? "knockback" : type.equals("event") ? text(a, "name", "?") : text(a, "prism", "?");
        return kind(type) + ": " + what.substring(what.indexOf(':') + 1);
    }

    private int bottomHeight() {
        return TRANSPORT + RULER + LANE * (ROWS + 1) + 6;
    }

    @Override
    void draw(GuiGraphics g, float partialTick, double zoom) {
        g.fill(0, 0, viewWidth, viewHeight, BACK);
        int bottom = bottomHeight(), w = viewWidth - LIST - PANEL_WIDTH, h = viewHeight - TOP - bottom;
        float partial = playing ? partialTick : 1;
        List<PrismInstance> shown = new ArrayList<>(effects.values());
        for (PrismInstance instance : shown) instance.sampleTrails(false, partial);
        viewport.render(g, shown, pose(time), partial, LIST, TOP, w, h, pixelScale());

        String message = status.isEmpty() ? viewport.world.problem : status;
        ui.text(ui.fit(message, w - 10), LIST + 5, TOP + 5, TEXT);
        palette.draw(LIST, TOP, w, h, tools());
        scenePanel.draw(LIST, TOP, w, h);

        topBar();
        abilityList(viewHeight - bottom);
        inspector(viewWidth - PANEL_WIDTH, viewHeight - bottom);
        timeline(viewHeight - bottom);
    }

    private List<ToolPalette.Item> tools() {
        return List.of(
                new ToolPalette.Item(Icons.FRONT, "Front view", false, () -> view(0)),
                new ToolPalette.Item(Icons.SIDE, "Side view", false, () -> view((float) (Math.PI / 2))),
                new ToolPalette.Item(Icons.EYE_CAMERA, "First person", viewport.firstPerson, () -> {
                    viewport.firstPerson = !viewport.firstPerson;
                    seek(time);
                }),
                new ToolPalette.Item(Icons.RESET, "Reset camera (F)", false, () -> {
                    viewport.firstPerson = false;
                    resetCamera();
                }),
                ToolPalette.Item.gap(),
                new ToolPalette.Item(playing ? Icons.PAUSE : Icons.PLAY, "Play or pause (Space)", false, this::togglePlay),
                new ToolPalette.Item(Icons.SCENE, "Held item and arms", scenePanel.open, scenePanel::toggle));
    }

    private void view(float yaw) {
        viewport.firstPerson = false;
        viewport.view(yaw, 0);
        seek(time);
    }

    private void topBar() {
        topBackground("ABILITY");
        int x = fileButtons(58);
        ui.textBox(x, 4, Math.max(70, Math.min(150, viewWidth - x - 140)), "name.ability", name, value -> name = value);
        if (parent != null) ui.button(viewWidth - 132, 4, 34, "Back", false, this::onClose);
        scaleButtons();
    }

    private void abilityList(int bottomEdge) {
        ui.g.fill(0, TOP, LIST, bottomEdge, PANEL);
        ui.text("Abilities", 6, TOP + 5, TEXT);
        ui.button(4, TOP + 16, LIST - 8, "+ New ability", false, () -> {
            if (mayDiscard()) blank();
        });
        List<ResourceLocation> all = new ArrayList<>(EditorFiles.list(".prismability"));
        int top = TOP + 34, fit = Math.max(0, (bottomEdge - top) / ROW);
        listScroll = Math.max(0, Math.min(listScroll, all.size() - fit));
        for (int i = 0; i < fit && listScroll + i < all.size(); i++) {
            ResourceLocation id = all.get(listScroll + i);
            int y = top + i * ROW;
            ui.button(4, y, LIST - 8, id.getPath(), id.toString().equals(name), () -> {
                if (mayDiscard()) open(id, true);
            });
            if (ui.hover(4, y, LIST - 8, ROW - 2)) ui.tooltip = id.toString();
        }
    }

    private void setting(int x, int y, int w, String label, String key, double value, double step,
                         java.util.function.DoubleConsumer apply) {
        ui.text(label, x, y + 3, DIM);
        ui.numberBox(x + 56, y, w - 56, key, value, step, apply);
    }

    private void inspector(int x, int bottomEdge) {
        ui.g.fill(x, TOP, viewWidth, bottomEdge, PANEL);
        int left = x + 6, w = PANEL_WIDTH - 12, y = TOP + 5;
        ui.text("This ability", left, y, TEXT);
        y += 12;
        setting(left, y, w, "Cooldown", "cooldown", number(document.root(), "cooldown", 0), 0.05,
                v -> edit("cooldown", json -> json.add("cooldown", AnimationEdits.number(Math.max(0, Math.min(3600, v))))));
        y += ROW;
        List<String> animations = new ArrayList<>(List.of(NONE));
        EditorFiles.list(".prismanim").forEach(id -> animations.add(id.toString()));
        String current = animationName();
        pickRow(left, y, w, "Animation", "animation", current == null ? NONE : current, animations,
                value -> edit(null, json -> {
                    if (value.equals(NONE)) json.remove("animation");
                    else json.addProperty("animation", value);
                }));
        y += ROW;
        ui.button(left, y, w, current == null ? "Create its animation" : "Edit this animation", false,
                this::editAnimation);
        y += ROW + 3;
        ui.g.fill(left, y, left + w, y + 1, LINE);
        y += 6;

        if (action < 0) {
            ui.text("Click an action below", left, y, DIM);
            ui.text("to set it up, or add one", left, y + 11, DIM);
            chargeInspector(left, y + 26, w);
            return;
        }
        actionInspector(left, y, w);
    }

    /** Turns holding to charge on and off and sets it up, off unless the file says otherwise */
    private void chargeInspector(int x, int y, int w) {
        JsonObject charge = document.root().has("charge") && document.root().get("charge").isJsonObject()
                ? document.root().getAsJsonObject("charge") : null;
        ui.button(x, y, w, charge == null ? "Hold to charge: off" : "Hold to charge: on", charge != null,
                () -> edit(null, json -> {
                    if (json.has("charge")) json.remove("charge");
                    else json.add("charge", new JsonObject());
                }));
        if (charge == null) return;
        y += ROW;
        double min = number(charge, "min", 0.25), max = number(charge, "max", 2);
        setting(x, y, w, "Least", "charge.min", min, 0.01,
                v -> charge("charge.min", c -> c.add("min", AnimationEdits.number(Math.max(0, Math.min(max, v))))));
        y += ROW;
        setting(x, y, w, "Full", "charge.max", max, 0.02, v -> charge("charge.max",
                c -> c.add("max", AnimationEdits.number(Math.max(Math.max(0.1, min), Math.min(30, v))))));
        y += ROW;
        for (String[] range : new String[][] {{"Size", "scale"}, {"Push", "strength"}}) {
            String key = range[1];
            double least = bound(charge, key, 0), full = bound(charge, key, 1);
            setting(x, y, w, range[0] + " min", "charge." + key + ".0", least, 0.01,
                    v -> charge("charge." + key + ".0", c -> c.add(key, pair(v, full))));
            y += ROW;
            setting(x, y, w, range[0] + " full", "charge." + key + ".1", full, 0.01,
                    v -> charge("charge." + key + ".1", c -> c.add(key, pair(least, v))));
            y += ROW;
        }
        List<String> prisms = new ArrayList<>(List.of(NONE));
        PrismLibrary.INSTANCE.ids().forEach(id -> prisms.add(id.toString()));
        List<String> animations = new ArrayList<>(List.of(NONE));
        EditorFiles.list(".prismanim").forEach(id -> animations.add(id.toString()));
        String[][] picks = {{"In hand", "prism"}, {"When full", "fullPrism"}, {"Holding", "animation"}};
        for (String[] pick : picks) {
            String key = pick[1];
            pickRow(x, y, w, pick[0], "charge." + key, text(charge, key, NONE),
                    key.equals("animation") ? animations : prisms, value -> charge(null, c -> {
                        if (value.equals(NONE)) c.remove(key);
                        else c.addProperty(key, value);
                    }));
            y += ROW;
        }
        boolean auto = charge.has("auto") && charge.get("auto").getAsBoolean();
        ui.button(x, y, w, auto ? "Fires when full: yes" : "Fires when full: no", auto,
                () -> charge(null, c -> c.addProperty("auto", !auto)));
    }

    private void charge(String merge, java.util.function.Consumer<JsonObject> change) {
        edit(merge, json -> {
            if (json.has("charge")) change.accept(json.getAsJsonObject("charge"));
        });
    }

    /** @return one end of a {@code [least, full]} multiplier */
    private static double bound(JsonObject charge, String key, int index) {
        if (!charge.has(key) || !charge.get(key).isJsonArray() || charge.getAsJsonArray(key).size() != 2) return 1;
        return charge.getAsJsonArray(key).get(index).getAsDouble();
    }

    private static com.google.gson.JsonArray pair(double least, double full) {
        var pair = new com.google.gson.JsonArray();
        pair.add(AnimationEdits.number(Math.max(0.1, Math.min(8, least))));
        pair.add(AnimationEdits.number(Math.max(0.1, Math.min(8, full))));
        return pair;
    }

    private void actionInspector(int x, int y, int w) {
        int index = action;
        JsonObject a = action(index);
        String type = text(a, "type", "prism");
        ui.text(kind(type), x, y, color(type));
        y += 12;
        setting(x, y, w, "Second", "action.at", number(a, "at", 0), 0.01,
                v -> change(index, "at", o -> o.add("at", AnimationEdits.number(Math.max(0, Math.min(60, v))))));
        y += ROW;
        if (type.equals("push")) {
            String[][] fields = {{"Reach", "range", "7", "1", "48"}, {"Angle", "angle", "32", "1", "180"}, {"Strength", "strength", "1.4", "0", "8"},
                    {"Lift", "lift", "0.35", "-4", "4"}};
            for (String[] field : fields) {
                String key = field[1];
                double min = Double.parseDouble(field[3]), max = Double.parseDouble(field[4]);
                setting(x, y, w, field[0], "action." + key, number(a, key, Double.parseDouble(field[2])), (max - min) / 400,
                        v -> change(index, key, o -> o.add(key, AnimationEdits.number(Math.max(min, Math.min(max, v))))));
                y += ROW;
            }
            ui.text("Pushes only in game", x, y + 2, DIM);
            y += ROW;
        } else if (type.equals("event")) {
            ui.text("Name", x, y + 3, DIM);
            ui.textBox(x + 56, y, w - 56, "action.name", text(a, "name", ""),
                    value -> change(index, null, o -> o.addProperty("name", value)));
            y += ROW;
            ui.text("Your mod receives it with", x, y + 2, DIM);
            ui.text("PrismAbilityEvent.Action", x, y + 13, DIM);
            y += 26;
        } else {
            List<String> prisms = new ArrayList<>();
            PrismLibrary.INSTANCE.ids().forEach(id -> prisms.add(id.toString()));
            pickRow(x, y, w, "Prism", "action.prism", text(a, "prism", ""), prisms,
                    value -> change(index, null, o -> o.addProperty("prism", value)));
            y += ROW;
            if (type.equals("prism")) {
                String target = text(a, "target", "hand");
                pickRow(x, y, w, "Where", "action.target", target,
                        List.of("hand", "self", "front", "look", "enemy", "beam", "chain", "area"),
                        value -> change(index, null, o -> o.addProperty("target", value)));
                y += ROW;
                if (target.equals("enemy") || target.equals("beam") || target.equals("chain")) {
                    setting(x, y, w, "Reach", "action.range", number(a, "range", 16), 0.2,
                            v -> change(index, "range", o -> o.add("range", AnimationEdits.number(Math.max(1, Math.min(48, v))))));
                    y += ROW;
                }
                if (target.equals("chain")) {
                    setting(x, y, w, "Jumps", "action.jumps", number(a, "jumps", 3), 0.1, v -> change(index, "jumps",
                            o -> o.add("jumps", AnimationEdits.number(Math.round(Math.max(1, Math.min(16, v)))))));
                    y += ROW;
                }
                if (target.equals("chain") || target.equals("area")) {
                    setting(x, y, w, "Radius", "action.radius", number(a, "radius", 5), 0.1,
                            v -> change(index, "radius", o -> o.add("radius", AnimationEdits.number(Math.max(1, Math.min(32, v))))));
                    y += ROW;
                }
                pickRow(x, y, w, "Hand", "action.hand", text(a, "hand", "from file"), List.of("from file", "main", "off"),
                        value -> change(index, null, o -> {
                            if (value.equals("from file")) o.remove("hand");
                            else o.addProperty("hand", value);
                        }));
                y += ROW;
                setting(x, y, w, "Scale", "action.scale", number(a, "scale", 1), 0.02,
                        v -> change(index, "scale", o -> o.add("scale", AnimationEdits.number(Math.max(0.1, Math.min(8, v))))));
                y += ROW;
            } else {
                prisms.add(0, NONE);
                pickRow(x, y, w, "Impact", "action.impact", text(a, "impact", NONE), prisms,
                        value -> change(index, null, o -> {
                            if (value.equals(NONE)) o.remove("impact");
                            else o.addProperty("impact", value);
                        }));
                y += ROW;
                setting(x, y, w, "Speed", "action.speed", number(a, "speed", 20), 0.2,
                        v -> change(index, "speed", o -> o.add("speed", AnimationEdits.number(Math.max(1, Math.min(200, v))))));
                y += ROW;
                setting(x, y, w, "Gravity", "action.gravity", number(a, "gravity", 0), 0.1,
                        v -> change(index, "gravity", o -> o.add("gravity", AnimationEdits.number(Math.max(-50, Math.min(50, v))))));
                y += ROW;
                boolean seeking = a.has("seek") && a.get("seek").getAsBoolean();
                ui.button(x, y, w, seeking ? "Seeks a target: yes" : "Seeks a target: no", seeking,
                        () -> change(index, null, o -> o.addProperty("seek", !seeking)));
                y += ROW;
                ui.text("Projectiles only fly in game", x, y + 2, DIM);
                y += ROW;
            }
        }
        ui.button(x, y + 4, w, "Delete action", false, this::deleteSelected);
    }

    private void timeline(int top) {
        ui.g.fill(0, top, viewWidth, viewHeight, PANEL);
        ui.g.fill(0, top, viewWidth, top + 1, LINE);
        ui.button(4, top + 3, 40, playing ? "Pause" : "Play", playing, this::togglePlay);
        ui.button(47, top + 3, 40, "Start", false, () -> {
            playing = false;
            seek(0);
        });
        ui.button(96, top + 3, 56, "+ Effect", false, () -> add("prism"));
        ui.button(155, top + 3, 74, "+ Projectile", false, () -> add("projectile"));
        ui.button(232, top + 3, 56, "+ Event", false, () -> add("event"));
        ui.button(291, top + 3, 50, "+ Push", false, () -> add("push"));
        ui.text("New actions start at the red line. Drag a block to change when it happens", 348, top + 6, DIM);

        int x0 = LABEL, width = viewWidth - 14 - x0, rulerY = top + TRANSPORT;
        ruler(x0, rulerY, width);
        int y = rulerY + RULER;
        ui.text("Animation", 6, y + 2, DIM);
        ui.g.fill(x0, y, x0 + width, y + LANE - 1, BOX);
        if (animation != null) {
            ui.g.fill(x0, y + 2, at(animation.length(), x0, width), y + LANE - 3, 0xFF4A4478);
            String id = animationName();
            ui.text(id.substring(id.indexOf(':') + 1), x0 + 4, y + 2, TEXT);
        }
        y += LANE;

        int count = actions().size();
        rowScroll = Math.max(0, Math.min(rowScroll, count - ROWS));
        for (int row = 0; row < ROWS; row++, y += LANE) {
            ui.g.fill(x0, y, x0 + width, y + LANE - 1, (row & 1) == 0 ? 0xFF24242E : BOX);
            ui.zone(x0, y, width + 1, LANE, () -> scrub(x0, width));
            if (rowScroll + row < count) actionRow(rowScroll + row, x0, width, y);
        }
        if (count == 0) ui.text("Nothing happens yet: add an effect", x0 + 6, rulerY + RULER + LANE + 2, DIM);
        if (count > ROWS) ui.text("wheel: " + count, x0 - 52, rulerY + 2, DIM);
        cursor(x0, width, rulerY, y);
    }

    private void actionRow(int index, int x0, int width, int y) {
        JsonObject a = action(index);
        String type = text(a, "type", "prism");
        double second = number(a, "at", 0);
        boolean selected = action == index;
        if (selected) ui.g.fill(0, y, x0, y + LANE - 1, 0xFF3A3560);
        ui.g.fill(3, y + 3, 7, y + LANE - 4, color(type));
        ui.text(ui.fit(label(a), x0 - 16), 11, y + 2, selected ? TEXT : DIM);
        Runnable select = () -> {
            action = index;
            playing = false;
            seek(second);
        };
        Runnable menu = () -> {
            action = index;
            ui.popup(List.of("Delete"), choice -> deleteSelected());
        };
        ui.zone(0, y, x0, LANE, select, null, menu, null);

        // The block is as long as the effect lasts, so overlaps are easy to see
        PrismDefinition prism = prism(a);
        int x = at(second, x0, width);
        int end = prism == null ? x + 8 : at(Math.min(span(), second + prism.duration()), x0, width);
        end = Math.max(x + 8, end);
        ui.g.fill(x, y + 1, end, y + LANE - 2, color(type) & 0x90FFFFFF);
        ui.g.fill(x, y + 1, x + 3, y + LANE - 2, selected ? TEXT : color(type));
        ui.text(EditorUi.format(second) + "s", x + 6, y + 2, TEXT);
        double[] moved = {0};
        ui.zone(x, y, end - x, LANE, select, (dx, dy) -> {
            action = index;
            playing = false;
            moved[0] += dx / width * span();
            double next = Math.round(Math.max(0, Math.min(60, second + moved[0])) / SNAP) * SNAP;
            time = next;
            change(index, "drag.action", o -> o.add("at", AnimationEdits.number(next)));
        }, menu, null);
    }

    // Input

    @Override
    boolean backgroundPressed(double x, double y) {
        viewportDrag = x >= LIST && x < viewWidth - PANEL_WIDTH && y >= TOP && y < viewHeight - bottomHeight();
        return viewportDrag;
    }

    @Override
    void backgroundDragged(double dx, double dy) {
        if (!viewportDrag || viewport.firstPerson) return;
        double pixels = pixelScale();
        if (pressedButton == 0) viewport.orbit(dx * pixels / 2, dy * pixels / 2);
        else viewport.pan(dx * pixels / 2, dy * pixels / 2);
    }

    @Override
    void wheel(double x, double y, double amount) {
        if (scenePanel.wheel(x, y, amount)) return;
        int step = (int) Math.signum(amount);
        if (y >= viewHeight - bottomHeight()) rowScroll -= step;
        else if (x < LIST) listScroll -= step;
        else if (x < viewWidth - PANEL_WIDTH && !viewport.firstPerson) viewport.zoom(amount);
    }
}
