package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.client.editor.PrismScreenBase;
import com.furiusmax.prismengine.client.shader.WorldCapture;
import com.furiusmax.prismengine.core.PrismDefinition.Channel;
import com.furiusmax.prismengine.core.PrismDefinition.Layer;
import com.furiusmax.prismengine.core.PrismDefinition.Type;
import com.furiusmax.prismengine.core.PrismDefinition.Warp;
import com.furiusmax.prismengine.core.SpritePool;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Draws the {@code distort} layers: shockwaves, heat and lenses that bend the image behind them
 * <p>
 * The finished world is copied once and each distortion redraws its area of the screen from that copy
 */
public final class DistortRenderer {
    private static final int MAX = 8;
    public static ShaderInstance shader;
    private static TextureTarget scene;

    private record Bend(Vec3 pos, float radius, float strength, float thickness, Warp warp, float time,
                        double distance) {}

    private static final List<Bend> BENDS = new ArrayList<>();

    private DistortRenderer() {}

    public static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || shader == null
                || mc.screen instanceof PrismScreenBase || !PrismConfig.QUALITY.get().distortion) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        draw(PrismManager.ACTIVE, event.getProjectionMatrix(), event.getModelViewMatrix(),
                event.getCamera().getPosition(), partial, mc.getMainRenderTarget());
    }

    /** Bends the image of the editor preview */
    public static void preview(PrismInstance instance, Matrix4f projection, Matrix4f modelView, Vec3 eye,
                               float partial, RenderTarget target) {
        if (shader != null) draw(List.of(instance), projection, modelView, eye, partial, target);
    }

    private static void draw(List<PrismInstance> instances, Matrix4f projection, Matrix4f modelView, Vec3 eye,
                             float partial, RenderTarget target) {
        BENDS.clear();
        for (PrismInstance instance : instances) {
            if (instance.definition == null) continue;
            for (int i = 0; i < instance.pools.length; i++) {
                if (instance.pools[i].layer.type() == Type.DISTORT) add(instance, i, eye, partial);
            }
        }
        if (BENDS.isEmpty()) return;
        BENDS.sort(Comparator.comparingDouble(Bend::distance));

        copy(target);
        WorldCapture.capture(projection, modelView, eye, target);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        // Farthest first, so the nearest one ends on top
        for (int i = Math.min(MAX, BENDS.size()) - 1; i >= 0; i--) quad(BENDS.get(i), projection, modelView, eye);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        BENDS.clear();
    }

    private static void add(PrismInstance instance, int index, Vec3 eye, float partial) {
        SpritePool pool = instance.pools[index];
        Layer layer = pool.layer;
        Warp warp = layer.fx().warp();
        float time = instance.cycleTime(partial), progress, strength = layer.fx().strength();
        float[] radius = layer.extra().radius();
        float reach;
        Vec3 pos;
        if (warp == Warp.WAVE) {
            // One wave per clip, its center stays where it started
            pos = instance.center(index);
            float since = time - layer.clips()[0][0];
            if (pos == null || since < 0 || since >= layer.life()) return;
            progress = since / layer.life();
            float eased = 1 - (1 - progress) * (1 - progress);
            reach = radius[0] + (radius[1] - radius[0]) * eased;
            strength *= 1 - progress;
        } else {
            if (!instance.active(layer, time)) return;
            float[] clip = layer.clips()[layer.clipAt(time)];
            float end = Math.min(clip[1], instance.definition.duration());
            progress = Math.max(0, Math.min(1, (time - clip[0]) / Math.max(0.05f, end - clip[0])));
            reach = radius[0] + (radius[1] - radius[0]) * progress;
            // Effects that loop stay steady, the rest ease in and out
            if (!instance.definition.loop()) {
                strength *= Math.max(0, Math.min(1, Math.min(time - clip[0], end - time) / 0.2f));
            }
            pos = instance.emitter(pool, partial, 1);
        }
        strength *= layer.value(Channel.ALPHA, time);
        reach *= layer.value(Channel.SIZE, time);
        double distance = pos.distanceTo(eye);
        if (strength <= 0.01f || reach <= 0.05f || distance > 96) return;
        float thickness = layer.extra().width()[0];
        BENDS.add(new Bend(pos, reach, strength, thickness, warp, instance.age + partial / 20, distance));
    }

    private static void copy(RenderTarget main) {
        if (scene == null || scene.width != main.width || scene.height != main.height) {
            if (scene != null) scene.destroyBuffers();
            scene = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            scene.setFilterMode(GL11.GL_LINEAR);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, scene.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(true);
    }

    private static void quad(Bend bend, Matrix4f projection, Matrix4f modelView, Vec3 eye) {
        Vec3 offset = bend.pos().subtract(eye);
        Vector4f view = modelView.transform(new Vector4f((float) offset.x, (float) offset.y, (float) offset.z, 1));
        // Behind the camera, or so close that the circle has no meaning
        if (view.z > -0.3f) return;
        float depth = -view.z;
        Vector4f clip = projection.transform(new Vector4f(view));
        float x = clip.x / clip.w, y = clip.y / clip.w;
        float width = bend.radius() * projection.m00() / depth, height = bend.radius() * projection.m11() / depth;
        float left = Math.max(-1, x - width), right = Math.min(1, x + width);
        float bottom = Math.max(-1, y - height), top = Math.min(1, y + height);
        if (left >= right || bottom >= top) return;

        shader.setSampler("SceneSampler", scene.getColorTextureId());
        shader.setSampler("DepthSampler", WorldCapture.texture());
        shader.safeGetUniform("InvViewProj").set(WorldCapture.inverse());
        shader.safeGetUniform("Area").set(x * 0.5f + 0.5f, y * 0.5f + 0.5f, width * 0.5f, height * 0.5f);
        shader.safeGetUniform("Bend").set(bend.strength(), bend.thickness(), bend.warp().ordinal(), bend.time());
        shader.safeGetUniform("Range").set((float) bend.distance(), bend.radius());

        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        buffer.addVertex(left, bottom, 0);
        buffer.addVertex(right, bottom, 0);
        buffer.addVertex(right, top, 0);
        buffer.addVertex(left, top, 0);
        shader.apply();
        RenderSystem.disableBlend();
        BufferUploader.draw(buffer.buildOrThrow());
        shader.clear();
    }
}
