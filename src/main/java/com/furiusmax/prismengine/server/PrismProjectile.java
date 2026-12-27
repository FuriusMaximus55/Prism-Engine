package com.furiusmax.prismengine.server;

import com.furiusmax.prismengine.core.PrismCast;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A projectile drawn with an effect. It is not an entity: the server moves it and decides what it
 * hits, clients only draw it, so players without the mod can still join
 * <p>
 * It does no damage on its own, react to it with {@link Builder#onEntityHit} or with the events of
 * {@link PrismProjectileEvent}. Projectiles are not saved with the world
 *
 * <pre>{@code
 * PrismProjectile.of(fireball)
 *         .from(player)
 *         .speed(24)
 *         .impact(explosion)
 *         .onEntityHit((shot, target) -> target.hurt(shot.damageSource(), 6))
 *         .launch();
 * }</pre>
 */
public final class PrismProjectile {
    private final UUID id = UUID.randomUUID();
    private final ResourceLocation prism;
    private final UUID owner;
    private final CompoundTag data;
    private final PrismCast cast;
    private final ResourceLocation impact;
    private final double gravity, radius, turnRate;
    private final int lifetime;
    private final BiConsumer<PrismProjectile, LivingEntity> onEntity;
    private final BiConsumer<PrismProjectile, BlockHitResult> onBlock;

    final ServerLevel level;
    Vec3 pos, velocity;
    UUID target;
    int age, pierce;
    boolean done;
    /** Entities and blocks already dealt with, so they are not hit twice */
    final Set<UUID> passed = new HashSet<>();
    final Set<BlockPos> passedBlocks = new HashSet<>();
    /** Players drawing this projectile */
    final Set<UUID> viewers = new HashSet<>();

    private PrismProjectile(Builder b) {
        level = b.level;
        prism = b.prism;
        owner = b.owner;
        data = b.data;
        cast = b.cast;
        impact = b.impact;
        pos = b.position;
        velocity = b.direction.normalize().scale(b.speed);
        gravity = b.gravity;
        radius = b.radius * b.cast.scale();
        turnRate = b.turnRate;
        target = b.target;
        pierce = b.pierce;
        lifetime = (int) Math.max(1, Math.round(b.lifetime * 20));
        onEntity = b.onEntity;
        onBlock = b.onBlock;
    }

    /**
     * @param prism effect drawn around the projectile, its anchor is moved along the flight
     * @return a builder, configure it and call {@link Builder#launch()}
     */
    public static Builder of(ResourceLocation prism) {
        return new Builder(prism);
    }

    public UUID id() {
        return id;
    }

    public ResourceLocation prism() {
        return prism;
    }

    public ServerLevel level() {
        return level;
    }

    public Vec3 position() {
        return pos;
    }

    /** @return movement in blocks per second */
    public Vec3 velocity() {
        return velocity;
    }

    /** @return identifier of whoever cast it, {@code null} if nobody did */
    public UUID ownerId() {
        return owner;
    }

    /**
     * @return whoever cast it: a player, another entity, or {@code null} if nobody did or it is no longer
     *         around, for example a player who left the server
     */
    public Entity owner() {
        if (owner == null) return null;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        return player != null ? player : level.getEntity(owner);
    }

    /**
     * @return magic damage credited to the owner, so kills and aggro go to them
     */
    public DamageSource damageSource() {
        Entity caster = owner();
        return caster == null ? level.damageSources().magic()
                : level.damageSources().indirectMagic(caster, caster);
    }

    /** @return free storage for the mod that launched it, such as the level of the ability */
    public CompoundTag data() {
        return data;
    }

    public PrismCast cast() {
        return cast;
    }

    /** Changes course, for example to bounce it off a shield */
    public void setVelocity(Vec3 velocity) {
        this.velocity = velocity;
    }

    /** @param entity new entity to chase, {@code null} to fly straight */
    public void setTarget(Entity entity) {
        target = entity == null ? null : entity.getUUID();
    }

    /** Removes it without any impact */
    public void discard() {
        PrismProjectiles.end(this, PrismProjectileEvent.Reason.DISCARDED);
    }

    ResourceLocation impact() {
        return impact;
    }

    double gravity() {
        return gravity;
    }

    double radius() {
        return radius;
    }

    double turnRate() {
        return turnRate;
    }

    int lifetime() {
        return lifetime;
    }

    void hit(LivingEntity entity) {
        if (onEntity != null) onEntity.accept(this, entity);
    }

    void hit(BlockHitResult block) {
        if (onBlock != null) onBlock.accept(this, block);
    }

    /** Settings of a projectile. Every one of them is optional except where it starts */
    public static final class Builder {
        private final ResourceLocation prism;
        private ServerLevel level;
        private UUID owner, target;
        private Vec3 position, direction = new Vec3(0, 0, 1);
        private double speed = 20, gravity, radius = 0.3, lifetime = 4, turnRate;
        private int pierce;
        private ResourceLocation impact;
        private PrismCast cast = PrismCast.NONE;
        private final CompoundTag data = new CompoundTag();
        private BiConsumer<PrismProjectile, LivingEntity> onEntity;
        private BiConsumer<PrismProjectile, BlockHitResult> onBlock;

        private Builder(ResourceLocation prism) {
            this.prism = prism;
        }

        /**
         * Starts at the eyes of an entity, flying where it looks, with that entity as owner
         */
        public Builder from(Entity shooter) {
            owner(shooter);
            if (shooter.level() instanceof ServerLevel world) level = world;
            Vec3 look = shooter.getViewVector(1);
            position = shooter.getEyePosition().add(look.scale(0.6)).add(0, -0.2, 0);
            direction = look;
            return this;
        }

        /** Starts at a point, for projectiles not thrown by anyone such as traps */
        public Builder at(ServerLevel level, Vec3 position) {
            this.level = level;
            this.position = position;
            return this;
        }

        /** @param entity who is credited, may be {@code null} */
        public Builder owner(Entity entity) {
            owner = entity == null ? null : entity.getUUID();
            return this;
        }

        public Builder direction(Vec3 direction) {
            this.direction = direction;
            return this;
        }

        /** @param blocksPerSecond from {@code 0} to {@code 200} */
        public Builder speed(double blocksPerSecond) {
            speed = Math.max(0, Math.min(200, blocksPerSecond));
            return this;
        }

        /** @param blocksPerSecondSquared downward pull, {@code 0} flies straight */
        public Builder gravity(double blocksPerSecondSquared) {
            gravity = blocksPerSecondSquared;
            return this;
        }

        /** @param blocks how close it has to pass to an entity to hit it */
        public Builder radius(double blocks) {
            radius = Math.max(0, Math.min(16, blocks));
            return this;
        }

        /** @param seconds time after which it vanishes, up to a minute */
        public Builder lifetime(double seconds) {
            lifetime = Math.max(0.05, Math.min(60, seconds));
            return this;
        }

        /**
         * Chases an entity
         *
         * @param entity what to follow
         * @param degreesPerSecond how sharply it can turn
         */
        public Builder homing(Entity entity, double degreesPerSecond) {
            target = entity == null ? null : entity.getUUID();
            turnRate = Math.max(0, degreesPerSecond);
            return this;
        }

        /** @param entities how many it goes through before stopping */
        public Builder pierce(int entities) {
            pierce = Math.max(0, entities);
            return this;
        }

        /** @param prism effect started where it hits something */
        public Builder impact(ResourceLocation prism) {
            impact = prism;
            return this;
        }

        /** Color and size of this cast, applied to the flight and the impact */
        public Builder cast(PrismCast cast) {
            this.cast = cast;
            return this;
        }

        /** Runs on the server for every entity hit */
        public Builder onEntityHit(BiConsumer<PrismProjectile, LivingEntity> action) {
            onEntity = action;
            return this;
        }

        /** Runs on the server when it hits a block */
        public Builder onBlockHit(BiConsumer<PrismProjectile, BlockHitResult> action) {
            onBlock = action;
            return this;
        }

        /** @return free storage carried by the projectile */
        public CompoundTag data() {
            return data;
        }

        /**
         * @return the flying projectile, {@code null} if the server does not know the effect, a mod
         *         cancelled it or there are too many in flight
         * @throws IllegalStateException if neither {@link #from} nor {@link #at} was called
         */
        public PrismProjectile launch() {
            if (level == null || position == null) throw new IllegalStateException("Call from() or at() first");
            return PrismProjectiles.launch(new PrismProjectile(this));
        }
    }
}
