package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.client.shader.IrisCompat;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Records where hands were actually drawn, including swing, bobbing and equip animations
 */
public final class HandTracker {
    private record Sample(Vec3 position, long frame) {}

    private static final Map<Long, Sample> WORLD = new HashMap<>();
    private static final Sample[] VIEW = new Sample[2];
    private static long frame;
    private static Matrix4f projection;
    private static long projectionFrame;
    /**
     * Ignores players drawn by screens such as the inventory preview
     */
    private static boolean inLevel;

    public static void beginFrame() {
        frame++;
        inLevel = true;
        if (frame % 600 == 0) WORLD.values().removeIf(s -> frame - s.frame > 5);
    }

    static long frame() {
        return frame;
    }

    static boolean inLevel() {
        return inLevel;
    }

    public static void endLevel() {
        inLevel = false;
    }

    /**
     * First person capture, {@code (x, y, z)} being local to the given pose
     */
    public static void captureView(HumanoidArm arm, PoseStack pose, float x, float y, float z) {
        Vector3f p = new Matrix4f(RenderSystem.getModelViewMatrix())
                .mul(pose.last().pose())
                .transformPosition(new Vector3f(x, y, z));
        VIEW[arm.ordinal()] = new Sample(new Vec3(p.x, p.y, p.z), frame);
        projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        projectionFrame = frame;
    }

    /**
     * Third person capture. Entity poses are camera relative
     */
    public static void captureWorld(Entity entity, HumanoidArm arm, PoseStack pose, float x, float y, float z) {
        // The shadow pass of a shaderpack draws players from the sun, those poses are useless
        if (!inLevel || IrisCompat.shadowPass()) return;
        Vector3f p = pose.last().pose().transformPosition(new Vector3f(x, y, z));
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        WORLD.put(key(entity, arm), new Sample(eye.add(p.x, p.y, p.z), frame));
    }

    /**
     * The hand has its own field of view. Anything placed on it has to be drawn with this projection
     *
     * @return the projection the hand was just drawn with, {@code null} if it was not drawn
     */
    static Matrix4f projection() {
        return projection != null && frame - projectionFrame <= 2 ? projection : null;
    }

    static Vec3 view(HumanoidArm arm) {
        return fresh(VIEW[arm.ordinal()]);
    }

    static Vec3 world(Entity entity, HumanoidArm arm) {
        return fresh(WORLD.get(key(entity, arm)));
    }

    private static Vec3 fresh(Sample s) {
        return s != null && frame - s.frame <= 2 ? s.position : null;
    }

    private static long key(Entity entity, HumanoidArm arm) {
        return (long) entity.getId() * 2 + arm.ordinal();
    }
}
