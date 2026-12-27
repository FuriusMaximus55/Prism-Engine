package com.furiusmax.prismengine.client.editor;

import net.minecraft.resources.ResourceLocation;

/**
 * What the editor viewports show, shared by the three editors so it is chosen only once
 */
final class SceneSettings {
    /** Width of the arms of the player model, {@code AUTO} following the skin */
    enum Arms { AUTO, WIDE, SLIM }

    static Arms arms = Arms.AUTO;

    /** Who or what the effect comes out of */
    enum Source { PLAYER, ENTITY, BLOCK, ITEM }

    static boolean visible = true;
    static Source source = Source.PLAYER;
    static ResourceLocation block = ResourceLocation.withDefaultNamespace("stone");
    static ResourceLocation item = ResourceLocation.withDefaultNamespace("iron_sword");
    static ResourceLocation entity = ResourceLocation.withDefaultNamespace("zombie");
    /** Held by the weapon hand of the player, {@code minecraft:air} for nothing */
    static ResourceLocation held = ResourceLocation.withDefaultNamespace("iron_sword");
    /** Material put on the subject, {@code null} for none */
    static ResourceLocation shader;
    /** Animation the player performs in the effect editor, {@code null} to just raise the arm */
    static ResourceLocation animation;

    private SceneSettings() {}
}
