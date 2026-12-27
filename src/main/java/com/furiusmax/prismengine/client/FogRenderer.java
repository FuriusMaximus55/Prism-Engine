package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.client.editor.PrismScreenBase;
import com.furiusmax.prismengine.client.shader.WorldCapture;
import com.furiusmax.prismengine.core.FogSight;
import com.furiusmax.prismengine.core.Gust;
import com.furiusmax.prismengine.core.PrismDefinition.Channel;
import com.furiusmax.prismengine.core.PrismDefinition.Fog;
import com.furiusmax.prismengine.core.PrismDefinition.Layer;
import com.furiusmax.prismengine.core.PrismDefinition.Type;
import com.furiusmax.prismengine.core.PrismDefinition.Volume;
import com.furiusmax.prismengine.core.Quality;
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
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

/**
 * Draws the {@code fog} layers by walking a ray through each volume
 * <p>
 * The rays are computed on a smaller image, stopping at the depth of the world, which is then laid over
 * the screen taking care not to bleed around the edges of what stands in front
 */
public final class FogRenderer {
    private static final int MAX_LIGHTS = 4;
    /** World positions of the noise repeat this often, to keep float precision */
    private static final double WRAP = 4096;

    public static ShaderInstance shader, composite;
    private static TextureTarget low;

    private record Cloud(Vec3 pos, Fog fog, float radius, float half, int color, float strength, float light,
                         float time, double distance, PrismInstance instance, Layer layer, float partial) {}

    private static final List<Cloud> CLOUDS = new ArrayList<>();

    private FogRenderer() {}

