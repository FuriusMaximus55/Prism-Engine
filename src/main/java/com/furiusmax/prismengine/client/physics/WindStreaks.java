package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.PrismStructure;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Makes the wind visible to whoever is aboard a ship: thin white streaks that run the way it blows, waving and now
 * and then curling on themselves
 */
public final class WindStreaks {
    private WindStreaks() {}

    private static final int MOST = 18, PARTS = 24;

    private static final List<Streak> STREAKS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    private static int wait;
    private static boolean shown;

    private static final class Streak {
        private Vec3 start, along, across;
        private float speed, length, phase, curl, opacity;
        private int age, life;
    }

    public static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (client.level == null) {
            STREAKS.clear();
            return;
        }
        if (client.isPaused() || client.player == null) return;
        STREAKS.removeIf(streak -> ++streak.age >= streak.life);

        PrismStructure ship = null;
        for (PrismStructure structure : PrismStructure.in(client.level)) {
            if (structure.sailing() && structure.getBoundingBox().inflate(2, 8, 2).contains(client.player.position())) {
                ship = structure;
                break;
            }
        }
        // Below deck there is no wind to see
        shown = ship != null && !covered(ship, client.player.getEyePosition());
        if (!shown || ship.rigging().windStrength <= 0 || --wait > 0 || STREAKS.size() >= MOST) return;

        float strength = ship.rigging().windStrength;
        wait = 2 + RANDOM.nextInt(3) + Math.round((1 - strength) * 4);
        double yaw = Math.toRadians(ship.rigging().windYaw);
        Streak streak = new Streak();
        streak.along = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        streak.across = new Vec3(streak.along.z, 0, -streak.along.x);
        streak.speed = 0.3f + 0.45f * strength;
        streak.length = 4 + 5 * strength + RANDOM.nextFloat() * 3;
        streak.phase = RANDOM.nextFloat() * 6.28f;
        streak.curl = RANDOM.nextInt(4) == 0 ? 0.5f + RANDOM.nextFloat() * 0.5f : 0;
        streak.opacity = 0.3f + 0.35f * strength;
        streak.life = 36 + RANDOM.nextInt(20);
        // Up wind of the player, so it passes by, and ahead of where the ship is taking them
        Vec3 way = new Vec3(client.player.getX() - client.player.xo, 0, client.player.getZ() - client.player.zo);
        streak.start = client.player.position().add(way.scale(20))
                .subtract(streak.along.scale(streak.speed * streak.life * 0.5 + RANDOM.nextDouble() * 6 - 3))
                .add(streak.across.scale(RANDOM.nextDouble() * 32 - 16))
                .add(0, 1 + RANDOM.nextDouble() * 9, 0);
        STREAKS.add(streak);
    }

    /** @return whether there is a ceiling of the ship over a point */
    private static boolean covered(PrismStructure ship, Vec3 eye) {
        BlockPos cell = BlockPos.containing(ship.toCells(eye));
        for (int up = 1; up <= 6; up++) {
            var state = ship.cells().get(cell.above(up));
            if (state != null && state.canOcclude()) return true;
        }
        return false;
    }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !shown || STREAKS.isEmpty()) return;
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 camera = event.getCamera().getPosition();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        PoseStack pose = new PoseStack();
        for (Streak streak : STREAKS) draw(pose.last(), out, streak, streak.age + partialTick, camera);
        buffers.endBatch(RenderType.debugQuads());
    }

    /** A ribbon that faces the camera, thin at both ends */
    private static void draw(PoseStack.Pose pose, VertexConsumer out, Streak streak, float age, Vec3 camera) {
        float fade = Math.max(0, Math.min(1, Math.min(age / 8, (streak.life - age) / 12)));
        double head = age * streak.speed;
        Vec3 last = null, lastSide = null;
        int lastAlpha = 0;
        for (int i = 0; i <= PARTS; i++) {
            float u = i / (float) PARTS;
            double s = head - streak.length * (1 - u);
            Vec3 point = point(streak, s).subtract(camera);
            Vec3 tangent = point(streak, s + 0.1).subtract(camera).subtract(point);
            float taper = (float) Math.sin(Math.PI * u);
            Vec3 side = tangent.cross(point).normalize().scale(0.015 + 0.04 * taper);
            // Gone right in front of the eyes, where it would only be in the way
            float near = (float) Math.min(1, Math.max(0, (point.length() - 1.5) / 3));
            int alpha = (int) (255 * streak.opacity * fade * taper * near);
            if (last != null && (alpha > 0 || lastAlpha > 0)) {
                vertex(pose, out, last.add(lastSide), lastAlpha);
                vertex(pose, out, last.subtract(lastSide), lastAlpha);
                vertex(pose, out, point.subtract(side), alpha);
                vertex(pose, out, point.add(side), alpha);
            }
            last = point;
            lastSide = side;
            lastAlpha = alpha;
        }
    }

    /** @return where a streak passes after that many blocks */
    private static Vec3 point(Streak streak, double s) {
        double sway = Math.sin(s * 0.45 + streak.phase) * 0.35;
        double rise = Math.sin(s * 0.3 + streak.phase * 2) * 0.25;
        double ahead = s;
        // Part of the way along it loops the loop
        double turn = (s - 9) / 4.5;
        if (streak.curl > 0 && turn > 0 && turn < 1) {
            double angle = Math.PI * 2 * turn;
            ahead += Math.sin(angle) * streak.curl * 1.4;
            rise += (1 - Math.cos(angle)) * streak.curl;
        }
        return streak.start.add(streak.along.scale(ahead)).add(streak.across.scale(sway)).add(0, rise, 0);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, Vec3 at, int alpha) {
        out.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(245, 250, 255, alpha);
    }
}
