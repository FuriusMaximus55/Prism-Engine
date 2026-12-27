package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.core.PrismDefinition.Channel;
import com.furiusmax.prismengine.core.PrismDefinition.Fx;
import com.furiusmax.prismengine.core.PrismDefinition.Impact;
import com.furiusmax.prismengine.core.PrismDefinition.Layer;
import com.furiusmax.prismengine.core.SpritePool;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Sounds, camera shakes, zooms and screen flashes of the effects, all weaker the farther the player is
 * <p>
 * Shakes and flashes live on their own, so they finish even if their effect is already gone
 */
public final class PrismFeedback {
    /** Largest total rotation, so stacked effects cannot make the screen unreadable */
    private static final float MAX_SHAKE = 8;

    private record Shake(Vec3 pos, float strength, float frequency, float range, float life, long start) {}

    private record Flash(Vec3 pos, int[] colors, float strength, float range, float life, long start) {}

    private static final List<Shake> SHAKES = new ArrayList<>();
    private static final List<Flash> FLASHES = new ArrayList<>();
    private record Lens(Vec3 pos, float fov, float roll, float range, boolean near, float life, long start) {}

    private static final List<Lens> LENSES = new ArrayList<>();
    private static long ticks;

    private PrismFeedback() {}

    /**
     * Starts a sound, shake, flash or camera layer
     *
     * @param layer the layer whose clip just began
     * @param time seconds within the cycle, used to sample the alpha curve as its strength
     * @param pos world position of the source, {@code null} for the editor preview
     * @param mine whether the effect is on the local player
     */
    static void trigger(Layer layer, float time, Vec3 pos, boolean mine) {
        float power = layer.value(Channel.ALPHA, time);
        Fx fx = layer.fx();
        switch (layer.type()) {
            case SOUND -> sound(fx, power, pos);
            case SHAKE -> {
                if (pos != null) SHAKES.add(new Shake(pos, fx.strength() * power, fx.frequency(), fx.range(),
                        layer.life(), ticks));
            }
            case FLASH -> {
                if (pos != null) FLASHES.add(new Flash(pos, layer.colors(), power, fx.range(), layer.life(), ticks));
            }
            case CAMERA -> {
                Impact camera = layer.impact();
                if (pos == null || !mine && !camera.near()) return;
                // Only the one striking feels the blow stop
                if (mine) PrismHitstop.freeze(camera.hitstop());
                if (camera.fov() != 0 || camera.roll() != 0) {
                    LENSES.add(new Lens(pos, camera.fov() * power, camera.roll() * power, fx.range(), camera.near(),
                            layer.life(), ticks));
                }
            }
            default -> {}
        }
    }

    private static void sound(Fx fx, float power, Vec3 pos) {
        Minecraft mc = Minecraft.getInstance();
        ResourceLocation id = ResourceLocation.tryParse(fx.sound());
        float volume = fx.volume() * power;
        if (pos != null) {
            // Volume is computed here so that range means the same for every sound
            double distance = mc.gameRenderer.getMainCamera().getPosition().distanceTo(pos);
            volume *= (float) Math.max(0, 1 - distance / fx.range());
        }
        if (id == null || volume < 0.01f) return;
        Vec3 at = pos == null ? Vec3.ZERO : pos;
        mc.getSoundManager().play(new SimpleSoundInstance(id, SoundSource.PLAYERS, volume, pitch(fx),
                SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE,
                at.x, at.y, at.z, pos == null));
    }

    /** A slightly different pitch on every play, so repeated casts do not sound identical */
    private static float pitch(Fx fx) {
        float spread = fx.pitchRandom() * (float) (Math.random() * 2 - 1);
        return Math.max(0.5f, Math.min(2, fx.pitch() * (1 + spread)));
    }

    static void tick() {
        ticks++;
        SHAKES.removeIf(s -> ticks - s.start() >= s.life() * 20);
        FLASHES.removeIf(f -> ticks - f.start() >= f.life() * 20);
        LENSES.removeIf(l -> ticks - l.start() >= l.life() * 20);
    }