    public static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        // After the clouds, whose depth then stops the rays like any other surface
        var stage = PrismRenderer.drawsLast() ? RenderLevelStageEvent.Stage.AFTER_LEVEL
                : RenderLevelStageEvent.Stage.AFTER_WEATHER;
        if (event.getStage() != stage || shader == null || composite == null
                || mc.screen instanceof PrismScreenBase) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        draw(PrismManager.ACTIVE, event.getProjectionMatrix(), event.getModelViewMatrix(),
                event.getCamera().getPosition(), partial, mc.getMainRenderTarget());
    }

    /** Draws the fog of the editor preview over the depth of its target */
    public static void preview(PrismInstance instance, Matrix4f projection, Matrix4f modelView, Vec3 eye,
                               float partial, RenderTarget target) {
        if (shader != null && composite != null) draw(List.of(instance), projection, modelView, eye, partial, target);
    }

    private static void draw(List<PrismInstance> instances, Matrix4f projection, Matrix4f modelView, Vec3 eye,
                             float partial, RenderTarget target) {
        CLOUDS.clear();
        for (PrismInstance instance : instances) {
            if (instance.definition == null) continue;
            for (SpritePool pool : instance.pools) {
                if (pool.layer.type() == Type.FOG) add(instance, pool, eye, partial);
            }
        }
        if (CLOUDS.isEmpty()) return;
        CLOUDS.sort(Comparator.comparingDouble(Cloud::distance));
        Quality quality = PrismConfig.QUALITY.get();
        List<LightRenderer.Light> lights = LightRenderer.gather(instances, eye, partial);

        WorldCapture.capture(projection, modelView, eye, target);
        prepare(target.width / quality.fogDivisor, target.height / quality.fogDivisor);

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        // Farthest first, the nearer volumes cover them
        int drawn = Math.min(quality.fogVolumes, CLOUDS.size());
        int samples = quality.fogSamples(drawn);
        for (int i = drawn - 1; i >= 0; i--) {
            march(CLOUDS.get(i), lights, quality, samples, projection, modelView, eye);
        }
        CLOUDS.clear();

        target.bindWrite(true);
        composite.setSampler("FogSampler", low.getColorTextureId());
        composite.setSampler("DepthSampler", WorldCapture.texture());
        composite.safeGetUniform("InvViewProj").set(WorldCapture.inverse());
        composite.safeGetUniform("FogSize").set((float) low.width, (float) low.height);
        quad(composite, -1, -1, 1, 1);

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }

    private static void prepare(int width, int height) {
        width = Math.max(1, width);
        height = Math.max(1, height);
        if (low == null || low.width != width || low.height != height) {
            if (low != null) low.destroyBuffers();
            low = new TextureTarget(width, height, false, Minecraft.ON_OSX);
            low.setFilterMode(GL11.GL_NEAREST);
        }
        low.bindWrite(true);
        RenderSystem.clearColor(0, 0, 0, 0);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
    }

    /** The volumes of this frame, for what has to know how buried in fog it is before the fog itself is drawn */
    private static final List<Cloud> COVER = new ArrayList<>();
    private static Vec3 surveyEye = Vec3.ZERO;

    /** Looks up where the fog is this frame */
    static void survey(List<PrismInstance> instances, Vec3 eye, float partial) {
        CLOUDS.clear();
        for (PrismInstance instance : instances) {
            if (instance.definition == null) continue;
            for (SpritePool pool : instance.pools) {
                if (pool.layer.type() == Type.FOG) add(instance, pool, eye, partial);
            }
        }
        COVER.clear();
        COVER.addAll(CLOUDS);
        CLOUDS.clear();
        surveyEye = eye;
    }

    /** @return whether {@link #cover} can return anything but zero this frame */
    static boolean foggy() {
        return !COVER.isEmpty();
    }

    /**
     * @param x world position of a point of the scene
     * @return how much the fog found by {@link #survey} hides it from the camera, from 0 to 1
     */
    static float cover(double x, double y, double z) {
        float clear = 1;
        for (int i = 0; i < COVER.size(); i++) {
            Cloud cloud = COVER.get(i);
            Fog fog = cloud.fog();
            Vec3 at = cloud.pos();
            float opacity = FogSight.opacity(fog.volume(), cloud.radius(), cloud.half(), fog.softness(), fog.noise(),
                    fog.density(), surveyEye.x - at.x, surveyEye.y - at.y, surveyEye.z - at.z,
                    x - at.x, y - at.y, z - at.z,
                    PrismWind.BLOWING.isEmpty() ? null : (px, py, pz) -> kept(cloud, px + at.x, py + at.y, pz + at.z));
            clear *= 1 - opacity * (cloud.color() >>> 24) / 255f * cloud.strength();
        }
        return 1 - clear;
    }

    /** The density a gust leaves at a point, as the fog shader thins it */
    private static float kept(Cloud cloud, double x, double y, double z) {
        float kept = 1;
        for (PrismWind.Blow blow : PrismWind.BLOWING) {
            if (blow.reaches(cloud.instance(), cloud.layer())) {
                kept = Math.min(kept, 1 - 0.97f * (float) blow.gust.openness(x, y, z, blow.age(cloud.partial())));
            }
        }
        return kept * kept;
    }

    private static void add(PrismInstance instance, SpritePool pool, Vec3 eye, float partial) {
        Layer layer = pool.layer;
        Fog fog = layer.fog();
        float since = instance.sinceStopped(partial);
        float time = since < 0 ? instance.cycleTime(partial) : instance.stoppedCycle();
        float duration = instance.definition.duration();
        // The clip it is in, or the one it was in when it stopped
        float[] clip = null;
        for (float[] c : layer.clips()) {
            if (time >= c[0] - 1e-4f && time < Math.min(c[1], duration) + 0.06f) clip = c;
        }
        if (clip == null) return;
        float start = clip[0], end = Math.min(clip[1], duration);
        float progress = Math.max(0, Math.min(1, (time - start) / Math.max(0.05f, end - start)));
        float fade = Math.max(0.001f, fog.fade());
        // A looping effect that fills its cycle stays, instead of blinking at every repeat
        boolean steady = instance.definition.loop() && start <= 0 && end >= duration;
        float age = instance.age + partial / 20;
        float strength = Math.min(1, (steady ? age : time - start) / fade);
        if (since >= 0) strength *= 1 - since / fade;
        else if (!steady) strength *= Math.min(1, (end - time) / fade);
        strength *= layer.value(Channel.ALPHA, time);
        if (strength <= 0.01f) return;

        float[] radius = layer.extra().radius();
        float size = layer.value(Channel.SIZE, time);
        float reach = (radius[0] + (radius[1] - radius[0]) * progress) * size;
        float half = fog.volume() == Volume.SPHERE ? reach : layer.extra().height() * size * 0.5f;
        if (reach <= 0.05f || half <= 0.02f) return;
        Vec3 pos = instance.emitter(pool, partial, 1);
        double distance = pos.distanceTo(eye);
        if (distance - reach > 96) return;

        float light = 1;
        Minecraft mc = Minecraft.getInstance();
        if (!instance.preview() && mc.level != null) {
            // Read at the top, the center of ground fog may be inside a block
            light = SceneLight.at(mc.level, BlockPos.containing(pos.x, pos.y + half * 0.7, pos.z), partial);
        }
        CLOUDS.add(new Cloud(pos, fog, reach, half, SpritePool.colorAt(layer.colors(), progress), strength, light,
                age, distance, instance, layer, partial));
    }

    private static void march(Cloud cloud, List<LightRenderer.Light> lights, Quality quality, int samples,
                              Matrix4f projection,
                              Matrix4f modelView, Vec3 eye) {
        Vec3 center = cloud.pos().subtract(eye);
        float bound = (float) Math.sqrt(2 * cloud.radius() * cloud.radius() + cloud.half() * cloud.half());
        float left = -1, bottom = -1, right = 1, top = 1;
        Vector4f view = modelView.transform(new Vector4f((float) center.x, (float) center.y, (float) center.z, 1));
        if (view.z > bound) return;
        // From outside only the pixels the volume can cover need a ray
        if (-view.z > bound * 1.5f + 0.5f) {
            float depth = -view.z - bound;
            Vector4f clip = projection.transform(new Vector4f(view));
            float x = clip.x / clip.w, y = clip.y / clip.w;
            float width = bound * projection.m00() / depth, height = bound * projection.m11() / depth;
            left = Math.max(-1, x - width);
            right = Math.min(1, x + width);
            bottom = Math.max(-1, y - height);
            top = Math.min(1, y + height);
            if (left >= right || bottom >= top) return;
        }

        Fog fog = cloud.fog();
        int color = cloud.color();
        shader.setSampler("DepthSampler", WorldCapture.texture());
        shader.safeGetUniform("InvViewProj").set(WorldCapture.inverse());
        shader.safeGetUniform("Center").set((float) center.x, (float) center.y, (float) center.z);
        shader.safeGetUniform("Size").set(cloud.radius(), cloud.half(), fog.volume().ordinal(), cloud.time());
        shader.safeGetUniform("Look").set(fog.density(), Math.max(0.02f, fog.softness()), fog.noise(), fog.noiseScale());
        float[] drift = fog.drift();
        shader.safeGetUniform("Drift").set(drift[0], drift[1], drift[2]);
        shader.safeGetUniform("Camera").set((float) (eye.x % WRAP), (float) eye.y, (float) (eye.z % WRAP));
        shader.safeGetUniform("Tint").set((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f,
                (color >>> 24) / 255f * cloud.strength());
        // Ambient brightness, emission, samples per ray and layers of noise
        shader.safeGetUniform("Shade").set(cloud.light(), fog.emission(), samples,
                quality == Quality.LOW ? 2 : 3);
        shader.safeGetUniform("FogSize").set((float) low.width, (float) low.height);
        // The ways gusts have opened through this cloud
        for (int i = 0; i < PrismWind.LIMIT; i++) {
            PrismWind.Blow blow = i < PrismWind.BLOWING.size() ? PrismWind.BLOWING.get(i) : null;
            if (blow == null || !blow.reaches(cloud.instance(), cloud.layer())) {
                shader.safeGetUniform("GustReach" + i).set(0f, 1f, 0f, 1f);
                continue;
            }
            Gust g = blow.gust;
            shader.safeGetUniform("GustFrom" + i).set((float) (g.x() - eye.x), (float) (g.y() - eye.y),
                    (float) (g.z() - eye.z), blow.age(cloud.partial()));
            shader.safeGetUniform("GustAim" + i).set((float) g.dx(), (float) g.dy(), (float) g.dz(), g.angle());
            shader.safeGetUniform("GustReach" + i).set(g.range(), g.speed(), g.hold(), g.recover());
        }
        for (int i = 0; i < MAX_LIGHTS; i++) {
            LightRenderer.Light light = i < lights.size() && quality.lights > i ? lights.get(i) : null;
            Vec3 at = light == null ? Vec3.ZERO : light.pos().subtract(eye);
            shader.safeGetUniform("Light" + i).set((float) at.x, (float) at.y, (float) at.z,
                    light == null ? 0 : light.radius());
            shader.safeGetUniform("Color" + i).set(light == null ? 0 : light.r(), light == null ? 0 : light.g(),
                    light == null ? 0 : light.b());
        }
        quad(shader, left, bottom, right, top);
    }

    /** A quad in screen space blended as premultiplied color */
    private static void quad(ShaderInstance with, float left, float bottom, float right, float top) {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        buffer.addVertex(left, bottom, 0);
        buffer.addVertex(right, bottom, 0);
        buffer.addVertex(right, top, 0);
        buffer.addVertex(left, top, 0);
        // The blend is set after applying the shader, which would otherwise replace it with its own
        with.apply();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        BufferUploader.draw(buffer.buildOrThrow());
        with.clear();
    }
}
