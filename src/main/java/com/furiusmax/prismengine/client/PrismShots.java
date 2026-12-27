package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.core.PrismCast;
import com.furiusmax.prismengine.network.PrismPayloads;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the projectiles of the server, predicting their flight between updates
 */
public final class PrismShots {
    private static final class Shot {
        PrismInstance instance;
        Vec3 pos, velocity;
        float gravity;
    }

    private static final Map<UUID, Shot> SHOTS = new HashMap<>();

    private PrismShots() {}

    public static void add(PrismPayloads.Shot data) {
        PrismInstance instance = PrismManager.playAt(data.prism(), data.pos(),
                new PrismCast(data.tint(), data.scale()));
        if (instance == null) return;
        Shot shot = new Shot();
        shot.instance = instance;
        shot.pos = data.pos();
        shot.velocity = data.velocity();
        shot.gravity = data.gravity();
        instance.fly(shot.pos, shot.velocity);
        SHOTS.put(data.id(), shot);
    }

    public static void move(PrismPayloads.ShotMove data) {
        Shot shot = SHOTS.get(data.id());
        if (shot == null) return;
        shot.pos = data.pos();
        shot.velocity = data.velocity();
    }

    public static void end(PrismPayloads.ShotEnd data) {
        Shot shot = SHOTS.remove(data.id());
        if (shot == null) return;
        shot.instance.fly(data.pos(), Vec3.ZERO);
        shot.instance.stop();
    }

    static void clear() {
        SHOTS.clear();
    }

    static void tick(Minecraft mc) {
        for (Iterator<Shot> it = SHOTS.values().iterator(); it.hasNext(); ) {
            Shot shot = it.next();
            if (!PrismManager.ACTIVE.contains(shot.instance)) {
                it.remove();
                continue;
            }
            shot.velocity = shot.velocity.add(0, -shot.gravity / 20, 0);
            Vec3 next = shot.pos.add(shot.velocity.scale(1d / 20));
            // Not drawn through walls while the server has yet to confirm the hit
            if (mc.player != null) {
                BlockHitResult hit = mc.level.clip(new ClipContext(shot.pos, next, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, mc.player));
                if (hit.getType() != HitResult.Type.MISS) next = hit.getLocation();
            }
            shot.pos = next;
            shot.instance.fly(shot.pos, shot.velocity);
        }
    }
}
