package com.furiusmax.prismengine.core;

import java.util.Arrays;

/**
 * Spreads points evenly over the faces of a model. A point keeps its face and its place on it, so it follows the model
 * when it moves.
 */
public final class SurfacePoints {
    private SurfacePoints() {
    }

    /** Position and texture coordinates of the corners */
    public interface Surface {
        int faces();

        /** @return corners of every face, 3 or 4 */
        int corners();

        /** @param out receives x, y, z, u and v */
        void corner(int face, int corner, float[] out);
    }

    /** Receives each point */
    public interface Sink {
        void point(int i, int face, float x, float y, float z, float u, float v);
    }

    /**
     * @param surface model to cover
     * @param count points wanted
     * @param sink receives them
     */
    public static void spread(Surface surface, int count, Sink sink) {
        int faces = surface.faces(), corners = surface.corners();
        if (faces == 0) return;
        float[][] quad = new float[4][5];
        float[] upTo = new float[faces];
        float total = 0;
        for (int f = 0; f < faces; f++) {
            for (int c = 0; c < corners; c++) surface.corner(f, c, quad[c]);
            float area = area(quad[0], quad[1], quad[2]) + (corners == 4 ? area(quad[0], quad[2], quad[3]) : 0);
            total += area;
            upTo[f] = total;
        }
        if (total <= 0) return;
        for (int i = 0; i < count; i++) {
            // Low discrepancy numbers, so the points cover the model without clumps
            float along = fraction(i * 0.6180339887f + 0.1f) * total;
            float u = fraction(i * 0.7548776662f + 0.3f), v = fraction(i * 0.5698402909f + 0.7f);
            int face = Arrays.binarySearch(upTo, along);
            if (face < 0) face = -face - 1;
            face = Math.min(faces - 1, face);
            for (int c = 0; c < corners; c++) surface.corner(face, c, quad[c]);
            float[] a = quad[0], b = quad[1], d = quad[corners == 4 ? 3 : 2];
            if (corners == 3 && u + v > 1) {
                u = 1 - u;
                v = 1 - v;
            }
            float[] out = new float[5];
            for (int k = 0; k < 5; k++) {
                out[k] = corners == 3 ? a[k] + (b[k] - a[k]) * u + (d[k] - a[k]) * v
                        : (a[k] + (b[k] - a[k]) * u) * (1 - v) + (d[k] + (quad[2][k] - d[k]) * u) * v;
            }
            sink.point(i, face, out[0], out[1], out[2], out[3], out[4]);
        }
    }

    private static float fraction(float v) {
        return v - (float) Math.floor(v);
    }

    private static float area(float[] a, float[] b, float[] c) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        float vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        float x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
        return (float) Math.sqrt(x * x + y * y + z * z) / 2;
    }
}
