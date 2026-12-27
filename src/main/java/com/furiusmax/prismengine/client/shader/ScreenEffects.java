package com.furiusmax.prismengine.client.shader;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Applies a screen shader graph over everything the player sees, below the HUD
 * <p>
 * This is also the entry point for other mods: {@link #set} and {@link #clear}
 */
public final class ScreenEffects {
    private static ResourceLocation active;
    private static TextureTarget copy, history;
    private static ResourceLocation remembered;

    /** Shaders asked for by the screen layers of running effects, with the time each request lapses */
    private static final Map<ResourceLocation, Long> PULSES = new LinkedHashMap<>();

    private ScreenEffects() {}

    /** Keeps a screen shader on for a moment, called every tick by a screen layer that is playing */
    public static void pulse(ResourceLocation shader) {
        PULSES.put(shader, System.currentTimeMillis() + 120);
    }

    /** @return whether any screen shader is on */
    public static boolean busy() {
        return active != null || !PULSES.isEmpty();
    }

    public static void set(ResourceLocation shader) {
        active = shader;
    }

    public static void clear() {
        active = null;
        remembered = null;
        PULSES.clear();
    }

    public static ResourceLocation active() {
        return active;
    }

    public static void apply() {
        long now = System.currentTimeMillis();
        PULSES.values().removeIf(until -> until < now);
        if (active != null) apply(active);
        for (ResourceLocation shader : PULSES.keySet()) {
            if (!shader.equals(active)) apply(shader);
        }
    }

    private static void apply(ResourceLocation active) {
        var ready = ShaderPrograms.get(active, ShaderPrograms.Stage.SCREEN);
        if (ready == null) return;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        copy = capture(main, copy);
        main.bindWrite(true);
        // The first frame of an effect has nothing to remember yet
        boolean fresh = history == null || !active.equals(remembered)
                || history.width != main.width || history.height != main.height;
        ShaderPrograms.fullscreen(ready, copy.getColorTextureId(), 0xFFFFFF,
                fresh ? copy.getColorTextureId() : history.getColorTextureId());
        if (ready.graph().source().contains("texture(History")) {
            history = capture(main, history);
            remembered = active;
        }
    }

    /**
     * @param into buffer to reuse, replaced when its size no longer matches
     * @return a copy of the color of {@code from}
     */
    public static TextureTarget capture(RenderTarget from, TextureTarget into) {
        if (into == null || into.width != from.width || into.height != from.height) {
            if (into != null) into.destroyBuffers();
            into = new TextureTarget(from.width, from.height, false, Minecraft.ON_OSX);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, into.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, into.width, into.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        from.bindWrite(true);
        return into;
    }
}
