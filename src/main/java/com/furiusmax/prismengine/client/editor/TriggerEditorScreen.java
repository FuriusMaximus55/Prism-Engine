package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.client.PrismLibrary;
import com.furiusmax.prismengine.core.anim.AnimationEdits;
import com.furiusmax.prismengine.core.anim.JsonDocument;
import com.furiusmax.prismengine.core.anim.PrismTriggerDefinition;
import com.furiusmax.prismengine.server.PrismConditions;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Editor of triggers, written as a sentence: when this happens, do that
 */
public final class TriggerEditorScreen extends PrismScreenBase {
    private static final int LIST = 130, FORM = 250, LABEL = 76, LINE_HEIGHT = 18;
    private static final String ANY = "any";
    private static final String[] EVENTS = {"hit", "shoot_hit", "use", "hurt", "kill", "jump", "fall", "sneak",
            "holding", "wearing", "potion"};
    private static final String[] EVENT_NAMES = {"you hit something", "your projectile hits", "you right click",
            "you are hurt", "you kill something", "you jump", "you fall", "you sneak", "while holding",
            "while wearing", "while under a potion"};
    private static final String[] TARGETS = {"hand", "self", "front", "look", "enemy", "beam", "chain", "area"};
    private static final String[] TARGET_NAMES = {"in my hand", "on me", "in front of me", "where I look",
            "on the enemy", "beam to the enemy", "chain of enemies", "everyone around"};

    private final Screen parent;
    private final ScenePanel itemList = new ScenePanel(ui);
    private JsonDocument document;
    private String name, saved;
    private boolean confirmDiscard;
    private int listScroll;

    public TriggerEditorScreen(Screen parent) {
        super("Prism Trigger Editor");
        this.parent = parent;
        blank();
    }

    // The file

    private static JsonDocument read(String text) {
        return new JsonDocument(text, PrismTriggerDefinition::parse);
    }

    private void load(JsonDocument next, String nextName) {
        document = next;
        name = nextName;
        saved = next.text();
        confirmDiscard = false;
        status = "";
    }

    private void blank() {
        load(read("{\"format\":1,\"on\":\"use\",\"item\":\"minecraft:blaze_rod\",\"ability\":\"prismengine:igni\","
                + "\"cooldown\":1,\"enabled\":true}"), "mymod:new_trigger");
    }

    private void open(ResourceLocation id) {
        try {
            load(read(EditorFiles.read(id, ".prismtrigger")), id.toString());
        } catch (IOException | RuntimeException e) {
            status = "Could not open: " + e.getMessage();
        }
    }

    private boolean mayDiscard() {
        if (document.text().equals(saved) || confirmDiscard) return true;
        confirmDiscard = true;
        status = "Unsaved changes: repeat the action to discard them";
        return false;
    }

