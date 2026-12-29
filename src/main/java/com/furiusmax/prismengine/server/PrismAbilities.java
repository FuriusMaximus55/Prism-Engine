package com.furiusmax.prismengine.server;

import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import com.furiusmax.prismengine.core.PrismCast;
import com.furiusmax.prismengine.physics.PrismBlocks;
import com.furiusmax.prismengine.core.anim.PrismAbilityDefinition;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Server side API for abilities: one call plays the animation and runs the timeline of a {@code .prismability}
 * file, seen by everyone nearby
 * <p>
 * Call these from the server thread
 */
public final class PrismAbilities {
    /** An ability in progress */
    private static final class Run {
        final LivingEntity caster;
        final ResourceLocation id;
        final PrismAbilityDefinition ability;
        final ServerLevel level;
        /** Enemy given by whoever started it, {@code null} to aim with the view */
        Entity enemy;
        int ticks, next;
        boolean cancelled;
        /** From 0 to 1 if it was charged, -1 if it was cast at once */
        float power = -1;

        Run(LivingEntity caster, ResourceLocation id, PrismAbilityDefinition ability, ServerLevel level) {
            this.caster = caster;
            this.id = id;
            this.ability = ability;
            this.level = level;
        }
    }

    /** An ability being held */
    private static final class Held {
        final LivingEntity caster;
        final ResourceLocation id;
        final PrismAbilityDefinition ability;
        final ServerLevel level;
        UUID effect;
        int ticks;
        boolean full;

        Held(LivingEntity caster, ResourceLocation id, PrismAbilityDefinition ability, ServerLevel level) {
            this.caster = caster;
            this.id = id;
            this.ability = ability;
            this.level = level;
        }
    }

    private record Cooldown(UUID caster, ResourceLocation ability) {}

    private static final Map<UUID, Held> HELD = new HashMap<>();
    /** Power of the run being advanced, read by the events it fires */
    static float firing;

    private static final List<Run> RUNNING = new ArrayList<>();
    private static final Map<Cooldown, Long> COOLDOWNS = new HashMap<>();

    private PrismAbilities() {}

    /**
     * Starts an ability, replacing the one the caster is in the middle of
     *
     * @param caster who uses it, animations only apply to players
     * @param id ability file
     * @return {@code false} if it is unknown, on cooldown or a listener cancelled it
     */
    public static boolean cast(LivingEntity caster, ResourceLocation id) {
        return cast(caster, id, null);
    }

    /**
     * Like {@link #cast(LivingEntity, ResourceLocation)} against a given enemy
     *
     * @param enemy who its targeted actions reach, {@code null} to aim with the view
     */
    public static boolean cast(LivingEntity caster, ResourceLocation id, Entity enemy) {
        if (!(caster.level() instanceof ServerLevel level) || !caster.isAlive()) return false;
        PrismAbilityDefinition ability = ServerPrisms.ability(id);
        if (ability == null || !ready(caster, level, id)) return false;
        start(caster, level, id, ability, enemy, -1);
        return true;
    }

    /**
     * Starts holding an ability that declares a {@code charge}, until {@link #release}. Other abilities are refused
     *
     * @return {@code false} if it cannot be charged, is on cooldown or a listener cancelled it
     */
    public static boolean startCharge(LivingEntity caster, ResourceLocation id) {
        if (!(caster.level() instanceof ServerLevel level) || !caster.isAlive()) return false;
        PrismAbilityDefinition ability = ServerPrisms.ability(id);
        if (ability == null || ability.charge() == null || !ready(caster, level, id)) return false;
        cancel(caster);
        Held held = new Held(caster, id, ability, level);
        var charge = ability.charge();
        if (charge.prism() != null) held.effect = hold(caster, charge.prism());
        if (charge.animation() != null && caster instanceof ServerPlayer player) {
            PrismAnimations.play(player, ResourceLocation.parse(charge.animation()));
        }
        HELD.put(caster.getUUID(), held);
        return true;
    }

    /**
     * Lets go of the ability being held, casting it with the power it gathered
     *
     * @return {@code false} if nothing was held or it was let go too soon
     */
    public static boolean release(LivingEntity caster) {
        Held held = HELD.get(caster.getUUID());
        if (held == null || held.caster != caster) return false;
        HELD.remove(caster.getUUID());
        float seconds = held.ticks / 20f;
        var charge = held.ability.charge();
        boolean enough = seconds >= charge.min() && caster.isAlive() && caster.level() == held.level;
        // The animation of the cast takes over from the one of holding, stopping it first would jerk
        drop(held, !enough || held.ability.animation() == null);
        if (enough) start(caster, held.level, held.id, held.ability, null, charge.power(seconds));
        return enough;
    }

