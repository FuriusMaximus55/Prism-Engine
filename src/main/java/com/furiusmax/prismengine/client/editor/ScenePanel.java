package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.client.PrismLibrary;
import com.furiusmax.prismengine.core.shader.ShaderGraph;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Floating window choosing what the viewport shows: the caster, a block or an item, its material and the
 * animation of the player
 */
final class ScenePanel {
    private static final int WIDTH = 176, ROWS = 9;
    private static final String NONE = "none";

    /** The list being picked from, {@code null} while the settings show */
    private enum Picking { BLOCK, ITEM, ENTITY, HELD }

    private final EditorUi ui;
    private Picking picking;
    private String filter = "";
    private int scroll;
    private int left, top, height;
    boolean open;
    /** Opened only to pick from a list, closing once picked */
    private boolean listOnly;
    /** Set by editors that choose the animation or the material themselves */
    boolean withAnimation = true, withShader = true, withSources = true;
    /** Runs after anything changes */
    Runnable changed = () -> {};

    ScenePanel(EditorUi ui) {
        this.ui = ui;
    }

    void toggle() {
        picker = null;
        open = !open;
        picking = null;
        listOnly = false;
    }

    /** Receiver of an item picked for something other than the scene */
    private java.util.function.Consumer<ResourceLocation> picker;

    /** Opens the list of items for the caller */
    void pickItem(java.util.function.Consumer<ResourceLocation> receiver) {
        choose(SceneSettings.Source.ITEM);
        picker = receiver;
    }

    /** Opens straight on the list of blocks, items or entities of a subject */
    void choose(SceneSettings.Source source) {
        picker = null;
        picking = switch (source) {
            case BLOCK -> Picking.BLOCK;
            case ITEM -> Picking.ITEM;
            case ENTITY -> Picking.ENTITY;
            case PLAYER -> Picking.HELD;
        };
        filter = "";
        scroll = 0;
        open = true;
        listOnly = true;
    }

    /** @return whether the wheel was used by the panel */
    boolean wheel(double x, double y, double amount) {
        if (!open || x < left || x >= left + WIDTH || y < top || y >= top + height) return false;
        scroll = Math.max(0, scroll - (int) Math.signum(amount) * 3);
        return true;
    }

    /** Draws it against the top right corner of the area */
    void draw(int areaX, int areaY, int areaWidth, int areaHeight) {
        if (!open) return;
        left = areaX + Math.max(0, areaWidth - WIDTH - 5);
        top = areaY + 18;
        height = picking != null ? ROW * (ROWS + 2) + 6 : ROW * rows() + 6;
        ui.g.fill(left - 1, top - 1, left + WIDTH + 1, top + height + 1, LINE);
        ui.g.fill(left, top, left + WIDTH, top + height, 0xF01B1B22);
        ui.zone(left, top, WIDTH, height, () -> {});
        if (picking != null) list(left + 3, top + 3, WIDTH - 6);
        else settings(left + 3, top + 3, WIDTH - 6);
    }

    private int rows() {
        // Title, what the player holds and the arms
        if (!withSources) return 3;
        int rows = SceneSettings.visible ? 3 : 2;
        if (SceneSettings.visible) {
            if (SceneSettings.source == SceneSettings.Source.PLAYER) rows += withAnimation ? 2 : 1;
            if (withShader) rows++;
        }
        return rows;
    }

    private void settings(int x, int y, int w) {
        ui.text(withSources ? "Scene" : "Player", x + 2, y + 2, TEXT);
        if (!withSources) {
            y += ROW;
            chooser(x, y, w, "Holds", SceneSettings.held, Picking.HELD);
            arms(x, y + ROW, w);
            return;
        }
        ui.button(x + w - 40, y, 40, SceneSettings.visible ? "On" : "Off", SceneSettings.visible, () -> {
            SceneSettings.visible = !SceneSettings.visible;
            changed.run();
        });
        y += ROW;
        if (!SceneSettings.visible) {
            ui.text("Only a grid is shown", x + 2, y + 2, DIM);
            return;
        }
        int bw = w / 4;
        SceneSettings.Source[] sources = SceneSettings.Source.values();
        String[] names = {"Player", "Entity", "Block", "Item"};
        for (int i = 0; i < sources.length; i++) {
            SceneSettings.Source source = sources[i];
            ui.button(x + i * bw, y, bw - 1, names[i], SceneSettings.source == source, () -> {
                SceneSettings.source = source;
                changed.run();
            });
        }
        y += ROW;
        switch (SceneSettings.source) {
            case PLAYER -> chooser(x, y, w, "Holds", SceneSettings.held, Picking.HELD);
            case ENTITY -> chooser(x, y, w, "Entity", SceneSettings.entity, Picking.ENTITY);
            case BLOCK -> chooser(x, y, w, "Block", SceneSettings.block, Picking.BLOCK);
            case ITEM -> chooser(x, y, w, "Item", SceneSettings.item, Picking.ITEM);
        }
        y += ROW;
        if (SceneSettings.source == SceneSettings.Source.PLAYER) {
            arms(x, y, w);
            y += ROW;
        }
        if (!SceneSettings.visible) return;
        if (withShader) {
            List<String> shaders = new ArrayList<>(List.of(NONE));
            for (ResourceLocation id : PrismLibrary.INSTANCE.shaderIds()) {
                if (PrismLibrary.INSTANCE.shaderKind(id) == ShaderGraph.Kind.MATERIAL) shaders.add(id.toString());
            }
            labelled(x, y, w, "Shader", "scene.shader",
                    SceneSettings.shader == null ? NONE : SceneSettings.shader.toString(), shaders, value -> {
                        SceneSettings.shader = value.equals(NONE) ? null : ResourceLocation.parse(value);
                        changed.run();
                    });
            y += ROW;
        }
        if (withAnimation && SceneSettings.source == SceneSettings.Source.PLAYER) {
            List<String> animations = new ArrayList<>(List.of(NONE));
            EditorFiles.list(".prismanim").forEach(id -> animations.add(id.toString()));
            labelled(x, y, w, "Anim", "scene.animation",
                    SceneSettings.animation == null ? NONE : SceneSettings.animation.toString(), animations, value -> {
                        SceneSettings.animation = value.equals(NONE) ? null : ResourceLocation.parse(value);
                        changed.run();
                    });
        }
    }

