package com.furiusmax.prismengine.physics;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Collision with a rotated structure. The work is done in the space of its cells, where the blocks are upright
 * boxes, with the box of the entity kept aligned to the cell axis closest to the sky
 */
public final class StructureCollider {
    private StructureCollider() {}

    /** A surface with a normal this upright can be stood on */
    private static final double WALKABLE = 0.7;
    private static final double SKIN = 1.0E-5;

    /** Block boxes grown by the size of the entity, so the entity can be treated as a point */
    private record Body(Vec3 start, List<AABB> boxes, Vec3 up) {}

    private record Hit(double time, Vec3 normal) {}

    private static Body body(PrismStructure structure, StructureFrame frame, Vec3 feet, double halfWidth,
                             double halfHeight, double travel) {
        Vec3 sky = frame.unturn(new Vec3(0, 1, 0));
        double ax = Math.abs(sky.x), ay = Math.abs(sky.y), az = Math.abs(sky.z);
        Vec3 up = ay >= ax && ay >= az ? new Vec3(0, Math.signum(sky.y), 0)
                : ax >= az ? new Vec3(Math.signum(sky.x), 0, 0) : new Vec3(0, 0, Math.signum(sky.z));
        double hx = up.x != 0 ? halfHeight : halfWidth;
        double hy = up.y != 0 ? halfHeight : halfWidth;
        double hz = up.z != 0 ? halfHeight : halfWidth;
        Vec3 start = frame.toCells(feet).add(up.scale(halfHeight));
        List<AABB> boxes = new ArrayList<>();
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        // One cell further down, fences reach above their block
        for (int x = Mth.floor(start.x - hx - travel); x <= Mth.floor(start.x + hx + travel); x++) {
            for (int y = Mth.floor(start.y - hy - travel) - 1; y <= Mth.floor(start.y + hy + travel); y++) {
                for (int z = Mth.floor(start.z - hz - travel); z <= Mth.floor(start.z + hz + travel); z++) {
                    BlockState state = structure.cells().get(cell.set(x, y, z));
                    if (state == null) continue;
                    for (AABB box : state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs()) {
                        boxes.add(new AABB(box.minX + x - hx, box.minY + y - hy, box.minZ + z - hz,
                                box.maxX + x + hx, box.maxY + y + hy, box.maxZ + z + hz));
                    }
                }
            }
        }
        return new Body(start, boxes, up);
    }

    private static boolean inside(AABB box, Vec3 p) {
        return p.x > box.minX + SKIN / 2 && p.x < box.maxX - SKIN / 2 && p.y > box.minY + SKIN / 2
                && p.y < box.maxY - SKIN / 2 && p.z > box.minZ + SKIN / 2 && p.z < box.maxZ - SKIN / 2;
    }

    /**
     * @param box region of the world, taken as standing on its bottom face
     * @return whether a block of the structure is inside it
     */
    public static boolean overlaps(PrismStructure structure, StructureFrame frame, AABB box) {
        Vec3 feet = new Vec3((box.minX + box.maxX) / 2, box.minY, (box.minZ + box.maxZ) / 2);
        Body body = body(structure, frame, feet, box.getXsize() / 2, box.getYsize() / 2, 0);
        return body.boxes().stream().anyMatch(b -> inside(b, body.start()));
    }

    /**
     * @param box region of the world under somebody's feet, measured from its top, where they are
     * @return whether a block of the structure is inside it
     */
    public static boolean overlapsUnder(PrismStructure structure, StructureFrame frame, AABB box) {
        Vec3 feet = new Vec3((box.minX + box.maxX) / 2, box.maxY, (box.minZ + box.maxZ) / 2);
        double half = box.getYsize() / 2;
        Body body = body(structure, frame, feet, box.getXsize() / 2, half, 2 * half);
        Vec3 middle = body.start().subtract(body.up().scale(2 * half));
        return body.boxes().stream().anyMatch(b -> inside(b, middle));
    }

    /** Takes a point out of the boxes a turning structure has moved onto it, preferably upwards */
    private static Vec3 pushedOut(Vec3 p, Body body) {
        for (int i = 0; i < 4; i++) {
            AABB in = null;
            for (AABB box : body.boxes()) {
                if (inside(box, p)) {
                    in = box;
                    break;
                }
            }
            if (in == null) break;
            Vec3[] ways = {new Vec3(in.maxX - p.x, 0, 0), new Vec3(in.minX - p.x, 0, 0),
                    new Vec3(0, in.maxY - p.y, 0), new Vec3(0, in.minY - p.y, 0),
                    new Vec3(0, 0, in.maxZ - p.z), new Vec3(0, 0, in.minZ - p.z)};
            Vec3 best = null;
            double cost = Double.MAX_VALUE;
            for (Vec3 way : ways) {
                double length = way.length();
                if (way.dot(body.up()) > 0 && length < 0.75) length *= 0.2;
                if (length < cost) {
                    cost = length;
                    best = way;
                }
            }
            p = p.add(best).add(best.normalize().scale(SKIN));
        }
        return p;
    }

