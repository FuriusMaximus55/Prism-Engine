package com.furiusmax.prismengine.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A sphere cut into irregular pieces of glass: cracks spread over it from a few points of impact and then the pieces
 * come loose, tumbling. Worked out from the time alone.
 */
public final class GlassDome {
    /** Values of {@code u} telling the material that a vertex is a loose shard or a crack */
    public static final float SHARD = 10, CRACK = 12;
    private static final int PIECES = 120;

    private static final List<float[]> VERTICES = new ArrayList<>();
    /** Three vertex indices per triangle, the piece it belongs to */
    private static final List<int[]> TRIANGLES = new ArrayList<>();
    /** Ends of a border between two pieces and the piece on one side */
    private static final List<int[]> BORDERS = new ArrayList<>();
    /** Per piece: center, turning axis and two random numbers */
    private static final float[][] CENTER = new float[PIECES][3], AXIS = new float[PIECES][3];
    private static final float[] CHANCE = new float[PIECES], OTHER = new float[PIECES], ORDER = new float[PIECES];
    private static final float[][] IMPACTS = {{0.5f, 0.65f, 0.57f}, {-0.85f, 0.3f, -0.2f}, {0.1f, 0.45f, -0.9f}};

    static {
        build();
    }

    private GlassDome() {
    }

    /** Receives the corners of four cornered faces */
    public interface Sink {
        void put(float x, float y, float z, float u, float alpha);
    }

    /**
     * Draws the cracks spreading over the intact dome
     *
     * @param progress from 0, no cracks, to 1, broken all over
     * @param radius radius of the dome
     * @param inside whether they are seen from within
     * @param out receives vertices relative to the center of the dome
     */
    public static void cracks(float progress, float radius, boolean inside, Sink out) {
        float lift = radius * (inside ? 0.993f : 1.007f);
        for (int[] border : BORDERS) {
            float[] a = VERTICES.get(border[0]), b = VERTICES.get(border[1]);
            float when = distance(a);
            if (when > progress) continue;
            // Freshly opened cracks are wider
            float width = 0.004f * (1 + 2 * Math.max(0, 1 - (progress - when) * 5)) * radius;
            line(a[0] * lift, a[1] * lift, a[2] * lift, b[0] * lift, b[1] * lift, b[2] * lift, width, 1, out);
        }
    }

    /**
     * Draws the loose pieces
     *
     * @param broken from 0, still in place, to 1, gone
     * @param radius radius of the dome
     * @param out receives vertices relative to the center of the dome
     */
    public static void shards(float broken, float radius, Sink out) {
        float[][] moved = new float[3][3];
        for (int[] triangle : TRIANGLES) {
            int piece = triangle[3];
            float s = since(piece, broken);
            for (int k = 0; k < 3; k++) move(VERTICES.get(triangle[k]), piece, s, radius, moved[k]);
            float alpha = 1 - s * s;
            for (int k = 0; k < 4; k++) {
                float[] p = moved[Math.min(k, 2)];
                out.put(p[0], p[1], p[2], SHARD, alpha);
            }
        }
        // Bright edges, what makes it read as glass
        float[] from = new float[3], to = new float[3];
        for (int[] border : BORDERS) {
            float s = since(border[2], broken);
            move(VERTICES.get(border[0]), border[2], s, radius, from);
            move(VERTICES.get(border[1]), border[2], s, radius, to);
            line(from[0], from[1], from[2], to[0], to[1], to[2], 0.004f * radius * (1 - s * 0.5f), 1 - s * s, out);
        }
    }

    private static float since(int piece, float broken) {
        // Pieces near the impacts leave first
        float wait = ORDER[piece] * 0.35f;
        return Math.max(0, Math.min(1, (broken - wait) / (1 - wait)));
    }

    private static void move(float[] vertex, int piece, float s, float radius, float[] out) {
        float[] c = CENTER[piece], axis = AXIS[piece];
        float angle = s * (2 + CHANCE[piece] * 5);
        float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
        float x = vertex[0] - c[0], y = vertex[1] - c[1], z = vertex[2] - c[2];
        float along = (axis[0] * x + axis[1] * y + axis[2] * z) * (1 - cos);
        float rx = x * cos + (axis[1] * z - axis[2] * y) * sin + axis[0] * along;
        float ry = y * cos + (axis[2] * x - axis[0] * z) * sin + axis[1] * along;
        float rz = z * cos + (axis[0] * y - axis[1] * x) * sin + axis[2] * along;
        float push = 1 + s * (0.15f + 0.4f * OTHER[piece]);
        float fall = s * s * (0.35f + 0.65f * CHANCE[piece]);
        out[0] = (c[0] * push + rx) * radius;
        out[1] = (c[1] * push + ry - fall) * radius;
        out[2] = (c[2] * push + rz) * radius;
    }

    /** A thin quad from one point to another, lying on the sphere */
    private static void line(float ax, float ay, float az, float bx, float by, float bz, float width, float alpha,
                             Sink out) {
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float x = dy * az - dz * ay, y = dz * ax - dx * az, z = dx * ay - dy * ax;
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        if (length < 1e-6f) return;
        x *= width / length;
        y *= width / length;
        z *= width / length;
        out.put(ax - x, ay - y, az - z, CRACK, alpha);
        out.put(bx - x, by - y, bz - z, CRACK, alpha);
        out.put(bx + x, by + y, bz + z, CRACK, alpha);
        out.put(ax + x, ay + y, az + z, CRACK, alpha);
    }

