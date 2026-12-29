package com.furiusmax.prismengine.physics;

import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * Where a structure is at one moment, to go between the world and its cells. A cell at x, y, z fills the space from
 * x, y, z to x + 1, y + 1, z + 1.
 *
 * @param zero world position of the corner of cell 0, 0, 0 while not rotated
 * @param pivot point it turns around, in cells
 * @param turn its orientation
 */
public record StructureFrame(Vec3 zero, Vec3 pivot, Quaterniond turn) {
    /**
     * @param cells point in cells
     * @return that point in the world
     */
    public Vec3 toWorld(Vec3 cells) {
        return zero.add(pivot).add(turn(cells.subtract(pivot)));
    }

    /**
     * @param world point in the world
     * @return that point in cells
     */
    public Vec3 toCells(Vec3 world) {
        return pivot.add(unturn(world.subtract(zero).subtract(pivot)));
    }

    /** @return a direction of the structure as seen in the world */
    public Vec3 turn(Vec3 direction) {
        Vector3d v = turn.transform(new Vector3d(direction.x, direction.y, direction.z));
        return new Vec3(v.x, v.y, v.z);
    }

    /** @return a direction of the world as the structure sees it */
    public Vec3 unturn(Vec3 direction) {
        Vector3d v = turn.transformInverse(new Vector3d(direction.x, direction.y, direction.z));
        return new Vec3(v.x, v.y, v.z);
    }
}