    /** @return the ability the caster is holding, {@code null} for none */
    public static ResourceLocation charging(Entity caster) {
        Held held = HELD.get(caster.getUUID());
        return held == null ? null : held.id;
    }

    /** @return power gathered so far by the ability being held, from 0 to 1 */
    public static float charge(Entity caster) {
        Held held = HELD.get(caster.getUUID());
        return held == null ? 0 : held.ability.charge().power(held.ticks / 20f);
    }

    private static boolean ready(LivingEntity caster, ServerLevel level, ResourceLocation id) {
        Long until = COOLDOWNS.get(new Cooldown(caster.getUUID(), id));
        if (until != null && level.getServer().overworld().getGameTime() < until) return false;
        return !NeoForge.EVENT_BUS.post(new PrismAbilityEvent.Cast(caster, id)).isCanceled();
    }

    private static UUID hold(LivingEntity caster, String prism) {
        return PrismEffects.attach(caster, ResourceLocation.parse(prism), caster.getViewYRot(1),
                caster.getViewXRot(1), PrismCast.NONE);
    }

    private static void drop(Held held, boolean stopAnimation) {
        if (held.effect != null) PrismEffects.stop(held.level.getServer(), held.effect);
        if (stopAnimation && held.ability.charge().animation() != null && held.caster instanceof ServerPlayer player) {
            PrismAnimations.stop(player);
        }
    }

    /** Lets go of everything without casting, before the world is saved */
    static void dropCharges() {
        for (Held held : HELD.values()) drop(held, false);
        HELD.clear();
    }

    private static void tickCharges() {
        for (Held held : new ArrayList<>(HELD.values())) {
            var charge = held.ability.charge();
            // Also given up on if whoever started it never lets go
            if (!held.caster.isAlive() || held.caster.isRemoved() || held.caster.level() != held.level
                    || held.ticks > (charge.max() + 30) * 20) {
                HELD.remove(held.caster.getUUID());
                drop(held, true);
                continue;
            }
            held.ticks++;
            if (held.full || held.ticks < charge.max() * 20) continue;
            held.full = true;
            if (charge.auto()) {
                release(held.caster);
            } else if (charge.fullPrism() != null) {
                if (held.effect != null) PrismEffects.stop(held.level.getServer(), held.effect);
                held.effect = hold(held.caster, charge.fullPrism());
            }
        }
    }

    private static void start(LivingEntity caster, ServerLevel level, ResourceLocation id,
                              PrismAbilityDefinition ability, Entity enemy, float power) {
        if (ability.cooldown() > 0) {
            COOLDOWNS.put(new Cooldown(caster.getUUID(), id),
                    level.getServer().overworld().getGameTime() + (long) Math.ceil(ability.cooldown() * 20));
        }
        cancel(caster);
        if (ability.animation() != null && caster instanceof ServerPlayer player) {
            PrismAnimations.play(player, ResourceLocation.parse(ability.animation()));
        }
        Run run = new Run(caster, id, ability, level);
        run.enemy = enemy;
        run.power = power;
        // Whatever starts at the first instant does not wait for the next tick
        advance(run);
        if (run.next < ability.actions().size()) RUNNING.add(run);
    }

    /**
     * Interrupts what the caster was doing: pending actions are dropped and the animation blends out
     *
     * @return whether there was anything to interrupt
     */
    public static boolean cancel(Entity caster) {
        boolean found = false;
        Held held = HELD.get(caster.getUUID());
        if (held != null && held.caster == caster) {
            HELD.remove(caster.getUUID());
            drop(held, true);
            found = true;
        }
        for (Run run : RUNNING) {
            if (run.caster != caster || run.cancelled) continue;
            run.cancelled = true;
            found = true;
        }
        if (found && caster instanceof ServerPlayer player) PrismAnimations.stop(player);
        return found;
    }

    /** @return whether the caster is in the middle of an ability */
    public static boolean casting(Entity caster) {
        for (Run run : RUNNING) {
            if (run.caster == caster && !run.cancelled) return true;
        }
        return false;
    }

