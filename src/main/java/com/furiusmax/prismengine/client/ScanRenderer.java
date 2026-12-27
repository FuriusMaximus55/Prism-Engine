package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.client.editor.PrismScreenBase;
import com.furiusmax.prismengine.client.shader.WorldCapture;
import com.furiusmax.prismengine.core.PrismDefinition.Layer;
import com.furiusmax.prismengine.core.PrismDefinition.Type;
import com.furiusmax.prismengine.core.SpritePool;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.util.List;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Draws the {@code scan} layers: a wave lighting up the terrain as it travels, found through the depth
 * of the world so it wraps around every block and entity
 */
public final class ScanRenderer {
    public static ShaderInstance shader;

    private ScanRenderer() {}

    public static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || shader == null
                || mc.screen instanceof PrismScreenBase) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        draw(PrismManager.ACTIVE, event.getProjectionMatrix(), event.getModelViewMatrix(),
                event.getCamera().getPosition(), partial, mc.getMainRenderTarget());
    }

    /** Draws the waves of the editor preview over the depth of its target */
    public static void preview(PrismInstance instance, Matrix4f projection, Matrix4f modelView, Vec3 eye,
                               float partial, RenderTarget target) {
        if (shader != null) draw(List.of(instance), projection, modelView, eye, partial, target);
    }

    private static void draw(List<PrismInstance> instances, Matrix4f projection, Matrix4f modelView, Vec3 eye,
                             float partial, RenderTarget target) {
        boolean drawing = false;
        for (PrismInstance instance : instances) {
            if (instance.definition == null) continue;
            for (int i = 0; i < instance.pools.length; i++) {
                Layer layer = instance.pools[i].layer;
                if (layer.type() != Type.SCAN) continue;
                Vec3 center = instance.wave(i);
                float progress = (instance.cycleTime(partial) - layer.clips()[0][0]) / layer.life();
                if (center == null || progress < 0 || progress >= 1) continue;
                if (!drawing) {
                    begin(projection, modelView, eye, target);
                    drawing = true;
                }
                draw(layer, center.subtract(eye), progress);
            }
        }
        if (drawing) end();
    }

    private static void begin(Matrix4f projection, Matrix4f modelView, Vec3 eye, RenderTarget target) {
        WorldCapture.capture(projection, modelView, eye, target);
        float[] camera = WorldCapture.camera();
        shader.setSampler("DepthSampler", WorldCapture.texture());
        shader.safeGetUniform("InvViewProj").set(WorldCapture.inverse());
        shader.safeGetUniform("CameraPos").set(camera[0], camera[1], camera[2]);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
    }

    private static void draw(Layer layer, Vec3 center, float progress) {
        // Fast at first, then slowing down
        float eased = 1 - (1 - progress) * (1 - progress);
        float[] radius = layer.extra().radius(), width = layer.extra().width();
        int color = SpritePool.colorAt(layer.colors(), progress);
        float strength = (color >>> 24) / 255f * (0.8f + layer.glow() * 0.4f);
        shader.safeGetUniform("Center").set((float) center.x, (float) center.y, (float) center.z);
        shader.safeGetUniform("Radius").set(radius[0] + (radius[1] - radius[0]) * eased);
        shader.safeGetUniform("Trail").set(Math.max(0.1f, width[0] + (width[1] - width[0]) * progress));
        shader.safeGetUniform("Grid").set(layer.extra().grid());
        shader.safeGetUniform("Color").set((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f,
                (color & 255) / 255f, strength);
        RenderSystem.setShader(() -> shader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        buffer.addVertex(-1, -1, 0);
        buffer.addVertex(1, -1, 0);
        buffer.addVertex(1, 1, 0);
        buffer.addVertex(-1, 1, 0);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void end() {
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }
}
