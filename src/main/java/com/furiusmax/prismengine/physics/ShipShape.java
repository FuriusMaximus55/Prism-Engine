package com.furiusmax.prismengine.physics;

import com.furiusmax.prismengine.PrismConfig;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * What the blocks of a ship mean for how it floats and sails: weight, the room its hull keeps dry and its sails.
 * A block of water weighs 1
 */
public final class ShipShape {
    /** Total weight */
    public final double mass;
    /** Center of the weight, in cells */
    public final Vec3 weightCenter;
    /** Height of each mast that carries a sail, by the cell of its foot */
    public final Map<BlockPos, Integer> masts = new HashMap<>();
    /**
     * A fore and aft sail that fits on a mast
     *
     * @param low height of the boom over the foot of the mast
     * @param length of the boom
     * @param peak highest the sail reaches
     */
    public record Gaff(float low, float length, float peak) {}

    private final Map<BlockPos, BlockState> blocks;
    private final Map<Direction, Map<BlockPos, Gaff>> gaffs = new HashMap<>();
    /** Area of the sails of its masts */
    public final double sails;
    /** Cells where the sea has to be hidden: the dry inside and the partly filled blocks around it */
    public final Set<BlockPos> lid = new HashSet<>();
    /** Air the hull keeps water out of. A hole below the water lets it in */
    public final Set<BlockPos> interior = new HashSet<>();
    /** Blocks with a free side, what can hit the world */
    public final List<BlockPos> surface = new ArrayList<>();
    /** Everything that pushes water aside, by height */
    private final Map<Integer, List<BlockPos>> layers = new HashMap<>();
    private final int bottom, top;
    public final int width, length;
    /** Highest cell of each column of the inside that is open to the sky, where the sea can pour in */
    public final List<BlockPos> openings = new ArrayList<>();
    /** Blocks that push water aside */
    public final int hullBlocks;

