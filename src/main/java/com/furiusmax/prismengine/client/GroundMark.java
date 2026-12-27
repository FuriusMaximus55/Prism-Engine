package com.furiusmax.prismengine.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * One decal lying on the terrain like a cloth: it goes over edges and down the sides of steps in one piece.
 * The ground is looked up and wrapped once, when the mark appears, and only clipped to its square each frame
 * <p>
 * A point shows the part of the picture found in its direction from the center, as far out as its distance
 * across the ground plus a share of the height climbed or descended to get there. That keeps lines continuous
 * on every edge, and round on the ground below
 */
final class GroundMark {
    /** Above the surface, so it does not flicker against it */
    private static final float LIFT = 0.015f;
    /** Size of the cells the ground is read in, fine enough for slabs and stairs */
    private static final double CELL = 0.5;
    /** Size of the pieces where the picture bends, small enough for its lines to stay smooth */
    private static final float BEND = 0.25f;
    /**
     * How much of the picture each block of height uses up. {@code 1} is a true cloth, which pulls the rim in
     * sharply below a step, {@code 0} drags the colors of the edge straight down
     */
    private static final double FOLD = 0.5;
    /** Furthest a side is followed downwards */
    private static final float DROP = 4;
    /** Numbers per corner of a piece: place in the picture, then place in the world */
    private static final int STRIDE = 5;

    final double x, y, z;
    /** Age of the effect when it appeared */
    final float born;
    /** Radians it starts turned */
    final float angle;
    final float strength;
    /** Nearest and farthest part burned of a fan shaped mark, as parts of its length, {@code null} for other marks */
    float[] stretch;
    /** Four cornered pieces of surface, relative to the center */
    private final List<float[]> pieces = new ArrayList<>();
    /** Blocks the mark keeps to and blocks it stays off, empty for no restriction */
    private final List<String> on = new ArrayList<>(), except = new ArrayList<>();
    /** Height of the ground under the center, relative to it */
    private float base;

