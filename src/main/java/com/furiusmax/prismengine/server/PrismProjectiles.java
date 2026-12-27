package com.furiusmax.prismengine.server;

import com.furiusmax.prismengine.network.PrismPayloads;
import com.furiusmax.prismengine.server.PrismProjectileEvent.Reason;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Flies the projectiles of the server
 */
final class PrismProjectiles {
    private static final int MAX = 512;
    private static final double DT = 1d / 20, SHOW = 128;

    private static final Map<UUID, PrismProjectile> FLYING = new LinkedHashMap<>();

    private record Touch(LivingEntity entity, Vec3 point, double distance) {}

    private PrismProjectiles() {}

    static PrismProjectile launch(PrismProjectile shot) {
        if (FLYING.size() >= MAX || ServerPrisms.get(shot.prism()) == null) return null;
        if (NeoForge.EVENT_BUS.post(new PrismProjectileEvent.Launch(shot)).isCanceled()) return null;
        FLYING.put(shot.id(), shot);
        send(shot, false);
        return shot;
    }

    static void tick() {
        if (FLYING.isEmpty()) return;
        // Listeners may launch more while these are being moved
        for (PrismProjectile shot : new ArrayList<>(FLYING.values())) {
            if (!shot.done) move(shot);
            // Homing changes course all the time, the rest can be predicted by the client
            if (!shot.done) send(shot, shot.target != null || shot.age % 2 == 0);
        }
    }

    private static void move(PrismProjectile shot) {
        if (++shot.age > shot.lifetime()) {
            end(shot, Reason.EXPIRED);
            return;
        }
        steer(shot);
        shot.velocity = shot.velocity.add(0, -shot.gravity() * DT, 0);
        Vec3 from = shot.pos, to = from.add(shot.velocity.scale(DT));
        if (!shot.level.isLoaded(BlockPos.containing(to))) {
            end(shot, Reason.UNLOADED);
            return;
        }
        BlockHitResult block = shot.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, CollisionContext.empty()));
        boolean blocked = block.getType() != HitResult.Type.MISS && !shot.passedBlocks.contains(block.getBlockPos());

        // Entities in front of the wall come first
        for (Touch touch : touched(shot, from, blocked ? block.getLocation() : to)) {
            shot.passed.add(touch.entity().getUUID());
            shot.pos = touch.point();
            if (NeoForge.EVENT_BUS.post(new PrismProjectileEvent.HitEntity(shot, touch.entity())).isCanceled()) continue;
            shot.hit(touch.entity());
            if (shot.done) return;
            if (shot.pierce-- <= 0) {
                end(shot, Reason.HIT_ENTITY);
                return;
            }
        }
        if (blocked) {
            shot.pos = block.getLocation();
            if (!NeoForge.EVENT_BUS.post(new PrismProjectileEvent.HitBlock(shot, block)).isCanceled()) {
                Vec3 before = shot.velocity;
                shot.hit(block);
                if (shot.done) return;
                // A listener that changed the course wants it to keep flying
                if (before.equals(shot.velocity)) {
                    end(shot, Reason.HIT_BLOCK);
                    return;
                }
                // Stays just outside the block it bounced off
                shot.pos = shot.pos.add(Vec3.atLowerCornerOf(block.getDirection().getNormal()).scale(0.05));
                return;
            }
            shot.passedBlocks.add(block.getBlockPos());
        }
        shot.pos = to;
    }

    private static void steer(PrismProjectile shot) {
        if (shot.target == null) return;
        Entity target = shot.level.getEntity(shot.target);
        if (target == null || !target.isAlive()) {
            shot.target = null;
            return;
        }
        double speed = shot.velocity.length();
        if (speed < 1e-3) return;
        Vec3 heading = shot.velocity.scale(1 / speed);
        Vec3 wanted = target.getBoundingBox().getCenter().subtract(shot.pos).normalize();
        double angle = Math.acos(Math.max(-1, Math.min(1, heading.dot(wanted))));
        if (angle < 1e-4) return;
        double part = Math.min(1, Math.toRadians(shot.turnRate()) * DT / angle);
        Vec3 turned = heading.add(wanted.subtract(heading).scale(part)).normalize();
        shot.velocity = turned.scale(speed);
    }

    /** @return living entities along the segment, nearest first, without the owner */
    private static List<Touch> touched(PrismProjectile shot, Vec3 from, Vec3 to) {
        List<Touch> touches = new ArrayList<>();
        AABB swept = new AABB(from, to).inflate(shot.radius() + 1);
        for (Entity entity : shot.level.getEntities((Entity) null, swept, e -> e instanceof LivingEntity)) {
            if (!entity.isAlive() || entity.isSpectator() || entity.getUUID().equals(shot.ownerId())
                    || shot.passed.contains(entity.getUUID())) continue;
            AABB box = entity.getBoundingBox().inflate(shot.radius());
            Vec3 point = box.contains(from) ? from : box.clip(from, to).orElse(null);
            if (point != null) touches.add(new Touch((LivingEntity) entity, point, point.distanceToSqr(from)));
        }
        touches.sort(Comparator.comparingDouble(Touch::distance));
        return touches;
    }

    static void end(PrismProjectile shot, Reason reason) {
        if (shot.done) return;
        shot.done = true;
        FLYING.remove(shot.id());
        for (UUID viewer : shot.viewers) {
            ServerPlayer player = shot.level.getServer().getPlayerList().getPlayer(viewer);
            if (player != null) {
                PacketDistributor.sendToPlayer(player, new PrismPayloads.ShotEnd(shot.id(), shot.pos));
            }
        }
        if (shot.impact() != null && (reason == Reason.HIT_ENTITY || reason == Reason.HIT_BLOCK)) {
            Vec3 heading = shot.velocity.normalize();
            PrismEffects.spawn(shot.level, shot.impact(), shot.pos.subtract(heading.scale(0.15)),
                    (float) Math.toDegrees(Math.atan2(-heading.x, heading.z)),
                    (float) -Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, heading.y)))), shot.cast());
        }
        NeoForge.EVENT_BUS.post(new PrismProjectileEvent.End(shot, reason));
    }

    /** Tells new players nearby about the projectile, and the rest where it is */
    private static void send(PrismProjectile shot, boolean update) {
        for (ServerPlayer player : shot.level.players()) {
            if (!player.connection.hasChannel(PrismPayloads.Shot.TYPE)) continue;
            if (!shot.viewers.contains(player.getUUID())) {
                if (!player.position().closerThan(shot.pos, SHOW)) continue;
                shot.viewers.add(player.getUUID());
                PacketDistributor.sendToPlayer(player, new PrismPayloads.Shot(shot.id(), shot.prism(), shot.pos,
                        shot.velocity, (float) shot.gravity(), shot.cast().tint(), shot.cast().scale()));
            } else if (update) {
                PacketDistributor.sendToPlayer(player,
                        new PrismPayloads.ShotMove(shot.id(), shot.pos, shot.velocity));
            }
        }
    }

    /** The client of this player lost its level */
    static void forget(UUID player) {
        for (PrismProjectile shot : FLYING.values()) shot.viewers.remove(player);
    }

    static void clear() {
        FLYING.clear();
    }
}
