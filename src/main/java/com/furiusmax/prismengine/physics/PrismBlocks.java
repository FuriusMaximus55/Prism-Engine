package com.furiusmax.prismengine.physics;

import com.furiusmax.prismengine.core.anim.PrismAbilityDefinition;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What abilities can do with the terrain: lift it, raise a wall, rip a piece up and throw it, or call a meteor
 */
public final class PrismBlocks {
    private PrismBlocks() {}

    /**
     * Does a blocks action of an ability. Call it on the server thread
     *
     * @param caster who does it, protections are checked for players
     * @param level level of the caster
     * @param action action of kind {@code blocks}
     */
    public static void perform(LivingEntity caster, ServerLevel level, PrismAbilityDefinition.Action action) {
        var move = action.blocks();
        ServerPlayer player = caster instanceof ServerPlayer p ? p : null;
        switch (move.move()) {
            case RAISE -> PrismBodies.raise(level, caster.blockPosition(), move.radius(), move.height(),
                    move.seconds(), player);
            case WALL -> wall(caster, level, move, player);
            case THROW -> hurl(caster, level, move, action.impact(), player);
            case METEOR -> meteor(caster, level, move, action);
        }
    }

    /** A line of ground across the view goes up by its own height, which leaves a wall over a trench */
    private static void wall(LivingEntity caster, ServerLevel level, PrismAbilityDefinition.BlockMove move,
                             ServerPlayer player) {
        ServerLevel storage = PrismBodies.room(level);
        if (storage == null) return;
        Vec3 look = caster.getViewVector(1).multiply(1, 0, 1).normalize();
        if (look.lengthSqr() < 0.5) return;
        Vec3 across = new Vec3(-look.z, 0, look.x);
        Vec3 middle = caster.position().add(look.scale(3));
        int height = Mth.clamp(Math.round(move.height()), 1, 12);
        int half = Math.max(1, move.radius() + 1);
        Set<BlockPos> taken = new LinkedHashSet<>();
        for (double side = -half; side <= half; side += 0.5) {
            BlockPos surface = surface(level, BlockPos.containing(middle.add(across.scale(side))));
            if (surface == null) continue;
            for (int i = 0; i < height; i++) {
                BlockPos at = surface.below(i);
                if (!PrismBodies.movable(level, at, player)) break;
                taken.add(at);
            }
        }
        if (taken.isEmpty()) return;
        int bottom = taken.stream().mapToInt(BlockPos::getY).min().orElseThrow();
        BlockPos origin = new BlockPos(Mth.floor(middle.x), bottom, Mth.floor(middle.z));
        PrismStructure structure = PrismBodies.assemble(level, storage, taken, origin);
        structure.setLift(height, move.seconds(), Math.max(4, height * 2));
        PrismBodies.spawn(level, structure);
    }

    /** A lump of the ground aimed at floats up, follows the view for a moment and is thrown */
    private static void hurl(LivingEntity caster, ServerLevel level, PrismAbilityDefinition.BlockMove move,
                             String impact, ServerPlayer player) {
        ServerLevel storage = PrismBodies.room(level);
        if (storage == null) return;
        BlockPos aimed = aim(caster, level, 24);
        if (aimed == null) {
            Vec3 ahead = caster.position().add(caster.getViewVector(1).multiply(1, 0, 1).normalize().scale(3));
            aimed = surface(level, BlockPos.containing(ahead));
        }
        if (aimed == null) return;
        int radius = Mth.clamp(move.radius(), 0, 3);
        Set<BlockPos> taken = new LinkedHashSet<>();
        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= 0; y++) {
                for (int z = -radius; z <= radius; z++) {
                    if (x * x + y * y + z * z > radius * radius + radius) continue;
                    BlockPos at = aimed.offset(x, y, z);
                    if (PrismBodies.movable(level, at, player)) taken.add(at);
                }
            }
        }
        if (taken.isEmpty()) return;
        PrismBodies.keepPairs(level, player, taken);
        int bottom = taken.stream().mapToInt(BlockPos::getY).min().orElseThrow();
        PrismStructure structure = PrismBodies.assemble(level, storage, taken,
                new BlockPos(aimed.getX(), bottom, aimed.getZ()));
        int hold = Math.max(8, Math.round(move.hold() * 20));
        structure.setFlight(new StructureFlight(caster.getUUID(), Vec3.ZERO, move.speed() / 20, hold,
                move.bounces(), move.damage(), false, impact));
        PrismBodies.spawn(level, structure);
    }

    /** A rock made out of nothing falls from the sky on what is aimed at */
    private static void meteor(LivingEntity caster, ServerLevel level, PrismAbilityDefinition.BlockMove move,
                               PrismAbilityDefinition.Action action) {
        ServerLevel storage = PrismBodies.room(level);
        if (storage == null) return;
        BlockPos aimed = aim(caster, level, 48);
        if (aimed == null) return;
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(move.block()));
        BlockState state = block.defaultBlockState();
        if (state.isAir() || state.hasBlockEntity()) return;
        int radius = Mth.clamp(move.radius(), 0, 3);
        int plot = PrismPlots.allocate(storage);
        BlockPos anchor = PrismPlots.anchor(plot);
        Set<BlockPos> cells = new LinkedHashSet<>();
        for (int x = -radius; x <= radius; x++) {
            for (int y = 0; y <= radius * 2; y++) {
                for (int z = -radius; z <= radius; z++) {
                    int up = y - radius;
                    if (x * x + up * up + z * z > radius * radius + radius) continue;
                    BlockPos cell = new BlockPos(x, y, z);
                    storage.setBlock(anchor.offset(cell), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    cells.add(cell);
                }
            }
        }
        Vec3 target = Vec3.atBottomCenterOf(aimed.above());
        Vec3 back = caster.position().subtract(target).multiply(1, 0, 1).normalize();
        BlockPos start = BlockPos.containing(target.add(back.scale(12)).add(0, 28, 0));
        PrismStructure structure = new PrismStructure(PrismBodies.STRUCTURE.get(), level);
        structure.setUp(storage, plot, start, cells);
        double speed = move.speed() / 20;
        Vec3 velocity = target.subtract(structure.position()).normalize().scale(speed);
        structure.setFlight(new StructureFlight(caster.getUUID(), velocity, speed, 0, 0, move.damage(), true,
                action.impact()));
        PrismBodies.spawn(level, structure);
    }

    private static BlockPos aim(LivingEntity caster, ServerLevel level, double range) {
        Vec3 eye = caster.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(caster.getViewVector(1).scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
    }

    /** First solid block with room above, near a height */
    private static BlockPos surface(ServerLevel level, BlockPos near) {
        BlockPos.MutableBlockPos pos = near.mutable().move(0, 3, 0);
        for (int i = 0; i < 8; i++, pos.move(0, -1, 0)) {
            if (PrismBodies.solid(level, pos) && !PrismBodies.solid(level, pos.above())) return pos.immutable();
        }
        return null;
    }
}
