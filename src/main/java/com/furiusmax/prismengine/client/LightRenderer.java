package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.client.editor.PrismScreenBase;
import com.furiusmax.prismengine.client.shader.IrisCompat;
import com.furiusmax.prismengine.client.shader.WorldCapture;
import com.furiusmax.prismengine.core.PrismDefinition.Channel;
import com.furiusmax.prismengine.core.PrismDefinition.Layer;
import com.furiusmax.prismengine.core.PrismDefinition.Space;
import com.furiusmax.prismengine.core.PrismDefinition.Type;
import com.furiusmax.prismengine.core.SpritePool;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Draws the {@code light} layers over the terrain and entities, found through the depth of the world
 * <p>
 * The lights are not part of the block lighting: nothing is rebuilt, they cost one screen pass for all
 * of them, and they do not cast shadows
 */
public final class LightRenderer {
    public static final int MAX_LIGHTS = 8;
    public static ShaderInstance shader;

    record Light(Vec3 pos, float radius, float r, float g, float b, double distance) {}

    private static final List<Light> LIGHTS = new ArrayList<>();

    private LightRenderer() {}

    public static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        // With a shaderpack only the finished image can be lit
        var stage = IrisCompat.shaderPack() ? RenderLevelStageEvent.Stage.AFTER_LEVEL
                : RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        if (event.getStage() != stage || shader == null
                || mc.screen instanceof PrismScreenBase) return;
        int limit = Math.min(Math.min(MAX_LIGHTS, PrismConfig.QUALITY.get().lights), PrismConfig.DYNAMIC_LIGHTS.get());
        if (limit == 0) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        draw(PrismManager.ACTIVE, limit, event.getProjectionMatrix(), event.getModelViewMatrix(),
                event.getCamera().getPosition(), partial, mc.getMainRenderTarget());
    }

    /** Draws the lights of the editor preview over the depth of its target */
    public static void preview(PrismInstance instance, Matrix4f projection, Matrix4f modelView, Vec3 eye,
                               float partial, RenderTarget target) {
        if (shader != null) draw(List.of(instance), MAX_LIGHTS, projection, modelView, eye, partial, target);
    }

    private static void draw(List<PrismInstance> instances, int limit, Matrix4f projection, Matrix4f modelView,
                             Vec3 eye, float partial, RenderTarget target) {
        collect(instances, eye, partial);
        if (LIGHTS.isEmpty()) return;
        LIGHTS.sort(Comparator.comparingDouble(Light::distance));

        WorldCapture.capture(projection, modelView, eye, target);
        shader.setSampler("DepthSampler", WorldCapture.texture());
        shader.safeGetUniform("InvViewProj").set(WorldCapture.inverse());
        for (int i = 0; i < MAX_LIGHTS; i++) {
            Light light = i < Math.min(limit, LIGHTS.size()) ? LIGHTS.get(i) : null;
            Vec3 pos = light == null ? Vec3.ZERO : light.pos().subtract(eye);
            shader.safeGetUniform("Light" + i).set((float) pos.x, (float) pos.y, (float) pos.z,
                    light == null ? 0 : light.radius());
            shader.safeGetUniform("Color" + i).set(light == null ? 0 : light.r(), light == null ? 0 : light.g(),
                    light == null ? 0 : light.b());
        }
        LIGHTS.clear();

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        // Brightens what is already there, keeping its texture, then adds a faint glow for pitch black places
        quad(2.2f, GlStateManager.SourceFactor.DST_COLOR);
        quad(0.07f, GlStateManager.SourceFactor.ONE);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }

    private static void quad(float strength, GlStateManager.SourceFactor source) {
        shader.safeGetUniform("Strength").set(strength);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        buffer.addVertex(-1, -1, 0);
        buffer.addVertex(1, -1, 0);
        buffer.addVertex(1, 1, 0);
        buffer.addVertex(-1, 1, 0);
        // The blend is set after applying the shader, which would otherwise replace it with its own
        shader.apply();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(source, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        BufferUploader.draw(buffer.buildOrThrow());
        shader.clear();
    }

    /** @return the lights of the given effects, nearest first, for passes that are lit by them */
    static List<Light> gather(List<PrismInstance> instances, Vec3 eye, float partial) {
        collect(instances, eye, partial);
        LIGHTS.sort(Comparator.comparingDouble(Light::distance));
        List<Light> out = List.copyOf(LIGHTS);
        LIGHTS.clear();
        return out;
    }

    private static void collect(List<PrismInstance> instances, Vec3 eye, float partial) {
        LIGHTS.clear();
        for (PrismInstance instance : instances) {
            if (instance.definition == null) continue;
            for (SpritePool pool : instance.pools) {
                if (pool.layer.type() == Type.LIGHT) add(instance, pool, eye, partial);
            }
        }
    }

    private static void add(PrismInstance instance, SpritePool pool, Vec3 eye, float partial) {
        Layer layer = pool.layer;
        float time = instance.cycleTime(partial), progress;
        SpritePool carrier = carrier(instance, layer);
        if (layer.fx().follow() >= 0) {
            // Shines while the particle lives, even after the effect stopped emitting
            if (carrier == null || carrier.count == 0) return;
            progress = Math.min(1, carrier.age[0] / carrier.life(0));
        } else {
            if (!instance.active(layer, time)) return;
            float[] clip = layer.clips()[layer.clipAt(time)];
            float end = Math.min(clip[1], instance.definition.duration());
            progress = Math.max(0, Math.min(1, (time - clip[0]) / Math.max(0.05f, end - clip[0])));
        }
        int color = SpritePool.colorAt(layer.colors(), progress);
        float strength = (color >>> 24) / 255f * layer.fx().intensity() * layer.value(Channel.ALPHA, time);
        float flicker = layer.extra().flicker();
        if (flicker > 0) {
            double t = (instance.age + partial / 20) * flicker + (instance.seed & 255);
            strength *= (float) (0.85 + 0.09 * Math.sin(t * 2.4) + 0.06 * Math.sin(t * 5.7));
        }
        float[] radius = layer.extra().radius();
        float reach = (radius[0] + (radius[1] - radius[0]) * progress) * layer.value(Channel.SIZE, time);
        if (strength <= 0.01f || reach <= 0.1f) return;
        Vec3 pos = carrier == null ? instance.emitter(pool, partial, 1)
                : new Vec3(lerp(carrier, 0, partial), lerp(carrier, 1, partial), lerp(carrier, 2, partial));
        // A gust sways the glow along with the particles around it, and dims it for a moment
        if (!PrismWind.BLOWING.isEmpty()) {
            float[] parted = new float[3];
            double open = PrismWind.part(instance, layer, pos.x, pos.y, pos.z, 0.25f, partial, parted);
            pos = pos.add(parted[0] * 0.6, parted[1] * 0.6, parted[2] * 0.6);
            strength *= (float) (1 - 0.4 * open);
        }
        double distance = pos.distanceTo(eye);
        if (distance - reach > 64) return;
        LIGHTS.add(new Light(pos, reach, (color >> 16 & 255) / 255f * strength,
                (color >> 8 & 255) / 255f * strength, (color & 255) / 255f * strength, distance));
    }

    /** @return the particle layer carrying a light, only world space ones keep world positions */
    private static SpritePool carrier(PrismInstance instance, Layer light) {
        int index = light.fx().follow();
        if (index < 0 || index >= instance.pools.length) return null;
        SpritePool pool = instance.pools[index];
        return pool.layer.type() == Type.SPRITES && pool.layer.space() == Space.WORLD && !pool.viewSpace ? pool : null;
    }

    private static double lerp(SpritePool pool, int axis, float partial) {
        return pool.prev[axis] + (pool.pos[axis] - pool.prev[axis]) * partial;
    }
}
