package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.core.ConeSamples;
import com.furiusmax.prismengine.core.PrismCast;
import com.furiusmax.prismengine.core.PrismDefinition.React;
import com.furiusmax.prismengine.core.PrismDefinition.Rule;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Finds the surfaces a cast passes over and plays the effect its rules give each of them. Everything happens on the
 * client and only once per cast: a few dozen rays, no block is changed.
 */
final class PrismReactions {
    /**
     * @param sound whether this is the spot that plays the sound of its rule
     * @param due age of the casting effect at which the front arrives
     */
    record Spot(Vec3 pos, Rule rule, boolean sound, float due) {}

    private PrismReactions() {
    }

    /**
     * @param caster entity casting, ignored by the rays
     * @param apex where the cast starts
     * @param now age of the casting effect
     * @param out receives the reactions
     */
    static void plan(Entity caster, Vec3 apex, float yaw, float pitch, React react, float now, List<Spot> out) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        double heading = Math.toRadians(yaw), slope = Math.tan(Math.toRadians(-Math.max(-60, Math.min(60, pitch))));
        double spread = Math.tan(Math.toRadians(react.angle()));
        Set<BlockPos> seen = new HashSet<>();
        List<Spot> found = new ArrayList<>();
        for (double[] sample : ConeSamples.of(react.range(), react.angle())) {
            double distance = sample[0], turn = heading + sample[1];
            double x = apex.x - Math.sin(turn) * distance, z = apex.z + Math.cos(turn) * distance;
            // Height of the middle of the cone this far out, and half of its thickness
            double middle = apex.y + distance * slope, half = distance * spread;
            double top = Math.min(apex.y + 1, middle + half + 0.5), bottom = middle - half - 1.8;
            if (top <= bottom) continue;
            BlockHitResult hit = level.clip(new ClipContext(new Vec3(x, top, z), new Vec3(x, bottom, z),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, caster));
            if (hit.getType() == HitResult.Type.MISS || !seen.add(hit.getBlockPos())) continue;
            BlockPos block = hit.getBlockPos();
            Vec3 point = hit.getLocation().add(0, 0.05, 0);
            // A thin plant is easily missed by the ray, which then lands on the ground it grows from
            BlockState over = level.getBlockState(block.above());
            if (!over.isAir() && over.getFluidState().isEmpty() && match(over, react.rules()) != null) {
                block = block.above();
                if (!seen.add(block)) continue;
            }
            BlockState state = level.getBlockState(block);
            Rule rule = match(state, react.rules());
            if (rule == null || crowded(found, rule, point) || walled(level, caster, apex, point)) continue;
            if (rule.burn() > 0) {
                Vec3 offset = state.getOffset(level, block);
                // Flames climb from the foot of the plant, not from where the ray happened to touch it
                point = new Vec3(block.getX() + 0.5 + offset.x, block.getY() + 0.1, block.getZ() + 0.5 + offset.z);
                burn(level, block, state, rule.burn());
            }
            found.add(new Spot(point, rule, false, now + (float) (distance / react.speed())));
        }
        // Too many are thinned out over the whole cone rather than cut off at the far end
        int count = Math.min(react.max(), found.size());
        Set<Rule> heard = new HashSet<>();
        for (int i = 0; i < count; i++) {
            Spot spot = found.get(i * found.size() / count);
            out.add(new Spot(spot.pos(), spot.rule(), heard.add(spot.rule()), spot.due()));
        }
    }

    private static boolean crowded(List<Spot> found, Rule rule, Vec3 point) {
        if (rule.gap() <= 0) return false;
        for (Spot spot : found) {
            if (spot.rule() == rule && spot.pos().distanceToSqr(point) < rule.gap() * rule.gap()) return true;
        }
        return false;
    }

    /** Chars the block, and the other half of a tall plant */
    private static void burn(ClientLevel level, BlockPos pos, BlockState state, float seconds) {
        BurntBlocks.add(pos, state, seconds);
        for (BlockPos other : new BlockPos[] {pos.above(), pos.below()}) {
            BlockState next = level.getBlockState(other);
            if (next.getBlock() == state.getBlock()) BurntBlocks.add(other, next, seconds);
        }
    }

    /** @return whether something solid stands between the caster and the point */
    private static boolean walled(ClientLevel level, Entity caster, Vec3 apex, Vec3 point) {
        Vec3 above = point.add(0, 0.2, 0);
        BlockHitResult hit = level.clip(new ClipContext(apex, above,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return hit.getType() != HitResult.Type.MISS && hit.getLocation().distanceToSqr(above) > 0.6;
    }

    private static Rule match(BlockState state, List<Rule> rules) {
        for (Rule rule : rules) {
            if (matches(state, rule.on())) return rule;
        }
        return null;
    }

    /** @return whether the block is any of those named by id, {@code #tag}, {@code water} or {@code lava} */
    static boolean matches(BlockState state, List<String> targets) {
        for (String on : targets) {
            if (on.equals("water") ? state.getFluidState().is(FluidTags.WATER)
                    : on.equals("lava") ? state.getFluidState().is(FluidTags.LAVA)
                    : on.startsWith("#")
                    ? state.is(TagKey.create(Registries.BLOCK, ResourceLocation.parse(on.substring(1))))
                    : BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(ResourceLocation.parse(on))) {
                return true;
            }
        }
        return false;
    }

    static void play(Spot spot, float yaw, PrismCast cast, int depth, boolean muted) {
        Vec3 pos = spot.pos();
        Rule rule = spot.rule();
        PrismManager.queue(ResourceLocation.parse(rule.prism()), pos, yaw, 0, cast, depth);
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && !muted && spot.sound() && rule.sound() != null) {
            level.playLocalSound(pos.x, pos.y, pos.z,
                    SoundEvent.createVariableRangeEvent(ResourceLocation.parse(rule.sound())), SoundSource.PLAYERS,
                    rule.volume(), rule.pitch(), false);
        }
    }
}
