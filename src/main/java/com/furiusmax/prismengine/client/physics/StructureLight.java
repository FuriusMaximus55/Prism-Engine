package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.PrismStructure;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Block light of the torches, lamps and lit furnaces of a structure. The world does not know about them, so it
 * is spread here, again only when the structure changes.
 */
public final class StructureLight {
    private StructureLight() {}

    private static final Map<PrismStructure, Spread> CACHE = new WeakHashMap<>();

    private record Spread(int version, Map<BlockPos, Integer> levels) {}

    /**
     * @param structure structure with the lights
     * @return light level by cell, only for the cells that receive some
     */
    static Map<BlockPos, Integer> of(PrismStructure structure) {
        Spread known = CACHE.get(structure);
        if (known == null || known.version() != structure.version()) {
            known = new Spread(structure.version(), spread(structure.cells()));
            CACHE.put(structure, known);
        }
        return known.levels();
    }

    /**
     * Used for whoever stands on or near a structure
     *
     * @param pos position in the world
     * @return light the structures shine there
     */
    public static int at(net.minecraft.world.level.Level level, BlockPos pos) {
        int light = 0;
        for (PrismStructure structure : PrismStructure.in(level)) {
            Vec3 cell = structure.frame().toCells(Vec3.atCenterOf(pos));
            light = Math.max(light, of(structure).getOrDefault(BlockPos.containing(cell), 0));
        }
        return light;
    }

    private static Map<BlockPos, Integer> spread(Map<BlockPos, BlockState> cells) {
        Map<BlockPos, Integer> levels = new HashMap<>();
        ArrayDeque<BlockPos> pending = new ArrayDeque<>();
        cells.forEach((cell, state) -> {
            int emission = state.getLightEmission(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (emission > 0) {
                levels.put(cell, emission);
                pending.add(cell);
            }
        });
        while (!pending.isEmpty()) {
            BlockPos from = pending.poll();
            int level = levels.get(from);
            for (Direction side : Direction.values()) {
                BlockPos next = from.relative(side);
                BlockState state = cells.get(next);
                int reached = level - (state == null ? 1
                        : Math.max(1, state.getLightBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)));
                if (reached <= levels.getOrDefault(next, 0)) continue;
                levels.put(next, reached);
                pending.add(next);
            }
        }
        return levels;
    }
}
