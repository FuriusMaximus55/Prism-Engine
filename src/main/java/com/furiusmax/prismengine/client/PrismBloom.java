package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.core.PrismDefinition.GlowRadius;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.furiusmax.prismengine.client.PrismProfiler.Stage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;

/**
 * Bloom restricted to effect layers
 * <p>
 * Glowing layers are drawn into a half resolution buffer, downsampled, blurred and added back.
 * {@link GlowRadius} picks which mip levels contribute
 */
public final class PrismBloom {
    private static final float STRENGTH = 1.6f;

    public static boolean active = true;
    public static ShaderInstance blur, glowShader;
    /** Inputs of the manual depth test, valid between {@code begin} and {@code end} */
    static int sceneDepth;
    /** Copy of the world depth taken before effects wrote theirs, zero to read the target itself */
    static int worldDepth;
    static float targetWidth, targetHeight;

    private static TextureTarget source, sum, quarterA, quarterB, eighthA, eighthB, smallA, smallB;
    private static int width, height;

    static boolean enabled() {
        return active && blur != null && glowShader != null && PrismConfig.QUALITY.get().bloom;
    }

    /**
     * Prepares the shared buffers
     * <p>
     * The world depth is sampled straight from the main target instead of being copied
     *
     * @param main target receiving the glow
     * @param useWorldDepth whether world geometry occludes the glow
     */
    static void begin(RenderTarget main, boolean useWorldDepth) {
        resize(main);
        PrismProfiler.push(Stage.SETUP);
        sum.clear(Minecraft.ON_OSX);
        PrismProfiler.pop();
        int world = worldDepth != 0 ? worldDepth : main.getDepthTextureId();
        // Only the pass that follows may use the copy
        worldDepth = 0;
        sceneDepth = useWorldDepth ? world : 0;
        targetWidth = source.width;
        targetHeight = source.height;
        glowShader.setSampler("SceneDepth", world);
        glowShader.safeGetUniform("TargetSize").set((float) source.width, (float) source.height);
        glowShader.safeGetUniform("DepthTest").set(useWorldDepth ? 1f : 0f);
    }

    /**
     * Draws one radius group and accumulates its blur in the low resolution sum buffer
     */
    static void apply(GlowRadius radius, Runnable drawGlow) {
        PrismProfiler.push(Stage.GLOW_DRAW);
        source.bindWrite(true);
        RenderSystem.clearColor(0, 0, 0, 0);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        drawGlow.run();
        PrismProfiler.pop();

        PrismProfiler.push(Stage.BLUR);
        fullscreenState();
        pass(source, quarterA, 0, 0, 1);
        if (radius != GlowRadius.WIDE) blur(quarterA, quarterB);
        if (radius != GlowRadius.TIGHT) {
            pass(quarterA, eighthA, 0, 0, 1);
            blur(eighthA, eighthB);
        }
        if (radius == GlowRadius.WIDE) {
            pass(eighthA, smallA, 0, 0, 1);
            blur(smallA, smallB);
        }

        additive();
        if (radius != GlowRadius.WIDE) pass(quarterA, sum, 0, 0, 1);
        if (radius != GlowRadius.TIGHT) pass(eighthA, sum, 0, 0, 1);
        if (radius == GlowRadius.WIDE) pass(smallA, sum, 0, 0, 1);
        PrismProfiler.pop();
    }

    /**
     * Adds every accumulated group to the screen with a single full resolution pass
     */
    static void end(RenderTarget main) {
        PrismProfiler.push(Stage.COMPOSITE);
        fullscreenState();
        additive();
        pass(sum, main, 0, 0, STRENGTH);

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        main.bindWrite(true);
        PrismProfiler.pop();
    }

    private static void fullscreenState() {
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
    }

    private static void additive() {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
    }

    /**
     * Separable gaussian blur, the result ends up back in {@code target}
     */
    private static void blur(TextureTarget target, TextureTarget swap) {
        pass(target, swap, 1f / target.width, 0, 1);
        pass(swap, target, 0, 1f / target.height, 1);
    }

    private static void pass(RenderTarget from, RenderTarget to, float dx, float dy, float strength) {
        to.bindWrite(true);
        blur.setSampler("DiffuseSampler", from.getColorTextureId());
        blur.safeGetUniform("Dir").set(dx, dy);
        blur.safeGetUniform("Intensity").set(strength);
        RenderSystem.setShader(() -> blur);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        buffer.addVertex(-1, -1, 0);
        buffer.addVertex(1, -1, 0);
        buffer.addVertex(1, 1, 0);
        buffer.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void resize(RenderTarget main) {
        if (source != null && width == main.width && height == main.height) return;
        if (source != null) {
            for (TextureTarget t : new TextureTarget[] {source, sum, quarterA, quarterB, eighthA, eighthB, smallA, smallB}) {
                t.destroyBuffers();
            }
        }
        width = main.width;
        height = main.height;
        source = target(2, false);
        sum = target(4, false);
        quarterA = target(4, false);
        quarterB = target(4, false);
        eighthA = target(8, false);
        eighthB = target(8, false);
        smallA = target(16, false);
        smallB = target(16, false);
    }

    private static TextureTarget target(int divisor, boolean depth) {
        TextureTarget t = new TextureTarget(Math.max(1, width / divisor), Math.max(1, height / divisor),
                depth, Minecraft.ON_OSX);
        t.setClearColor(0, 0, 0, 0);
        t.setFilterMode(GL11.GL_LINEAR);
        return t;
    }
}