    /**
     * @param level world to lie on, {@code null} for the flat floor of an editor preview
     * @param reach largest radius it will have
     * @param surfaces blocks it keeps to, those it stays off starting with {@code !}
     */
    GroundMark(Level level, double x, double y, double z, float reach, float born, float angle, float strength,
               List<String> surfaces) {
        for (String surface : surfaces) {
            if (surface.startsWith("!")) except.add(surface.substring(1));
            else on.add(surface);
        }
        this.x = x;
        this.y = y;
        this.z = z;
        this.born = born;
        this.angle = angle;
        this.strength = strength;
        // A turned square sticks out further than its half side
        float out = reach * 1.42f;
        if (level == null) {
            base = (float) -y;
            flat(-out, -out, out, out, base);
            return;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        float under = height(level, pos, x, z);
        base = Float.isNaN(under) ? 0 : under;
        // One more cell around, to know how far the sides at the rim go down
        int fromX = (int) Math.floor((x - out) / CELL) - 1, fromZ = (int) Math.floor((z - out) / CELL) - 1;
        int sizeX = (int) Math.floor((x + out) / CELL) + 2 - fromX, sizeZ = (int) Math.floor((z + out) / CELL) + 2 - fromZ;
        float[][] heights = new float[sizeX][sizeZ];
        for (int i = 0; i < sizeX; i++) {
            for (int k = 0; k < sizeZ; k++) {
                heights[i][k] = height(level, pos, (fromX + i + 0.5) * CELL, (fromZ + k + 0.5) * CELL);
            }
        }
        flats(heights, fromX, fromZ);
        sides(heights, fromX, fromZ);
    }

    /**
     * @return height of the ground at a point relative to the center, {@code NaN} if there is none within
     * reach or something too tall stands there
     */
    private float height(Level level, BlockPos.MutableBlockPos pos, double px, double pz) {
        int bx = (int) Math.floor(px), bz = (int) Math.floor(pz);
        int start = (int) Math.floor(y) + 1;
        for (int by = start; by > start - 8; by--) {
            BlockState state = level.getBlockState(pos.set(bx, by, bz));
            var shape = state.getCollisionShape(level, pos);
            // A single layer of snow has nothing to stand on, but it is what can be seen
            if (shape.isEmpty() && state.getBlock() instanceof SnowLayerBlock) shape = state.getShape(level, pos);
            // Nothing is left on a bed under water or on the water itself
            if (!level.getFluidState(pos).isEmpty()) return Float.NaN;
            if (shape.isEmpty()) continue;
            double top = -1;
            for (AABB box : shape.toAabbs()) {
                if (px - bx >= box.minX && px - bx <= box.maxX && pz - bz >= box.minZ && pz - bz <= box.maxZ) {
                    top = Math.max(top, box.maxY);
                }
            }
            // Thin shapes such as fences leave the ground around them visible
            if (top < 0) continue;
            // The picture ends where the material does
            if (!on.isEmpty() && !PrismReactions.matches(state, on)) return Float.NaN;
            if (PrismReactions.matches(state, except)) return Float.NaN;
            // Walls are not climbed
            if (by + top > y + 1.25) return Float.NaN;
            if (top >= 1 && level.getBlockState(pos.above()).isSolidRender(level, pos.above())) return Float.NaN;
            return (float) (by + top - y);
        }
        return Float.NaN;
    }

    /** The ground level with the center needs no wrapping, so its cells are joined into long pieces */
    private void flats(float[][] heights, int fromX, int fromZ) {
        for (int i = 1; i < heights.length - 1; i++) {
            for (int k = 1, end; k < heights[i].length - 1; k = end) {
                float h = heights[i][k];
                end = k + 1;
                if (Float.isNaN(h)) continue;
                float x0 = (float) ((fromX + i) * CELL - x), z0 = (float) ((fromZ + k) * CELL - z);
                if (h == base) {
                    while (end < heights[i].length - 1 && heights[i][end] == h) end++;
                    flat(x0, z0, x0 + (float) CELL, (float) ((fromZ + end) * CELL - z), h);
                    continue;
                }
                for (float a = 0; a < CELL; a += BEND) {
                    for (float b = 0; b < CELL; b += BEND) flat(x0 + a, z0 + b, x0 + a + BEND, z0 + b + BEND, h);
                }
            }
        }
    }

    private void flat(float x0, float z0, float x1, float z1, float h) {
        float[] piece = new float[4 * STRIDE];
        corner(piece, 0, x0, h, z0);
        corner(piece, 1, x1, h, z0);
        corner(piece, 2, x1, h, z1);
        corner(piece, 3, x0, h, z1);
        pieces.add(piece);
    }

    /** Stores a corner and the point of the picture that lands on it */
    private void corner(float[] piece, int index, float px, float py, float pz) {
        double across = Math.sqrt(px * px + pz * pz);
        double stretch = across < 1e-4 ? 1 : (across + FOLD * Math.abs(py - base)) / across;
        int i = index * STRIDE;
        piece[i] = (float) (px * stretch);
        piece[i + 1] = (float) (pz * stretch);
        piece[i + 2] = px;
        piece[i + 3] = py + LIFT;
        piece[i + 4] = pz;
    }

    /** Adds the vertical faces between neighbouring cells of different height */
    private void sides(float[][] heights, int fromX, int fromZ) {
        for (int i = 0; i < heights.length - 1; i++) {
            for (int k = 0; k < heights[i].length - 1; k++) {
                float here = heights[i][k];
                float x0 = (float) ((fromX + i) * CELL - x), z0 = (float) ((fromZ + k) * CELL - z);
                float x1 = x0 + (float) CELL, z1 = z0 + (float) CELL;
                side(here, heights[i + 1][k], x1, z0, x1, z1, LIFT, 0);
                side(here, heights[i][k + 1], x0, z1, x1, z1, 0, LIFT);
            }
        }
    }

    /**
     * @param here height on one side of the edge
     * @param there height on the other
     * @param liftX step out of the face when {@code here} is the higher side
     */
    private void side(float here, float there, float x0, float z0, float x1, float z1, float liftX, float liftZ) {
        float top = Math.max(here, there), bottom = Math.max(Math.min(here, there), top - DROP);
        if (Float.isNaN(top) || top - bottom < 0.01f) return;
        float facing = here > there ? 1 : -1;
        x0 += liftX * facing;
        x1 += liftX * facing;
        z0 += liftZ * facing;
        z1 += liftZ * facing;
        // Cut into short pieces, the picture bends along the sides
        int parts = Math.round((float) CELL / BEND);
        float dx = (x1 - x0) / parts, dz = (z1 - z0) / parts;
        for (float high = top; high - bottom > 0.001f; high -= BEND) {
            float low = Math.max(bottom, high - BEND);
            for (int i = 0; i < parts; i++) {
                float[] piece = new float[4 * STRIDE];
                corner(piece, 0, x0 + dx * i, high, z0 + dz * i);
                corner(piece, 1, x0 + dx * (i + 1), high, z0 + dz * (i + 1));
                corner(piece, 2, x0 + dx * (i + 1), low, z0 + dz * (i + 1));
                corner(piece, 3, x0 + dx * i, low, z0 + dz * i);
                pieces.add(piece);
            }
        }
    }

    /** Receives the clipped quads */
    interface Sink {
        void vertex(float x, float y, float z, float u, float v);
    }

    private final float[][] polygon = new float[2][12 * STRIDE];

    /** Cuts every piece to the turned square of the given radius and sends it as quads */
    void quads(float radius, float turn, float ox, float oy, float oz, Sink sink) {
        float cos = (float) Math.cos(turn), sin = (float) Math.sin(turn);
        for (float[] piece : pieces) {
            float[] p = polygon[0];
            System.arraycopy(piece, 0, p, 0, piece.length);
            for (int i = 0; i < piece.length; i += STRIDE) {
                p[i] = piece[i] * cos + piece[i + 1] * sin;
                p[i + 1] = piece[i + 1] * cos - piece[i] * sin;
            }
            int n = piece.length, from = 0;
            for (int edge = 0; edge < 4 && n > 0; edge++) {
                n = clip(polygon[from], n, polygon[1 - from], edge >> 1, (edge & 1) == 0 ? 1 : -1, radius);
                from = 1 - from;
            }
            if (n < 3 * STRIDE) continue;
            float[] out = polygon[from];
            for (int i = STRIDE; i + STRIDE < n; i += 2 * STRIDE) {
                vertex(out, 0, radius, ox, oy, oz, sink);
                vertex(out, i, radius, ox, oy, oz, sink);
                vertex(out, i + STRIDE, radius, ox, oy, oz, sink);
                vertex(out, Math.min(i + 2 * STRIDE, n - STRIDE), radius, ox, oy, oz, sink);
            }
        }
    }

    private static void vertex(float[] p, int i, float radius, float ox, float oy, float oz, Sink sink) {
        sink.vertex(ox + p[i + 2], oy + p[i + 3], oz + p[i + 4],
                0.5f + p[i] / (2 * radius), 0.5f + p[i + 1] / (2 * radius));
    }

    /** Keeps the part of a polygon where {@code sign * point[axis] <= limit} */
    private static int clip(float[] in, int n, float[] out, int axis, float sign, float limit) {
        int m = 0;
        for (int i = 0; i < n; i += STRIDE) {
            int j = (i + STRIDE) % n;
            float a = limit - sign * in[i + axis], b = limit - sign * in[j + axis];
            if (a >= 0) {
                System.arraycopy(in, i, out, m, STRIDE);
                m += STRIDE;
            }
            if (a >= 0 != b >= 0) {
                float t = a / (a - b);
                for (int k = 0; k < STRIDE; k++) out[m++] = in[i + k] + (in[j + k] - in[i + k]) * t;
            }
        }
        return m;
    }
}
