package com.furiusmax.prismengine.server;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/**
 * Server events of {@link PrismProjectile}, posted on the NeoForge bus
 * <p>
 * {@code getProjectile().owner()} tells who cast it: a player, another entity or {@code null}
 */
public abstract class PrismProjectileEvent extends Event {
    public enum Reason { HIT_ENTITY, HIT_BLOCK, EXPIRED, UNLOADED, DISCARDED }

    private final PrismProjectile projectile;

    protected PrismProjectileEvent(PrismProjectile projectile) {
        this.projectile = projectile;
    }

    public PrismProjectile getProjectile() {
        return projectile;
    }

    /** Before it starts flying. Cancel to stop it, for silenced players for example */
    public static final class Launch extends PrismProjectileEvent implements ICancellableEvent {
        Launch(PrismProjectile projectile) {
            super(projectile);
        }
    }

    /** It reached a living entity. Cancel to let it fly through */
    public static final class HitEntity extends PrismProjectileEvent implements ICancellableEvent {
        private final LivingEntity target;

        HitEntity(PrismProjectile projectile, LivingEntity target) {
            super(projectile);
            this.target = target;
        }

        public LivingEntity getTarget() {
            return target;
        }
    }

    /** It reached a block. Cancel to let it fly through */
    public static final class HitBlock extends PrismProjectileEvent implements ICancellableEvent {
        private final BlockHitResult hit;

        HitBlock(PrismProjectile projectile, BlockHitResult hit) {
            super(projectile);
            this.hit = hit;
        }

        public BlockHitResult getHit() {
            return hit;
        }
    }

    /** It is gone, whatever the reason */
    public static final class End extends PrismProjectileEvent {
        private final Reason reason;

        End(PrismProjectile projectile, Reason reason) {
            super(projectile);
            this.reason = reason;
        }

        public Reason getReason() {
            return reason;
        }
    }
}
