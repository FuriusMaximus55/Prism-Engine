package com.furiusmax.prismengine.server;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/**
 * Who targeted effects reach: living creatures other than the caster and its allies
 * <p>
 * Call these from the server thread
 */
public final class PrismTargets {
    /** Cosine of the widest angle between the look of the caster and what it is aiming at */
    private static final double AIM = 0.85;
    private static final int MAX_AREA = 24;

    private PrismTargets() {}

    private static boolean valid(Entity caster, Entity entity) {
        return entity instanceof LivingEntity living && living.isAlive() && living != caster
                && !(living instanceof ArmorStand) && !living.isSpectator() && !living.isAlliedTo(caster);
    }

    private static List<LivingEntity> around(LivingEntity caster, Vec3 center, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        var box = caster.getBoundingBox().move(center.subtract(caster.position())).inflate(radius);
        for (Entity entity : caster.level().getEntities(caster, box, e -> valid(caster, e))) {
            if (entity.getBoundingBox().getCenter().distanceTo(center) <= radius) out.add((LivingEntity) entity);
        }
        return out;
    }

    /**
     * @param range blocks
     * @return the visible creature closest to the center of the view, {@code null} if there is none
     */
    public static LivingEntity aimedAt(LivingEntity caster, double range) {
        Vec3 eye = caster.getEyePosition(), look = caster.getViewVector(1);
        LivingEntity best = null;
        double closest = AIM;
        for (LivingEntity entity : around(caster, eye, range)) {
            double facing = entity.getBoundingBox().getCenter().subtract(eye).normalize().dot(look);
            if (facing > closest && caster.hasLineOfSight(entity)) {
                closest = facing;
                best = entity;
            }
        }
        return best;
    }

    /**
     * @param first enemy the chain starts with
     * @param jumps how many more it may reach
     * @param range longest jump in blocks
     * @return the enemies in order, each one the closest to the previous that was not reached yet
     */
    public static List<LivingEntity> chain(LivingEntity caster, LivingEntity first, int jumps, double range) {
        List<LivingEntity> path = new ArrayList<>(List.of(first));
        LivingEntity last = first;
        for (int i = 0; i < jumps; i++) {
            Vec3 from = last.getBoundingBox().getCenter();
            LivingEntity next = around(caster, from, range).stream()
                    .filter(e -> !path.contains(e))
                    .min(Comparator.comparingDouble(e -> e.distanceToSqr(from)))
                    .orElse(null);
            if (next == null) break;
            path.add(next);
            last = next;
        }
        return path;
    }

    /** @return the creatures around the caster, the closest first */
    public static List<LivingEntity> area(LivingEntity caster, double radius) {
        List<LivingEntity> out = around(caster, caster.getBoundingBox().getCenter(), radius);
        out.sort(Comparator.comparingDouble(caster::distanceToSqr));
        return out.size() > MAX_AREA ? out.subList(0, MAX_AREA) : out;
    }
}