    /** How far a point is from the nearest impact, from 0 to 1 */
    private static float distance(float[] p) {
        double nearest = Math.PI;
        for (float[] impact : IMPACTS) {
            double dot = (p[0] * impact[0] + p[1] * impact[1] + p[2] * impact[2])
                    / Math.sqrt(impact[0] * impact[0] + impact[1] * impact[1] + impact[2] * impact[2]);
            nearest = Math.min(nearest, Math.acos(Math.max(-1, Math.min(1, dot))));
        }
        return (float) Math.min(1, nearest / 2);
    }

    /** An icosphere with its corners shaken, its triangles shared out between random seeds */
    private static void build() {
        Random random = new Random(11);
        float t = (1 + (float) Math.sqrt(5)) / 2;
        for (float[] v : new float[][] {{-1, t, 0}, {1, t, 0}, {-1, -t, 0}, {1, -t, 0}, {0, -1, t}, {0, 1, t},
                {0, -1, -t}, {0, 1, -t}, {t, 0, -1}, {t, 0, 1}, {-t, 0, -1}, {-t, 0, 1}}) {
            VERTICES.add(unit(v));
        }
        int[] faces = {0, 11, 5, 0, 5, 1, 0, 1, 7, 0, 7, 10, 0, 10, 11, 1, 5, 9, 5, 11, 4, 11, 10, 2, 10, 7, 6,
                7, 1, 8, 3, 9, 4, 3, 4, 2, 3, 2, 6, 3, 6, 8, 3, 8, 9, 4, 9, 5, 2, 4, 11, 6, 2, 10, 8, 6, 7, 9, 8, 1};
        List<int[]> current = new ArrayList<>();
        for (int i = 0; i < faces.length; i += 3) current.add(new int[] {faces[i], faces[i + 1], faces[i + 2]});
        for (int level = 0; level < 3; level++) {
            Map<Long, Integer> middles = new HashMap<>();
            List<int[]> next = new ArrayList<>();
            for (int[] f : current) {
                int a = middle(f[0], f[1], middles), b = middle(f[1], f[2], middles), c = middle(f[2], f[0], middles);
                next.add(new int[] {f[0], a, c});
                next.add(new int[] {f[1], b, a});
                next.add(new int[] {f[2], c, b});
                next.add(new int[] {a, b, c});
            }
            current = next;
        }
        for (float[] v : VERTICES) {
            for (int k = 0; k < 3; k++) v[k] += (random.nextFloat() - 0.5f) * 0.085f;
            System.arraycopy(unit(v), 0, v, 0, 3);
        }
        float[][] seeds = new float[PIECES][];
        float[] pull = new float[PIECES];
        for (int i = 0; i < PIECES; i++) {
            seeds[i] = unit(new float[] {random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, random.nextFloat() - 0.5f});
            pull[i] = random.nextFloat() * 0.035f;
            AXIS[i] = unit(new float[] {random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, random.nextFloat() - 0.5f});
            CHANCE[i] = random.nextFloat();
            OTHER[i] = random.nextFloat();
        }
        int[] size = new int[PIECES];
        Map<Long, Integer> edges = new HashMap<>();
        for (int[] f : current) {
            float[] a = VERTICES.get(f[0]), b = VERTICES.get(f[1]), c = VERTICES.get(f[2]);
            float[] middle = unit(new float[] {a[0] + b[0] + c[0], a[1] + b[1] + c[1], a[2] + b[2] + c[2]});
            int piece = 0;
            float best = Float.MAX_VALUE;
            for (int i = 0; i < PIECES; i++) {
                float away = 1 - (middle[0] * seeds[i][0] + middle[1] * seeds[i][1] + middle[2] * seeds[i][2]) - pull[i];
                if (away < best) {
                    best = away;
                    piece = i;
                }
            }
            TRIANGLES.add(new int[] {f[0], f[1], f[2], piece});
            size[piece]++;
            for (int k = 0; k < 3; k++) CENTER[piece][k] += middle[k];
            for (int k = 0; k < 3; k++) {
                int from = f[k], to = f[(k + 1) % 3];
                Integer other = edges.putIfAbsent((long) Math.min(from, to) << 32 | Math.max(from, to), piece);
                if (other != null && other != piece) BORDERS.add(new int[] {from, to, piece});
            }
        }
        for (int i = 0; i < PIECES; i++) {
            for (int k = 0; k < 3; k++) CENTER[i][k] /= Math.max(1, size[i]);
            ORDER[i] = distance(unit(CENTER[i].clone()));
        }
    }

    private static int middle(int a, int b, Map<Long, Integer> known) {
        return known.computeIfAbsent((long) Math.min(a, b) << 32 | Math.max(a, b), key -> {
            float[] p = VERTICES.get(a), q = VERTICES.get(b);
            VERTICES.add(unit(new float[] {p[0] + q[0], p[1] + q[1], p[2] + q[2]}));
            return VERTICES.size() - 1;
        });
    }

    private static float[] unit(float[] v) {
        float length = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        return new float[] {v[0] / length, v[1] / length, v[2] / length};
    }
}
