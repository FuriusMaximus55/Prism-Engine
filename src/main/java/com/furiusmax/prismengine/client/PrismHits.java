package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.client.shader.PrismShaders;
import com.furiusmax.prismengine.core.PrismDefinition.Hit;
import java.util.*;
import com.furiusmax.prismengine.core.PrismCast;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Sets alight, visually, the entities reached by effects declaring a {@code hit} block
 */
final class PrismHits {
    private record Burn(Entity entity, ResourceLocation shader, long until) {}

    private static final List<Burn> BURNS = new ArrayList<>();
    private static long ticks;
    /** Seconds a locked blast can still reach someone after its front covered the whole range */
    private static final float LINGER = 0.25f;

    private PrismHits() {}

    /** Advances the front of one running effect */
    static void sweep(PrismInstance instance) {
        Hit hit = instance.definition == null ? null : instance.definition.hit();
        Minecraft mc = Minecraft.getInstance();
        if (hit == null || instance.stopped() || !(instance.entity instanceof LivingEntity caster) || mc.level == null) return;
        ResourceLocation prism = ResourceLocation.tryParse(hit.prism());
        ResourceLocation shader = hit.shader() == null ? null : ResourceLocation.tryParse(hit.shader());
        // A single blast is over shortly after its front arrives, later comers walk into nothing
        if (instance.definition.anchor().lock() && instance.age > hit.range() / hit.speed() + LINGER) return;
        double front = Math.min(hit.range(), instance.age * hit.speed());
        Vec3 origin = instance.reachOrigin(), look = instance.aim();
        double cos = Math.cos(Math.toRadians(hit.angle()));
        for (LivingEntity target : mc.level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(front),
                e -> e != caster && e.isAlive() && !instance.reached.contains(e.getId()))) {
            Vec3 center = target.getBoundingBox().getCenter();
            Vec3 to = center.subtract(origin);
            double distance = to.length();
            // Close targets count even when they are wider than the cone
            if (distance > front || distance > 1.5 && to.dot(look) < cos * distance
                    || mc.level.clip(new ClipContext(origin, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                            caster)).getType() != HitResult.Type.MISS) continue;
            instance.reached.add(target.getId());
            // The reaction keeps the color of the cast, its size follows the target
            if (prism != null) PrismManager.attach(prism, target, new PrismCast(instance.cast.tint(), 1));
            if (shader != null && PrismShaders.of(target) == null) {
                PrismShaders.bind(target, shader);
                BURNS.add(new Burn(target, shader, ticks + (long) (hit.time() * 20)));
            }
        }
    }

    static void tick() {
        ticks++;
        BURNS.removeIf(burn -> {
            if (ticks < burn.until() && burn.entity().isAlive()) return false;
            if (burn.shader().equals(PrismShaders.of(burn.entity()))) PrismShaders.bind(burn.entity(), null);
            return true;
        });
    }

    static void clear() {
        for (Burn burn : BURNS) PrismShaders.bind(burn.entity(), null);
        BURNS.clear();
    }
}