    private void arms(int x, int y, int w) {
        ui.text("Arms", x + 2, y + 3, DIM);
        int bw = (w - 38) / 3;
        SceneSettings.Arms[] values = SceneSettings.Arms.values();
        String[] names = {"Skin", "Wide", "Slim"};
        for (int i = 0; i < values.length; i++) {
            SceneSettings.Arms value = values[i];
            ui.button(x + 38 + i * bw, y, bw - 1, names[i], SceneSettings.arms == value, () -> {
                SceneSettings.arms = value;
                changed.run();
            });
        }
    }

    private void labelled(int x, int y, int w, String label, String key, String current, List<String> values,
                          java.util.function.Consumer<String> pick) {
        ui.text(label, x + 2, y + 3, DIM);
        ui.dropdown(x + 38, y, w - 38, key, current, values, Collections.nCopies(values.size(), ""), pick);
    }

    private void chooser(int x, int y, int w, String label, ResourceLocation current, Picking what) {
        ui.text(label, x + 2, y + 3, DIM);
        ui.button(x + 38, y, w - 38, current.getPath(), false, () -> {
            picking = what;
            filter = "";
            scroll = 0;
        });
    }

    private void list(int x, int y, int w) {
        String typed = ui.typing("scene.search");
        String text = (typed != null ? typed : filter).toLowerCase(Locale.ROOT);
        ui.textBox(x, y, w - 18, "scene.search", filter.isEmpty() && typed == null ? "Search..." : filter, value -> {
            filter = value.equals("Search...") ? "" : value;
            scroll = 0;
        });
        ui.button(x + w - 16, y, 16, "X", false, this::leaveList);
        y += ROW;

        var keys = switch (picking) {
            case BLOCK -> BuiltInRegistries.BLOCK.keySet();
            case ENTITY -> BuiltInRegistries.ENTITY_TYPE.keySet();
            case ITEM, HELD -> BuiltInRegistries.ITEM.keySet();
        };
        String needle = text.equals("search...") ? "" : text;
        List<ResourceLocation> found = new ArrayList<>();
        for (ResourceLocation id : keys) if (id.toString().contains(needle)) found.add(id);
        Collections.sort(found);
        scroll = Math.max(0, Math.min(scroll, found.size() - ROWS));
        Picking kind = picking;
        for (int i = 0; i < ROWS && scroll + i < found.size(); i++) {
            ResourceLocation id = found.get(scroll + i);
            int row = y + i * ROW;
            if (ui.hover(x, row, w, ROW)) ui.g.fill(x, row, x + w, row + ROW, HOVER);
            ItemStack icon = switch (kind) {
                case BLOCK -> new ItemStack(BuiltInRegistries.BLOCK.get(id));
                case ITEM, HELD -> new ItemStack(BuiltInRegistries.ITEM.get(id));
                case ENTITY -> ItemStack.EMPTY;
            };
            if (!icon.isEmpty()) {
                ui.g.pose().pushPose();
                ui.g.pose().translate(x + 1, row + 1, 0);
                ui.g.pose().scale(0.75f, 0.75f, 0.75f);
                ui.g.renderItem(icon, 0, 0);
                ui.g.pose().popPose();
            }
            String name = id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
            ui.text(ui.fit(name, w - 20), x + 17, row + 3, TEXT);
            ui.zone(x, row, w, ROW, () -> pick(kind, id));
        }
        ui.text(found.size() + " found, scroll for more", x + 2, y + ROWS * ROW + 3, DIM);
    }

    private void pick(Picking kind, ResourceLocation id) {
        if (picker != null) {
            picker.accept(id);
            picker = null;
            leaveList();
            return;
        }
        switch (kind) {
            case BLOCK -> SceneSettings.block = id;
            case ITEM -> SceneSettings.item = id;
            case ENTITY -> SceneSettings.entity = id;
            case HELD -> SceneSettings.held = id;
        }
        leaveList();
        changed.run();
    }

    private void leaveList() {
        picking = null;
        if (listOnly) open = false;
        listOnly = false;
    }
}
