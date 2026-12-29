package com.furiusmax.prismengine.physics;

import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.api.physics.PhysicsBodyEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Builds a structure out of what a player built around an assembly core, keeping the sea around it in one piece
 */
public final class PrismAssembly {
    private PrismAssembly() {}

    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /**
     * @param player who asks for it
     * @param core the core block entity
     */
    public static void assemble(ServerPlayer player, AssemblyCoreEntity core) {
        ServerLevel level = player.serverLevel();
        ServerLevel storage = PrismBodies.room(level);
        if (storage == null) {
            fail(player, "There are too many structures already");
            return;
        }
        AABB area = core.area();
        BlockPos start = core.getBlockPos();
        int limit = PrismConfig.SHIP_MAX_BLOCKS.get();
        // Everything touching the core, directly or through other blocks, also diagonally as hulls often do
        Set<BlockPos> taken = new LinkedHashSet<>();
        Deque<BlockPos> pending = new ArrayDeque<>();
        taken.add(start);
        pending.add(start);
        while (!pending.isEmpty()) {
            BlockPos from = pending.poll();
            for (BlockPos near : BlockPos.betweenClosed(from.offset(-1, -1, -1), from.offset(1, 1, 1))) {
                if (!area.contains(near.getX() + 0.5, near.getY() + 0.5, near.getZ() + 0.5)
                        || taken.contains(near) || !belongs(level, near, player, core.water())) continue;
                BlockPos found = near.immutable();
                taken.add(found);
                pending.add(found);
                if (taken.size() > limit) {
                    fail(player, "Too big, at most " + limit + " blocks. Shrink the area or raise maxShipBlocks");
                    return;
                }
            }
        }
        if (taken.size() < 2) {
            fail(player, "Nothing is attached to the core inside its area");
            return;
        }
        if (build(level, storage, taken, start, area, core.water()) == null) fail(player, "It could not be assembled");
    }

    /**
     * Used by the physics API
     *
     * @return the structure made of those blocks, or {@code null}
     */
    public static PrismStructure assemble(ServerLevel level, Collection<BlockPos> blocks) {
        Set<BlockPos> taken = new LinkedHashSet<>();
        for (BlockPos pos : blocks) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.getBlock() instanceof LiquidBlock
                    || state.getDestroySpeed(level, pos) < 0 && !(state.getBlock() instanceof NetherPortalBlock)) {
                continue;
            }
            taken.add(pos.immutable());
        }
        if (taken.isEmpty() || taken.size() > PrismConfig.SHIP_MAX_BLOCKS.get()) return null;
        ServerLevel storage = PrismBodies.room(level);
        if (storage == null) return null;
        AABB area = null;
        for (BlockPos pos : taken) area = area == null ? new AABB(pos) : area.minmax(new AABB(pos));
        BlockPos start = BlockPos.containing(area.getCenter());
        return build(level, storage, taken, start, area, false);
    }

    private static PrismStructure build(ServerLevel level, ServerLevel storage, Set<BlockPos> taken, BlockPos start,
                                        AABB area, boolean water) {
        var event = new PhysicsBodyEvent.Assembling(level, Collections.unmodifiableSet(taken));
        if (NeoForge.EVENT_BUS.post(event).isCanceled()) return null;
        int waterline = waterline(level, area);
        List<BlockPos> hold = new ArrayList<>();
        Set<BlockPos> flooded = waterline == Integer.MIN_VALUE ? Set.of()
                : flood(level, area, taken, waterline, hold);
        if (!water) {
            // Waterlogged blocks leave their water behind
            for (BlockPos pos : taken) {
                BlockState state = level.getBlockState(pos);
                if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
                    level.setBlock(pos, state.setValue(BlockStateProperties.WATERLOGGED, false), FLAGS);
                }
            }
        }
        int bottom = taken.stream().mapToInt(BlockPos::getY).min().orElseThrow();
        BlockPos origin = new BlockPos(start.getX(), bottom, start.getZ());
        PrismStructure structure = PrismBodies.assemble(level, storage, taken, origin);
        // The sea closes where the hull was
        for (BlockPos pos : flooded) level.setBlock(pos, Blocks.WATER.defaultBlockState(), FLAGS);
        structure.anchor(hold.stream().map(pos -> pos.subtract(origin)).toList());
        if (!PrismBodies.spawn(level, structure)) return null;
        NeoForge.EVENT_BUS.post(new PhysicsBodyEvent.Assembled(structure));
        return structure;
    }

    private static boolean belongs(ServerLevel level, BlockPos pos, ServerPlayer player, boolean water) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0
                && !(state.getBlock() instanceof LiquidBlock || state.getBlock() instanceof NetherPortalBlock)) {
            return false;
        }
        if (state.getBlock() instanceof LiquidBlock) {
            return water && state.getFluidState().is(FluidTags.WATER) && state.getFluidState().isSource();
        }
        return level.mayInteract(player, pos)
                && !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled();
    }

    /** @return height of the water right outside the area, the sea the structure is floating in */
    private static int waterline(ServerLevel level, AABB area) {
        int minX = (int) area.minX - 1, maxX = (int) area.maxX, minZ = (int) area.minZ - 1, maxZ = (int) area.maxZ;
        int highest = Integer.MIN_VALUE;
        for (int y = (int) area.minY; y < (int) area.maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                if (sea(level, x, y, minZ) || sea(level, x, y, maxZ)) highest = y;
            }
            for (int z = minZ; z <= maxZ; z++) {
                if (sea(level, minX, y, z) || sea(level, maxX, y, z)) highest = y;
            }
        }
        return highest;
    }

    private static boolean sea(ServerLevel level, int x, int y, int z) {
        var fluid = level.getFluidState(new BlockPos(x, y, z));
        return fluid.is(FluidTags.WATER) && fluid.isSource();
    }

    /**
     * Where water goes once the structure leaves: the places of its blocks under the waterline and the air they
     * enclose below it
     *
     * @param hold receives the air inside, which is emptied again when the structure comes back
     */
    private static Set<BlockPos> flood(ServerLevel level, AABB area, Set<BlockPos> taken, int waterline,
                                       List<BlockPos> hold) {
        Set<BlockPos> flooded = new LinkedHashSet<>();
        for (BlockPos pos : taken) {
            if (pos.getY() <= waterline) flooded.add(pos);
        }
        Deque<BlockPos> pending = new ArrayDeque<>(flooded);
        while (!pending.isEmpty()) {
            BlockPos from = pending.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = from.relative(side);
                if (next.getY() > waterline || flooded.contains(next)
                        || !area.contains(next.getX() + 0.5, next.getY() + 0.5, next.getZ() + 0.5)
                        || !level.getBlockState(next).isAir()) continue;
                flooded.add(next);
                hold.add(next);
                pending.add(next);
            }
        }
        return flooded;
    }

    private static void fail(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal(message), true);
    }
}
