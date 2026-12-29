package com.furiusmax.prismengine.physics;

import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.core.PrismCast;
import com.furiusmax.prismengine.server.PrismEffects;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server side movement of a structure that is thrown or falls: it follows the view of whoever holds it, flies,
 * bounces on the terrain, hurts what it hits and ends up as blocks again
 */
final class StructureFlight {
    private static final double GRAVITY = 0.045;
    private static final double BOUNCE = 0.45;
    private static final int LIFETIME = 200;

    private final UUID owner;
    /** Blocks per tick */
    private final double speed;
    private final float damage;
    private final boolean conjured;
    private final String impact;
    private Vec3 velocity;
    private int hold;
    private int bounces;
    private int age;
    private final Set<UUID> hit = new HashSet<>();

    StructureFlight(UUID owner, Vec3 velocity, double speed, int hold, int bounces, float damage, boolean conjured,
                    String impact) {
        this.owner = owner;
        this.velocity = velocity;
        this.speed = speed;
        this.hold = hold;
        this.bounces = bounces;
        this.damage = damage;
        this.conjured = conjured;
        this.impact = impact;
    }

    boolean conjured() {
        return conjured;
    }

    void tick(PrismStructure structure) {
        ServerLevel level = (ServerLevel) structure.level();
        Entity caster = owner == null ? null : level.getEntity(owner);
        age++;
        if (hold > 0) {
            holding(structure, caster);
        } else {
            fly(structure, level);
            if (structure.isRemoved()) return;
            strike(structure, level, caster);
        }
        PacketDistributor.sendToPlayersTrackingEntity(structure,
                new StructurePayloads.Motion(structure.getId(), structure.position(), velocity));
    }

    /** Floats in front of the caster until it is let go */
    private void holding(PrismStructure structure, Entity caster) {
        if (caster == null || !caster.isAlive()) {
            hold = 0;
            return;
        }
        Vec3 look = caster.getViewVector(1);
        double distance = 3 + structure.getBbWidth();
        Vec3 goal = caster.getEyePosition().add(look.scale(distance)).add(0, -structure.getBbHeight() / 2, 0);
        velocity = goal.subtract(structure.position()).scale(0.3);
        Vec3 next = structure.position().add(velocity);
        structure.setPos(next.x, next.y, next.z);
        if (--hold == 0) velocity = look.scale(speed);
    }

    private void fly(PrismStructure structure, ServerLevel level) {
        // A meteor goes straight at what was aimed at
        if (!conjured) velocity = velocity.add(0, -GRAVITY, 0).scale(0.995);
        int steps = Math.max(1, (int) Math.ceil(velocity.length() / 0.4));
        boolean knocked = false;
        for (int i = 0; i < steps && !knocked; i++) {
            for (Direction.Axis axis : new Direction.Axis[] {Direction.Axis.Y, Direction.Axis.X, Direction.Axis.Z}) {
                double amount = velocity.get(axis) / steps;
                if (amount == 0) continue;
                Vec3 step = Vec3.ZERO.with(axis, amount);
                // What starts inside something, such as out of its own hole, may leave it
                if (blocked(structure, level, step) && !blocked(structure, level, Vec3.ZERO)) {
                    double along = velocity.get(axis);
                    if (Math.abs(along) > 0.12) knocked = true;
                    velocity = velocity.with(axis, -along * BOUNCE);
                    if (axis == Direction.Axis.Y) velocity = velocity.multiply(0.7, 1, 0.7);
                } else {
                    Vec3 next = structure.position().add(step);
                    structure.setPos(next.x, next.y, next.z);
                }
            }
        }
        if (knocked) {
            crash(structure, level);
            if (conjured || --bounces < 0) {
                structure.discard();
                return;
            }
        }
        if (age > LIFETIME || velocity.lengthSqr() < 0.01 && blocked(structure, level, new Vec3(0, -0.2, 0))
                || structure.getY() < level.getMinBuildHeight()
                || !level.isLoaded(BlockPos.containing(structure.position().add(velocity)))) {
            structure.discard();
        }
    }

    private static boolean blocked(PrismStructure structure, ServerLevel level, Vec3 offset) {
        for (BlockPos cell : structure.cells().keySet()) {
            Vec3 corner = structure.corner(cell).add(offset);
            AABB box = new AABB(corner, corner.add(1, 1, 1)).deflate(0.03);
            if (level.getBlockCollisions(null, box).iterator().hasNext()) return true;
        }
        return false;
    }

    /** Dust, noise and, for what hurts on arrival, the shock around it */
    private void crash(PrismStructure structure, ServerLevel level) {
        if (structure.cells().isEmpty()) return;
        BlockState state = structure.cells().values().iterator().next();
        Vec3 at = structure.position();
        double spread = structure.getBbWidth() / 2;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), at.x, at.y + 0.3, at.z,
                30 + (int) spread * 20, spread, 0.3, spread, 0.15);
        level.playSound(null, at.x, at.y, at.z, state.getSoundType().getBreakSound(), SoundSource.BLOCKS, 2, 0.6f);
        if (impact != null) {
            PrismEffects.spawn(level, ResourceLocation.parse(impact), at, 0, 0, PrismCast.NONE);
        }
        if (!conjured) return;
        Entity caster = owner == null ? null : level.getEntity(owner);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                structure.getBoundingBox().inflate(3))) {
            hurt(structure, level, caster, target, target.position().subtract(at).normalize());
        }
    }

    private void strike(PrismStructure structure, ServerLevel level, Entity caster) {
        if (velocity.lengthSqr() < 0.04) return;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                structure.getBoundingBox().inflate(0.5))) {
            AABB box = target.getBoundingBox().inflate(0.15);
            boolean touches = structure.cells().keySet().stream().anyMatch(cell -> {
                Vec3 corner = structure.corner(cell);
                return box.intersects(corner, corner.add(1, 1, 1));
            });
            if (touches) hurt(structure, level, caster, target, velocity.normalize());
        }
    }

    private void hurt(PrismStructure structure, ServerLevel level, Entity caster, LivingEntity target, Vec3 away) {
        if (!PrismConfig.STRUCTURE_DAMAGE.get() || damage <= 0 || target == caster || target.isSpectator()
                || !hit.add(target.getUUID())) return;
        if (target instanceof Player other && caster instanceof Player self && !self.canHarmPlayer(other)) return;
        var source = caster instanceof LivingEntity living
                ? level.damageSources().mobProjectile(structure, living) : level.damageSources().generic();
        if (target.hurt(source, damage)) {
            target.push(away.x * 0.9, 0.35, away.z * 0.9);
            target.hurtMarked = true;
        }
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putDouble("VX", velocity.x);
        tag.putDouble("VY", velocity.y);
        tag.putDouble("VZ", velocity.z);
        tag.putDouble("Speed", speed);
        tag.putInt("Bounces", bounces);
        tag.putFloat("Damage", damage);
        tag.putBoolean("Conjured", conjured);
        if (impact != null) tag.putString("Impact", impact);
        return tag;
    }

    static StructureFlight load(CompoundTag tag) {
        return new StructureFlight(tag.hasUUID("Owner") ? tag.getUUID("Owner") : null,
                new Vec3(tag.getDouble("VX"), tag.getDouble("VY"), tag.getDouble("VZ")), tag.getDouble("Speed"), 0,
                tag.getInt("Bounces"), tag.getFloat("Damage"), tag.getBoolean("Conjured"),
                tag.contains("Impact") ? tag.getString("Impact") : null);
    }
}