    private void save() {
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id == null || !name.contains(":") || id.getPath().contains("..")) {
            status = "Invalid name, use modid:name in lowercase";
            return;
        }
        try {
            EditorFiles.write(id, ".prismtrigger", document.text());
        } catch (IOException e) {
            status = "Could not save: " + e.getMessage();
            return;
        }
        saved = document.text();
        confirmDiscard = false;
        status = "Saved. It works in your world within a second";
    }

    private void edit(Consumer<JsonObject> change) {
        edit(null, change);
    }

    private void edit(String group, Consumer<JsonObject> change) {
        if (document.edit(group, change)) {
            status = "";
            confirmDiscard = false;
        } else if (!document.error().isEmpty()) {
            status = document.error();
        }
    }

    private String text(String key, String def) {
        var value = document.root().get(key);
        return value == null ? def : value.getAsString();
    }

    private double number(String key, double def) {
        var value = document.root().get(key);
        return value == null ? def : value.getAsDouble();
    }

    private void number(String key, double value, double min, double max) {
        edit(key, json -> json.add(key, AnimationEdits.number(Math.max(min, Math.min(max, value)))));
    }

    /** Changing when it happens brings along whatever that needs to be valid */
    private void when(String event) {
        edit(json -> {
            json.addProperty("on", event);
            json.remove("effect");
            json.remove("min");
            if (event.equals("potion")) {
                json.addProperty("effect", "minecraft:speed");
                json.remove("item");
            }
            if ((event.equals("holding") || event.equals("wearing")) && !json.has("item")) {
                json.addProperty("item", event.equals("wearing") ? "minecraft:golden_helmet" : "minecraft:blaze_rod");
            }
        });
    }

    private static String nameOf(String[] values, String[] names, String value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) return names[i];
        }
        return value;
    }

    /** @return the whole trigger read out loud */
    private String sentence() {
        String on = text("on", "hit");
        StringBuilder s = new StringBuilder(on.equals("holding") || on.equals("wearing") || on.equals("potion")
                ? "" : "When ").append(nameOf(EVENTS, EVENT_NAMES, on));
        if (on.equals("potion")) s.append(' ').append(text("effect", ""));
        else if (document.root().has("item")) {
            s.append(on.equals("holding") || on.equals("wearing") ? " " : " with ").append(text("item", ""));
        }
        JsonArray checks = checks();
        for (int i = 0; i < checks.size(); i++) {
            JsonObject c = checks.get(i).getAsJsonObject();
            boolean not = c.has("not") && c.get("not").getAsBoolean();
            s.append(i == 0 ? ", only if " : " and ").append(not ? "not " : "").append(shortName(c.get("is").getAsString()));
            if (c.has("value")) s.append(' ').append(c.get("value").getAsString());
        }
        if (document.root().has("ability")) return s.append(", cast ").append(text("ability", "")).toString();
        return s.append(", show ").append(text("prism", "")).append(' ')
                .append(nameOf(TARGETS, TARGET_NAMES, text("target", "hand"))).toString();
    }

    private JsonArray checks() {
        JsonArray checks = document.root().getAsJsonArray("if");
        return checks == null ? new JsonArray() : checks;
    }

    private static String shortName(String id) {
        return id.startsWith("prismengine:") ? id.substring("prismengine:".length()) : id;
    }

    private void check(int index, Consumer<JsonObject> change) {
        edit(json -> change.accept(json.getAsJsonArray("if").get(index).getAsJsonObject()));
    }

    /** The extra requirements, one block each */
    private void conditions(int x, int y) {
        heading(x, y, "Only if (all of them)");
        y += LINE_HEIGHT;
        List<String> known = new ArrayList<>();
        PrismConditions.ids().forEach(id -> known.add(shortName(id.toString())));
        JsonArray checks = checks();
        for (int i = 0; i < checks.size(); i++) {
            int index = i;
            JsonObject c = checks.get(i).getAsJsonObject();
            String is = c.get("is").getAsString();
            boolean not = c.has("not") && c.get("not").getAsBoolean();
            ui.button(x, y, 30, not ? "not" : "is", not, () -> check(index, o -> o.addProperty("not", !not)));
            ui.dropdown(x + 33, y, FORM - 51, "check." + i, shortName(is), known,
                    Collections.nCopies(known.size(), ""), value -> check(index, o -> {
                        o.addProperty("is", value);
                        o.remove("value");
                    }));
            ui.button(x + FORM - 15, y, 15, "x", false, () -> edit(json -> {
                JsonArray list = json.getAsJsonArray("if");
                list.remove(index);
                if (list.isEmpty()) json.remove("if");
            }));
            y += LINE_HEIGHT - 2;
            ResourceLocation id = ResourceLocation.tryParse(is.contains(":") ? is : "prismengine:" + is);
            String hint = id == null ? "" : PrismConditions.hint(id);
            if (!hint.isEmpty() || c.has("value")) {
                String value = c.has("value") ? c.get("value").getAsString() : "";
                ui.textBox(x + 33, y, FORM - 33, "value." + i, value.isEmpty() ? "..." : value,
                        typed -> check(index, o -> o.addProperty("value", typed.trim())));
                y += LINE_HEIGHT - 4;
                ui.text(ui.fit(hint, FORM - 33), x + 33, y + 1, DIM);
                y += 12;
            }
            y += 4;
        }
        if (checks.size() < 8) {
            ui.button(x, y, 100, "+ Condition", false, () -> edit(json -> {
                if (!json.has("if")) json.add("if", new JsonArray());
                JsonObject added = new JsonObject();
                added.addProperty("is", "sneaking");
                json.getAsJsonArray("if").add(added);
            }));
        }
    }

    // Drawing

    @Override
    void draw(GuiGraphics g, float partialTick, double zoom) {
        g.fill(0, 0, viewWidth, viewHeight, BACK);
        ui.g.fill(0, 0, viewWidth, TOP, PANEL);
        ui.g.fill(0, TOP - 1, viewWidth, TOP, LINE);
        ui.text("TRIGGER", 6, 7, ACCENT);
        ui.button(58, 4, 34, "Save", false, this::save);
        ui.button(95, 4, 34, "Undo", false, () -> document.undo());
        ui.button(132, 4, 34, "Redo", false, () -> document.redo());
        ui.textBox(172, 4, Math.max(80, Math.min(180, viewWidth - 310)), "name.trigger", name, value -> name = value);
        if (parent != null) ui.button(viewWidth - 132, 4, 34, "Back", false, this::onClose);
        scaleButtons();

        list();
        // Beside the form when there is room for two columns, on top of the free space otherwise
        boolean wide = viewWidth >= LIST + 2 * FORM + 34;
        int column = wide ? LIST + 14 + FORM + 20 : viewWidth - FORM - 6;
        form(LIST + 14, TOP + 10);
        conditions(column, wide ? TOP + 26 : viewHeight - 130);
        itemList.draw(LIST, TOP, viewWidth - LIST, viewHeight - TOP);
    }

    private void list() {
        ui.g.fill(0, TOP, LIST, viewHeight, PANEL);
        ui.text("Triggers", 6, TOP + 5, TEXT);
        ui.button(4, TOP + 16, LIST - 8, "+ New trigger", false, () -> {
            if (mayDiscard()) blank();
        });
        List<ResourceLocation> all = new ArrayList<>(EditorFiles.list(".prismtrigger"));
        int top = TOP + 34, fit = Math.max(0, (viewHeight - top) / ROW);
        listScroll = Math.max(0, Math.min(listScroll, all.size() - fit));
        for (int i = 0; i < fit && listScroll + i < all.size(); i++) {
            ResourceLocation id = all.get(listScroll + i);
            int y = top + i * ROW;
            ui.button(4, y, LIST - 8, id.getPath(), id.toString().equals(name), () -> {
                if (mayDiscard()) open(id);
            });
            if (ui.hover(4, y, LIST - 8, ROW - 2)) ui.tooltip = id.toString();
        }
    }

    private void heading(int x, int y, String title) {
        ui.text(title, x, y, ACCENT);
        ui.g.fill(x, y + 11, x + FORM, y + 12, LINE);
    }

    private void choice(int x, int y, String label, String key, String current, String[] values, String[] names,
                        Consumer<String> pick) {
        ui.text(label, x, y + 3, DIM);
        List<String> shown = List.of(names);
        ui.dropdown(x + LABEL, y, FORM - LABEL, key, nameOf(values, names, current), shown,
                Collections.nCopies(shown.size(), ""), chosen -> pick.accept(values[shown.indexOf(chosen)]));
    }

    private void listed(int x, int y, String label, String key, String current, List<String> values,
                        Consumer<String> pick) {
        ui.text(label, x, y + 3, DIM);
        ui.dropdown(x + LABEL, y, FORM - LABEL, key, current, values, Collections.nCopies(values.size(), ""), pick);
    }

    private void value(int x, int y, String label, String key, double def, double step, double min, double max) {
        ui.text(label, x, y + 3, DIM);
        ui.numberBox(x + LABEL, y, 60, "trigger." + key, number(key, def), step, v -> number(key, v, min, max));
    }

    private void item(String value) {
        edit(json -> {
            if (value.isBlank() || value.equals(ANY)) json.remove("item");
            else json.addProperty("item", value.trim());
        });
    }

    private void form(int x, int y) {
        // What it does, in words, so it can be checked at a glance
        ui.text(ui.fit(sentence(), viewWidth - x - 6), x, y, TEXT);
        y += 16;

        heading(x, y, "When");
        y += LINE_HEIGHT;
        String on = text("on", "hit");
        choice(x, y, "Happens", "trigger.on", on, EVENTS, EVENT_NAMES, this::when);
        y += LINE_HEIGHT;
        if (on.equals("potion")) {
            List<String> effects = new ArrayList<>();
            BuiltInRegistries.MOB_EFFECT.keySet().forEach(id -> effects.add(id.toString()));
            Collections.sort(effects);
            listed(x, y, "Potion", "trigger.effect", text("effect", ""), effects,
                    v -> edit(json -> json.addProperty("effect", v)));
        } else {
            ui.text("Item", x, y + 3, DIM);
            ui.textBox(x + LABEL, y, FORM - LABEL, "trigger.item", text("item", ANY), this::item);
            y += LINE_HEIGHT - 2;
            ui.button(x + LABEL, y, 46, "Pick", false, () -> itemList.pickItem(id -> item(id.toString())));
            ui.button(x + LABEL + 49, y, 66, "My hand", false, () -> {
                if (minecraft.player == null || minecraft.player.getMainHandItem().isEmpty()) {
                    status = "Hold an item in a world first";
                    return;
                }
                item(BuiltInRegistries.ITEM.getKey(minecraft.player.getMainHandItem().getItem()).toString());
            });
            ui.button(x + LABEL + 118, y, 46, "Any", false, () -> item(ANY));
            y += LINE_HEIGHT - 4;
            ui.text("Tags work too: #minecraft:swords", x + LABEL, y + 2, DIM);
        }
        y += LINE_HEIGHT;
        if (on.equals("fall")) {
            value(x, y, "Blocks", "min", 3, 0.2, 0, 256);
            y += LINE_HEIGHT;
        }

        heading(x, y, "Then");
        y += LINE_HEIGHT;
        boolean casts = document.root().has("ability");
        ui.text("Do", x, y + 3, DIM);
        ui.button(x + LABEL, y, 84, "Cast ability", casts, () -> edit(json -> {
            for (String key : new String[] {"prism", "target", "range", "jumps", "radius", "scale", "color"}) {
                json.remove(key);
            }
            json.addProperty("ability", "prismengine:igni");
        }));
        ui.button(x + LABEL + 87, y, 84, "Show effect", !casts, () -> edit(json -> {
            json.remove("ability");
            json.addProperty("prism", "prismengine:impacto_espada");
            json.addProperty("target", "enemy");
        }));
        y += LINE_HEIGHT;
        if (casts) {
            List<String> abilities = new ArrayList<>();
            EditorFiles.list(".prismability").forEach(id -> abilities.add(id.toString()));
            listed(x, y, "Ability", "trigger.ability", text("ability", ""), abilities,
                    v -> edit(json -> json.addProperty("ability", v)));
            y += LINE_HEIGHT;
        } else {
            List<String> prisms = new ArrayList<>();
            PrismLibrary.INSTANCE.ids().forEach(id -> prisms.add(id.toString()));
            listed(x, y, "Effect", "trigger.prism", text("prism", ""), prisms,
                    v -> edit(json -> json.addProperty("prism", v)));
            y += LINE_HEIGHT;
            String target = text("target", "hand");
            choice(x, y, "Where", "trigger.target", target, TARGETS, TARGET_NAMES,
                    v -> edit(json -> json.addProperty("target", v)));
            y += LINE_HEIGHT;
            if (target.equals("beam") || target.equals("chain") || target.equals("enemy")) {
                value(x, y, "Reach", "range", 16, 0.2, 1, 48);
                y += LINE_HEIGHT;
            }
            if (target.equals("chain")) {
                value(x, y, "Jumps", "jumps", 3, 0.1, 1, 16);
                y += LINE_HEIGHT;
            }
            if (target.equals("chain") || target.equals("area")) {
                value(x, y, target.equals("chain") ? "Jump length" : "Radius", "radius", 5, 0.1, 1, 32);
                y += LINE_HEIGHT;
            }
            value(x, y, "Scale", "scale", 1, 0.02, 0.1, 8);
            y += LINE_HEIGHT;
        }

        heading(x, y, "Limits");
        y += LINE_HEIGHT;
        value(x, y, "Cooldown", "cooldown", 0.5, 0.05, 0, 3600);
        y += LINE_HEIGHT;
        value(x, y, "Chance 0-1", "chance", 1, 0.01, 0, 1);
        y += LINE_HEIGHT;
        boolean enabled = !document.root().has("enabled") || document.root().get("enabled").getAsBoolean();
        ui.button(x + LABEL, y, 84, enabled ? "Enabled" : "Disabled", enabled,
                () -> edit(json -> json.addProperty("enabled", !enabled)));
        y += LINE_HEIGHT + 2;
        ui.text(ui.fit(status, viewWidth - x - 6), x, y, TEXT);
    }

    // Input

    @Override
    boolean backgroundPressed(double x, double y) {
        return false;
    }

    @Override
    void backgroundDragged(double dx, double dy) {}

    @Override
    void commit() {
        if (document != null) document.commit();
    }

    @Override
    void wheel(double x, double y, double amount) {
        if (itemList.wheel(x, y, amount)) return;
        if (x < LIST) listScroll -= (int) Math.signum(amount);
    }

    @Override
    boolean shortcut(int key) {
        if (hasControlDown() && key == GLFW.GLFW_KEY_Z) document.undo();
        else if (hasControlDown() && key == GLFW.GLFW_KEY_Y) document.redo();
        else if (hasControlDown() && key == GLFW.GLFW_KEY_S) save();
        else return false;
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (!mayDiscard()) return;
        savePreferences();
        minecraft.setScreen(parent);
    }
}