    static void tick() {
        tickCharges();
        // A copy, listeners of an action may cast or cancel
        for (Run run : new ArrayList<>(RUNNING)) {
            if (run.cancelled) continue;
            if (!run.caster.isAlive() || run.caster.isRemoved() || run.caster.level() != run.level) {
                run.cancelled = true;
                continue;
            }
            run.ticks++;
            advance(run);
        }
        RUNNING.removeIf(run -> run.cancelled || run.next >= run.ability.actions().size());
    }

    static void clear() {
        RUNNING.clear();
        HELD.clear();
        COOLDOWNS.clear();
    }

    private static void advance(Run run) {
        var actions = run.ability.actions();
        while (!run.cancelled && run.next < actions.size() && actions.get(run.next).at() * 20 <= run.ticks + 1e-3f) {
            firing = Math.max(0, run.power);
            var action = actions.get(run.next++);
            perform(run, run.power < 0 ? action : powered(action, run.ability.charge(), run.power));
            firing = 0;
        }
    }

    /** @return the action grown to the power of the charge */
    private static PrismAbilityDefinition.Action powered(PrismAbilityDefinition.Action a,
                                                         PrismAbilityDefinition.Charge charge, float power) {
        float scale = charge.scaleMin() + (charge.scaleMax() - charge.scaleMin()) * power;
        float strength = charge.strengthMin() + (charge.strengthMax() - charge.strengthMin()) * power;
        PrismCast cast = new PrismCast(a.cast().tint(), a.cast().scale() * scale, a.cast().hand());
        var b = a.blocks();
        if (b != null) {
            b = new PrismAbilityDefinition.BlockMove(b.move(), b.radius(), b.height(), b.seconds(),
                    b.speed() * strength, b.damage() * strength, b.bounces(), b.hold(), b.block());
        }
        return new PrismAbilityDefinition.Action(a.at(), a.kind(), a.prism(), a.target(), a.impact(), a.name(),
                a.speed(), a.gravity(), a.seek(), cast, a.range(), a.jumps(), a.radius(), a.angle(),
                a.strength() * strength, a.lift() * strength, b);
    }

    private static void perform(Run run, PrismAbilityDefinition.Action action) {
        perform(run.caster, run.level, run.id, action, run.enemy);
    }

    /**
     * Does one action of a timeline
     *
     * @param source ability or trigger asking for it, given to listeners
     * @param enemy who it was started against, {@code null} to aim with the view
     */
    static void perform(LivingEntity caster, ServerLevel level, ResourceLocation source,
                        PrismAbilityDefinition.Action action, Entity enemy) {
        float yaw = caster.getViewYRot(1), pitch = caster.getViewXRot(1);
        switch (action.kind()) {
            case EVENT -> NeoForge.EVENT_BUS.post(new PrismAbilityEvent.Action(caster, source, action.name()));
            case PUSH -> push(caster, level, source, action);
            case BLOCKS -> PrismBlocks.perform(caster, level, action);
            case PRISM -> {
                ResourceLocation prism = ResourceLocation.parse(action.prism());
                if (action.target().needsEnemy() || action.target() == PrismAbilityDefinition.Target.AREA) {
                    reach(caster, level, source, action, prism, enemy);
                    return;
                }
                switch (action.target()) {
                    case HAND -> PrismEffects.attach(caster, prism, yaw, pitch, action.cast());
                    case SELF -> PrismEffects.attach(caster, prism, false, yaw, pitch, action.cast());
                    default -> {
                        Vec3 eye = caster.getEyePosition(), look = caster.getViewVector(1);
                        Vec3 pos = eye.add(look.scale(3));
                        if (action.target() == PrismAbilityDefinition.Target.LOOK) {
                            pos = level.clip(new ClipContext(eye, eye.add(look.scale(32)),
                                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster)).getLocation();
                        }
                        PrismEffects.spawn(level, prism, pos, yaw, pitch, action.cast());
                    }
                }
            }
            case PROJECTILE -> {
                var shot = PrismProjectile.of(ResourceLocation.parse(action.prism())).from(caster)
                        .speed(action.speed()).gravity(action.gravity()).cast(action.cast());
                if (action.impact() != null) shot.impact(ResourceLocation.parse(action.impact()));
                if (action.seek()) {
                    Entity target = enemy != null ? enemy : PrismTargets.aimedAt(caster, 32);
                    if (target != null) shot.homing(target, 180);
                }
                shot.launch();
            }
        }
    }