    /** First box met going from a point along a path */
    private static Hit sweep(Vec3 from, Vec3 path, List<AABB> boxes) {
        double length = path.length(), first = 1;
        Vec3 normal = null;
        double[] p = {from.x, from.y, from.z}, d = {path.x, path.y, path.z};
        for (AABB box : boxes) {
            double[] min = {box.minX, box.minY, box.minZ}, max = {box.maxX, box.maxY, box.maxZ};
            double enter = -Double.MAX_VALUE, exit = Double.MAX_VALUE;
            int axis = -1;
            for (int i = 0; i < 3; i++) {
                if (Math.abs(d[i]) < 1.0E-12) {
                    if (p[i] <= min[i] + 1.0E-7 || p[i] >= max[i] - 1.0E-7) {
                        axis = -1;
                        enter = Double.MAX_VALUE;
                        break;
                    }
                    continue;
                }
                double a = (min[i] - p[i]) / d[i], b = (max[i] - p[i]) / d[i];
                double near = Math.min(a, b);
                if (near > enter) {
                    enter = near;
                    axis = i;
                }
                exit = Math.min(exit, Math.max(a, b));
            }
            // Behind, missed, or already deep inside, which pushing out deals with
            if (axis < 0 || enter >= exit || exit <= 0 || enter * length < -1.0E-3 || enter >= first) continue;
            first = Math.max(0, enter);
            double side = -Math.signum(d[axis]);
            normal = new Vec3(axis == 0 ? side : 0, axis == 1 ? side : 0, axis == 2 ? side : 0);
        }
        return new Hit(first, normal);
    }

    private static final class Walk {
        private final Body body;
        private final StructureFrame frame;
        private Vec3 at;
        private boolean blocked;
        /** Whether a floor or a ceiling was met, the only things that may change how far it goes up or down */
        private boolean stopped;

        private Walk(Body body, StructureFrame frame) {
            this.body = body;
            this.frame = frame;
            at = pushedOut(body.start(), body);
            stopped = frame.turn(at.subtract(body.start())).y > 1.0E-3;
        }

        /** Moves along a path of the world, sliding on what it meets */
        private void go(Vec3 path, boolean sideways) {
            for (int i = 0; i < 3 && path.lengthSqr() > 1.0E-12; i++) {
                Vec3 local = frame.unturn(path);
                Hit hit = sweep(at, local, body.boxes());
                at = at.add(local.scale(hit.time()));
                if (hit.normal() == null) return;
                at = at.add(hit.normal().scale(SKIN));
                Vec3 rest = path.scale(1 - hit.time());
                Vec3 normal = frame.turn(hit.normal());
                if (Math.abs(normal.y) > WALKABLE) stopped = true;
                if (normal.y > WALKABLE) {
                    // Falling stops on a floor, walking follows its slope
                    if (!sideways) return;
                    rest = new Vec3(rest.x, -(normal.x * rest.x + normal.z * rest.z) / normal.y, rest.z);
                } else {
                    rest = rest.subtract(normal.scale(rest.dot(normal)));
                    if (sideways) {
                        blocked = true;
                        if (rest.y > 0) rest = new Vec3(rest.x, 0, rest.z);
                    }
                }
                path = rest;
            }
        }

        private Vec3 moved() {
            return frame.turn(at.subtract(body.start()));
        }
    }

    /**
     * @param entity who moves
     * @param movement movement already limited by the world
     * @return movement limited by the structure too
     */
    public static Vec3 collide(Entity entity, Vec3 movement, PrismStructure structure) {
        if (!structure.getBoundingBox().inflate(1).intersects(entity.getBoundingBox().expandTowards(movement))) {
            return movement;
        }
        StructureFrame frame = structure.frame();
        double step = entity.maxUpStep();
        Body body = body(structure, frame, entity.position(), entity.getBbWidth() / 2,
                entity.getBbHeight() / 2, movement.length() + step);
        if (body.boxes().isEmpty()) return movement;
        Walk walk = new Walk(body, frame);
        Vec3 sideways = new Vec3(movement.x, 0, movement.z), vertical = new Vec3(0, movement.y, 0);
        // A jump leaves the floor before moving sideways, or climbing a slope would count as hitting something
        boolean rising = movement.y > 0;
        if (rising) walk.go(vertical, false);
        walk.go(sideways, true);
        boolean blocked = walk.blocked;
        if (!rising) walk.go(vertical, false);
        Vec3 result = walk.moved();
        // A wall of a leaning ship nudges a fall up or down by a hair, which the game would take as landing
        if (!walk.stopped) result = new Vec3(result.x, movement.y, result.z);
        if (blocked && entity.onGround() && step > 0) {
            Walk higher = new Walk(body, frame);
            higher.go(new Vec3(0, step, 0), false);
            higher.go(new Vec3(movement.x, 0, movement.z), true);
            higher.go(new Vec3(0, movement.y - step, 0), false);
            if (higher.moved().horizontalDistanceSqr() > result.horizontalDistanceSqr() + 1.0E-6) {
                result = higher.moved();
            }
        }
        return new Vec3(same(result.x, movement.x), same(result.y, movement.y), same(result.z, movement.z));
    }

    /**
     * The game takes any difference, however small, as having hit something and stops the entity, so what rounding
     * left behind after turning back and forth is removed
     */
    private static double same(double result, double wanted) {
        return Math.abs(result - wanted) < 1.0E-7 ? wanted : result;
    }
}
