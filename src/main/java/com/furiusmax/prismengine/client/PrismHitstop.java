package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.PrismConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * Holds the picture of the world for an instant when a blow lands. Only what is on screen stops: the game,
 * the server and the other players go on
 */
public final class PrismHitstop {
    private static final long GAP_NANOS = 150_000_000L;
    private static RenderTarget held;
    private static long start, until;
    private static boolean captured;

    private PrismHitstop() {}

    /** @param seconds how long the picture stays still, stops in quick succession are ignored */
    static void freeze(float seconds) {
        long now = System.nanoTime();
        if (seconds <= 0 || !PrismConfig.HITSTOP.get() || now < until + GAP_NANOS) return;
        start = now;
        until = now + (long) (seconds * 1e9);
        captured = false;
    }

    static void clear() {
        until = 0;
        captured = false;
    }

    /** Runs before the interface is drawn, when the world and the hand are complete */
    public static void render(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        if (now >= until || now < start || mc.screen != null) return;
        RenderTarget main = mc.getMainRenderTarget();
        if (held == null || held.width != main.width || held.height != main.height) {
            if (held != null) held.destroyBuffers();
            held = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            captured = false;
        }
        if (captured) copy(held, main);
        else copy(main, held);
        captured = true;
        main.bindWrite(false);
    }

    private static void copy(RenderTarget from, RenderTarget to) {
        GlStateManager._glBindFramebuffer(0x8CA8, from.frameBufferId);
        GlStateManager._glBindFramebuffer(0x8CA9, to.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, to.width, to.height, 0x4000, 0x2600);
        GlStateManager._glBindFramebuffer(0x8D40, 0);
    }
}