    /**
     * Throws back at once what stands in a cone in front of the caster: creatures, dropped items and projectiles.
     * It does no damage, listen to {@link PrismAbilityEvent.Reach} to add it
     */
    private static void push(LivingEntity caster, ServerLevel level, ResourceLocation source,
                             PrismAbilityDefinition.Action action) {
        Vec3 eye = caster.getEyePosition(), look = caster.getViewVector(1);
        float range = action.range();
        double narrowest = Math.cos(Math.toRadians(action.angle()));
        int index = 0;
        for (Entity target : level.getEntities(caster, caster.getBoundingBox().inflate(range),
                e -> e instanceof LivingEntity || e instanceof ItemEntity || e instanceof Projectile)) {
            if (target.isSpectator() || !caster.hasLineOfSight(target)) continue;
            if (target instanceof Player other) {
                if (other.getAbilities().flying || caster instanceof Player self && !self.canHarmPlayer(other)) continue;
            }
            // The part of the body closest to where the caster aims, so small and nearby creatures are not missed
            AABB box = target.getBoundingBox();
            Vec3 center = box.getCenter();
            Vec3 aimed = eye.add(look.scale(Math.max(0, Math.min(range, center.subtract(eye).dot(look)))));
            Vec3 to = new Vec3(Math.max(box.minX, Math.min(box.maxX, aimed.x)),
                    Math.max(box.minY, Math.min(box.maxY, aimed.y)),
                    Math.max(box.minZ, Math.min(box.maxZ, aimed.z))).subtract(eye);
            double distance = to.length();
            if (distance > range || distance > 1 && to.dot(look) / distance < narrowest) continue;
            Vec3 away = center.subtract(eye).multiply(1, 0, 1).normalize().add(look.multiply(1, 0, 1).normalize())
                    .normalize();
            double held = target instanceof LivingEntity living
                    ? Math.max(0, 1 - living.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)) : 1;
            double force = action.strength() * (1 - 0.4 * distance / range) * held;
            target.push(away.x * force, (action.lift() + Math.max(0, look.y) * force) * held, away.z * force);
            // Players move on their own client, which has to be told
            target.hurtMarked = true;
            if (target instanceof LivingEntity living) reached(caster, source, living, index++);
        }
    }

    /** The actions that reach other creatures */
    private static void reach(LivingEntity caster, ServerLevel level, ResourceLocation source,
                              PrismAbilityDefinition.Action action, ResourceLocation prism, Entity given) {
        float yaw = caster.getViewYRot(1), pitch = caster.getViewXRot(1);
        if (action.target() == PrismAbilityDefinition.Target.AREA) {
            int index = 0;
            for (LivingEntity target : PrismTargets.area(caster, action.radius())) {
                PrismEffects.attach(target, prism, false, yaw, pitch, action.cast());
                reached(caster, source, target, index++);
            }
            return;
        }
        LivingEntity enemy = given instanceof LivingEntity living && !living.isRemoved()
                ? living : PrismTargets.aimedAt(caster, action.range());
        if (enemy == null) {
            // A beam into thin air still shows, something on an enemy has nowhere to be
            if (action.target() != PrismAbilityDefinition.Target.ENEMY) {
                PrismEffects.attach(caster, prism, yaw, pitch, action.cast());
            }
            return;
        }
        switch (action.target()) {
            case ENEMY -> {
                // Something just killed cannot carry an effect, leave it where it was
                if (enemy.isAlive()) PrismEffects.attach(enemy, prism, false, yaw, pitch, action.cast());
                else PrismEffects.spawn(level, prism, enemy.getBoundingBox().getCenter(), yaw, pitch, action.cast());
                reached(caster, source, enemy, 0);
            }
            case BEAM -> {
                PrismEffects.link(caster, enemy, prism, action.cast());
                reached(caster, source, enemy, 0);
            }
            default -> {
                List<LivingEntity> path = PrismTargets.chain(caster, enemy, action.jumps(), action.radius());
                PrismEffects.chain(caster, path, prism, action.cast());
                for (int i = 0; i < path.size(); i++) reached(caster, source, path.get(i), i);
            }
        }
    }

    private static void reached(LivingEntity caster, ResourceLocation source, LivingEntity target, int index) {
        NeoForge.EVENT_BUS.post(new PrismAbilityEvent.Reach(caster, source, target, index));
    }
}
