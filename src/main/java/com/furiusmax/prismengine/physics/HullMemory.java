package com.furiusmax.prismengine.physics;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a ship was like while it was whole: the room inside and the walls that kept it dry. A wall that is missing
 * now is a breach, and putting a block back repairs it
 */
public final class HullMemory {
    final Set<BlockPos> room = new HashSet<>();
    final Set<BlockPos> walls = new HashSet<>();

    /** Adds what is dry and walled in now */
    void learn(ShipShape shape, Map<BlockPos, BlockState> cells) {
        room.addAll(shape.interior);
        for (BlockPos cell : shape.interior) {
            for (Direction side : Direction.values()) {
                BlockPos next = cell.relative(side);
                if (side != Direction.UP && barrier(cells, next)) walls.add(next.immutable());
            }
        }
    }

    /** @return walls that are gone and let the outside in */
    List<BlockPos> breaches(ShipShape shape, Map<BlockPos, BlockState> cells) {
        List<BlockPos> open = new ArrayList<>();
        for (BlockPos wall : walls) {
            if (!barrier(cells, wall) && !shape.interior.contains(wall)) open.add(wall);
        }
        return open;
    }

    /** @return height, in cells, that an amount of water fills the room up to */
    double level(double water) {
        if (water <= 0 || room.isEmpty()) return -1000;
        TreeMap<Integer, Integer> layers = new TreeMap<>();
        room.forEach(cell -> layers.merge(cell.getY(), 1, Integer::sum));
        for (var layer : layers.entrySet()) {
            if (water <= layer.getValue()) return layer.getKey() + water / layer.getValue();
            water -= layer.getValue();
        }
        return layers.lastKey() + 1;
    }

    private static boolean barrier(Map<BlockPos, BlockState> cells, BlockPos cell) {
        BlockState state = cells.get(cell);
        return state != null && !state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }
}
