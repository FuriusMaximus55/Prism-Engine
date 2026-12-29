package com.furiusmax.prismengine.ai;

import com.furiusmax.prismengine.physics.PrismStructure;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.WallBlock;
import com.furiusmax.prismengine.physics.AnchorBlock;
import com.furiusmax.prismengine.physics.BraceBlock;
import com.furiusmax.prismengine.physics.HelmBlock;
import com.furiusmax.prismengine.physics.MastBlock;

/**
 * Ways to walk around a structure. They are found in its cells, so they stay good while it sails
 */
final class DeckPath {
    private DeckPath() {}

    private static final int LIMIT = 4000;

    /** @return the cells from which a block can be worked by hand */
    static Set<BlockPos> around(BlockPos target) {
        var cells = new java.util.HashSet<BlockPos>();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            for (int up = -1; up <= 1; up++) cells.add(target.relative(side).above(up));
        }
        return cells;
    }

    /** @return the cells to walk through up to one of the goals, or {@code null} if there is no way */
    static List<BlockPos> find(PrismStructure ship, Vec3 from, Set<BlockPos> goals) {
        BlockPos start = BlockPos.containing(ship.toCells(from.add(0, 0.2, 0)));
        if (!walkable(ship, start)) {
            if (walkable(ship, start.below())) start = start.below();
            else if (walkable(ship, start.above())) start = start.above();
        }
        record Reach(BlockPos cell, int cost) {}
        Map<BlockPos, BlockPos> came = new HashMap<>();
        Map<BlockPos, Integer> costs = new HashMap<>();
        var open = new PriorityQueue<Reach>(Comparator.comparingInt(Reach::cost));
        costs.put(start, 0);
        open.add(new Reach(start, 0));
        while (!open.isEmpty() && costs.size() < LIMIT) {
            Reach reach = open.poll();
            BlockPos at = reach.cell();
            if (reach.cost() > costs.get(at)) continue;
            if (goals.contains(at)) {
                List<BlockPos> path = new ArrayList<>();
                for (BlockPos step = at; !step.equals(start); step = came.get(step)) path.add(step);
                Collections.reverse(path);
                if (path.isEmpty()) path.add(at);
                return path;
            }
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (int up : new int[]{0, 1, -1}) {
                    BlockPos next = at.relative(side).above(up);
                    if (!walkable(ship, next)) continue;
                    // Room for the head on the way up or down
                    if (up > 0 && !free(ship, at.above(2))) continue;
                    if (up < 0 && !free(ship, next.above(2))) continue;
                    // Climbing and walking along the side of the ship only when there is no other way
                    int cost = reach.cost() + 2 + (up == 0 ? 0 : 12) + (edge(ship, next) ? 5 : 0);
                    if (cost >= costs.getOrDefault(next, Integer.MAX_VALUE)) continue;
                    costs.put(next, cost);
                    came.put(next, at);
                    open.add(new Reach(next, cost));
                }
            }
        }
        return null;
    }

    /** @return height of the feet of whoever stands in a cell */
    static Vec3 feet(PrismStructure ship, BlockPos cell) {
        double y = cell.getY();
        BlockState in = ship.cells().get(cell), below = ship.cells().get(cell.below());
        if (in != null && !shape(in).isEmpty()) y += shape(in).max(Direction.Axis.Y);
        else if (below != null && !shape(below).isEmpty()) y -= 1 - Math.min(1, shape(below).max(Direction.Axis.Y));
        return new Vec3(cell.getX() + 0.5, y, cell.getZ() + 0.5);
    }

    /** @return whether there is a drop right next to a cell */
    private static boolean edge(PrismStructure ship, BlockPos cell) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = cell.relative(side);
            if (free(ship, next) && free(ship, next.below()) && free(ship, next.below(2))) return true;
        }
        return false;
    }

    private static boolean walkable(PrismStructure ship, BlockPos cell) {
        if (!free(ship, cell) || !free(ship, cell.above()) || free(ship, cell.below())) return false;
        // Nobody walks on top of the gear or along a rail
        Block floor = ship.cells().get(cell.below()).getBlock();
        return !(floor instanceof MastBlock || floor instanceof BraceBlock || floor instanceof AnchorBlock
                || floor instanceof HelmBlock || floor instanceof FenceBlock || floor instanceof WallBlock
                || floor instanceof IronBarsBlock || floor instanceof FenceGateBlock);
    }

    private static boolean free(PrismStructure ship, BlockPos cell) {
        BlockState state = ship.cells().get(cell);
        return state == null || shape(state).isEmpty() || shape(state).max(Direction.Axis.Y) <= 0.25;
    }

    private static VoxelShape shape(BlockState state) {
        return state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }
}