    /**
     * @param cells blocks of the ship
     * @param room inside it had while whole, which still counts for how it floats after a breach
     */
    public ShipShape(Map<BlockPos, BlockState> cells, Set<BlockPos> room) {
        blocks = cells;
        double total = 0, x = 0, y = 0, z = 0;
        double canvas = 0;
        int minX = 0, minY = 0, minZ = 0, maxX = 0, maxY = 0, maxZ = 0;
        Set<BlockPos> hull = new HashSet<>();
        for (var entry : cells.entrySet()) {
            BlockPos cell = entry.getKey();
            BlockState state = entry.getValue();
            double weight = weight(state);
            total += weight;
            x += weight * (cell.getX() + 0.5);
            y += weight * (cell.getY() + 0.5);
            z += weight * (cell.getZ() + 0.5);
            if (state.getBlock() instanceof MastBlock && !isMast(cells, cell.below())) {
                int height = 1;
                while (isMast(cells, cell.above(height))) height++;
                if (height >= MastBlock.SHORTEST) {
                    canvas += MastBlock.sailWidth(height) * MastBlock.sailDrop(height);
                    masts.put(cell, height);
                }
            }
            if (!state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) hull.add(cell);
            for (Direction side : Direction.values()) {
                if (!cells.containsKey(cell.relative(side))) {
                    surface.add(cell);
                    break;
                }
            }
            minX = Math.min(minX, cell.getX());
            minY = Math.min(minY, cell.getY());
            minZ = Math.min(minZ, cell.getZ());
            maxX = Math.max(maxX, cell.getX());
            maxY = Math.max(maxY, cell.getY());
            maxZ = Math.max(maxZ, cell.getZ());
        }
        mass = total;
        weightCenter = total > 0 ? new Vec3(x / total, y / total, z / total) : Vec3.ZERO;
        sails = canvas;
        bottom = minY;
        top = maxY;
        width = maxX - minX + 1;
        length = maxZ - minZ + 1;
        for (int level = minY; level <= maxY; level++) {
            fill(level, hull, minX - 1, maxX + 1, minZ - 1, maxZ + 1);
        }
        hullBlocks = hull.size();
        for (BlockPos cell : room) {
            if (!interior.contains(cell) && !hull.contains(cell) && layers.containsKey(cell.getY())) {
                layers.get(cell.getY()).add(cell);
                lid.add(cell);
            }
        }
        lid.addAll(interior);
        Map<BlockPos, BlockPos> highest = new HashMap<>();
        for (BlockPos cell : lid) {
            if (hull.contains(cell)) continue;
            boolean covered = false;
            for (int above = cell.getY() + 1; above <= maxY && !covered; above++) {
                covered = hull.contains(new BlockPos(cell.getX(), above, cell.getZ()));
            }
            if (!covered) {
                highest.merge(new BlockPos(cell.getX(), 0, cell.getZ()), cell, (a, b) -> a.getY() > b.getY() ? a : b);
            }
        }
        openings.addAll(highest.values());
        for (BlockPos cell : hull) {
            if (Block.isShapeFullBlock(cells.get(cell).getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))) {
                continue;
            }
            for (Direction side : Direction.values()) {
                if (interior.contains(cell.relative(side))) {
                    lid.add(cell);
                    break;
                }
            }
        }
    }

    /**
     * The boom has to swing over whatever stands abaft the mast, so it goes higher over a raised deck, and gets
     * shorter if that is not enough
     *
     * @return the gaff sail of a mast, or {@code null} if there is no room for one
     */
    public Gaff gaff(BlockPos foot, Direction bow) {
        Map<BlockPos, Gaff> known = gaffs.computeIfAbsent(bow, way -> new HashMap<>());
        if (!known.containsKey(foot)) known.put(foot, fit(foot, bow));
        return known.get(foot);
    }

    private Gaff fit(BlockPos foot, Direction bow) {
        Integer height = masts.get(foot);
        if (height == null || height < MastBlock.GAFF) return null;
        Direction right = bow.getClockWise();
        float full = MastBlock.boom(height);
        for (float length : new float[]{full, full * 0.75f, full * 0.55f}) {
            double highest = 0;
            for (var entry : blocks.entrySet()) {
                BlockPos cell = entry.getKey();
                int rise = cell.getY() - foot.getY();
                if (rise < 0 || rise >= height || entry.getValue().getBlock() instanceof MastBlock) continue;
                int dx = cell.getX() - foot.getX(), dz = cell.getZ() - foot.getZ();
                double aft = -(dx * bow.getStepX() + dz * bow.getStepZ());
                double side = Math.abs(dx * right.getStepX() + dz * right.getStepZ());
                double far = Math.hypot(aft, side);
                // Only what lies where the boom swings
                if (far < 0.7 || far > length + 0.7 || Math.atan2(side, aft) > Math.toRadians(80)) continue;
                var shape = entry.getValue().getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                if (!shape.isEmpty()) highest = Math.max(highest, rise + shape.max(Direction.Axis.Y));
            }
            float low = (float) Math.max(2.3, highest + 0.5);
            if (low <= height * 0.45f) return new Gaff(low, length, low + (height - low) * 0.5f);
        }
        return null;
    }

    private static boolean isMast(Map<BlockPos, BlockState> cells, BlockPos cell) {
        BlockState state = cells.get(cell);
        return state != null && state.getBlock() instanceof MastBlock;
    }

    /**
     * Finds the air of one layer that is walled in all around and has something under it. Done from the bottom up,
     * so a hole in the floor or the side floods whatever is over it
     */
    private void fill(int y, Set<BlockPos> hull, int minX, int maxX, int minZ, int maxZ) {
        List<BlockPos> layer = layers.computeIfAbsent(y, key -> new ArrayList<>());
        Set<BlockPos> seen = new HashSet<>();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                BlockPos start = new BlockPos(x, y, z);
                if (hull.contains(start)) {
                    layer.add(start);
                    continue;
                }
                if (seen.contains(start)) continue;
                List<BlockPos> region = new ArrayList<>();
                Deque<BlockPos> pending = new ArrayDeque<>();
                pending.add(start);
                seen.add(start);
                boolean closed = true;
                while (!pending.isEmpty()) {
                    BlockPos at = pending.poll();
                    region.add(at);
                    if (at.getX() <= minX || at.getX() >= maxX || at.getZ() <= minZ || at.getZ() >= maxZ
                            || !hull.contains(at.below()) && !interior.contains(at.below())) closed = false;
                    for (Direction side : Direction.Plane.HORIZONTAL) {
                        BlockPos next = at.relative(side);
                        if (next.getX() < minX || next.getX() > maxX || next.getZ() < minZ || next.getZ() > maxZ
                                || hull.contains(next) || !seen.add(next)) continue;
                        pending.add(next);
                    }
                }
                if (closed) {
                    interior.addAll(region);
                    layer.addAll(region);
                }
            }
        }
    }

    /**
     * @param extra weight on top of its blocks, such as water that got in
     * @return how deep it sits, as a height in cells, or {@link Double#NaN} if it weighs more than the water it
     * can push aside and sinks
     */
    public double draft(double extra) {
        double left = mass + extra;
        for (int y = bottom; y <= top; y++) {
            int volume = layers.get(y).size();
            if (volume > 0 && left <= volume) return y + left / volume;
            left -= volume;
        }
        return Double.NaN;
    }

    /** @return center of the water pushed aside at a draft, where the water holds it up */
    public Vec3 buoyancyCenter(double draft) {
        double total = 0, x = 0, z = 0;
        for (int y = bottom; y <= top && y < draft; y++) {
            double part = Math.min(1, draft - y);
            for (BlockPos cell : layers.get(y)) {
                total += part;
                x += part * (cell.getX() + 0.5);
                z += part * (cell.getZ() + 0.5);
            }
        }
        return total > 0 ? new Vec3(x / total, 0, z / total) : new Vec3(weightCenter.x, 0, weightCenter.z);
    }

    private static double weight(BlockState state) {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        for (String entry : PrismConfig.BLOCK_WEIGHTS.get()) {
            int split = entry.indexOf('=');
            if (split > 0 && entry.substring(0, split).trim().equals(id)) {
                try {
                    return Double.parseDouble(entry.substring(split + 1).trim());
                } catch (NumberFormatException e) {
                    break;
                }
            }
        }
        double weight;
        if (state.is(BlockTags.WOOL)) weight = 0.1;
        else if (state.is(BlockTags.LEAVES)) weight = 0.1;
        else if (state.getSoundType() == SoundType.METAL || state.getSoundType() == SoundType.ANVIL) weight = 5;
        else if (state.is(BlockTags.MINEABLE_WITH_AXE)) weight = 0.45;
        else if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) weight = 2.2;
        else if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) weight = 1.5;
        else weight = 0.4;
        if (state.is(BlockTags.SLABS)) weight *= 0.5;
        // Torches, rails and the like hardly count
        if (state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) weight *= 0.1;
        return weight;
    }
}