    static void clear() {
        SHAKES.clear();
        FLASHES.clear();
        LENSES.clear();
        PrismHitstop.clear();
    }

    /** @return the shape of a camera move: a quick kick and a soft return */
    private static float kick(Lens lens, double now, Vec3 camera) {
        float p = (float) Math.max(0, Math.min(1, (now - lens.start()) / (lens.life() * 20)));
        float shape = p < 0.15f ? p / 0.15f : (1 - (p - 0.15f) / 0.85f) * (1 - (p - 0.15f) / 0.85f);
        // The caster keeps the full move, wherever the effect is
        float distance = lens.near() ? falloff(camera, lens.pos(), lens.range()) : 1;
        return shape * distance * PrismConfig.CAMERA_ZOOM.get().floatValue();
    }

    public static void zoom(ViewportEvent.ComputeFov event) {
        // The hand has its own fixed field of view
        if (LENSES.isEmpty() || !event.usedConfiguredFov()) return;
        Vec3 camera = event.getCamera().getPosition();
        double now = ticks + event.getPartialTick();
        float sum = 0;
        for (Lens lens : LENSES) sum += lens.fov() * kick(lens, now, camera);
        if (sum != 0) event.setFOV(Math.max(10, Math.min(170, event.getFOV() + Math.max(-40, Math.min(40, sum)))));
    }

    public static void lean(ViewportEvent.ComputeCameraAngles event) {
        if (LENSES.isEmpty()) return;
        Vec3 camera = event.getCamera().getPosition();
        double now = ticks + event.getPartialTick();
        float sum = 0;
        for (Lens lens : LENSES) sum += lens.roll() * kick(lens, now, camera);
        event.setRoll(event.getRoll() + Math.max(-15, Math.min(15, sum)));
    }

    /** @return full strength near the source, fading to nothing at the range */
    private static float falloff(Vec3 camera, Vec3 source, float range) {
        double distance = camera.distanceTo(source);
        return (float) Math.max(0, Math.min(1, (range - distance) / (range * 0.75)));
    }

    public static void shake(ViewportEvent.ComputeCameraAngles event) {
        if (SHAKES.isEmpty()) return;
        float scale = PrismConfig.CAMERA_SHAKE.get().floatValue();
        Vec3 camera = event.getCamera().getPosition();
        double now = ticks + event.getPartialTick();
        float pitch = 0, yaw = 0, roll = 0;
        for (Shake s : SHAKES) {
            float left = (float) Math.max(0, 1 - (now - s.start()) / (s.life() * 20));
            float amount = s.strength() * scale * left * left * falloff(camera, s.pos(), s.range());
            double phase = (now - s.start()) / 20 * s.frequency() * Math.PI * 2;
            pitch += amount * (float) Math.sin(phase + 1.3);
            yaw += amount * 0.7f * (float) Math.sin(phase * 1.17 + 4.1);
            roll += amount * 0.6f * (float) Math.sin(phase * 0.83 + 2.2);
        }
        event.setPitch(event.getPitch() + Math.max(-MAX_SHAKE, Math.min(MAX_SHAKE, pitch)));
        event.setYaw(event.getYaw() + Math.max(-MAX_SHAKE, Math.min(MAX_SHAKE, yaw)));
        event.setRoll(event.getRoll() + Math.max(-MAX_SHAKE, Math.min(MAX_SHAKE, roll)));
    }

    public static void flash(RenderGuiEvent.Pre event) {
        if (FLASHES.isEmpty()) return;
        float scale = PrismConfig.SCREEN_FLASH.get().floatValue();
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var graphics = event.getGuiGraphics();
        for (Flash f : FLASHES) {
            float progress = Math.min(1, (ticks - f.start() + partial) / (f.life() * 20));
            int color = SpritePool.colorAt(f.colors(), progress);
            int alpha = (int) ((color >>> 24) * Math.min(1, f.strength()) * scale * falloff(camera, f.pos(), f.range()));
            if (alpha > 2) graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), alpha << 24 | color & 0xFFFFFF);
        }
    }
}
