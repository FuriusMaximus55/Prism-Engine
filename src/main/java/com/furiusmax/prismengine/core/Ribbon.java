package com.furiusmax.prismengine.core;

/**
 * Camera facing strip shared by trails and beams
 * <p>
 * Points must be relative to the camera. Neighbouring quads reuse the same edge vertices,
 * so the strip stays closed on curves instead of splitting into separate planes
 */
public final class Ribbon {
    public static final int CAPACITY = 2048;

    /**
     * Receives the vertices of the generated quads
     */
    public interface Sink {
        void vertex(float x, float y, float z, float u, float v, int color);
    }

    private final float[] points = new float[CAPACITY * 3], widths = new float[CAPACITY];
    private final float[] edges = new float[CAPACITY * 3];
    private final int[] colors = new int[CAPACITY];
    private int count;

    public void clear() {
        count = 0;
    }

    public void add(float x, float y, float z, float width, int color) {
        if (count == CAPACITY) return;
        points[count * 3] = x;
        points[count * 3 + 1] = y;
        points[count * 3 + 2] = z;
        widths[count] = width;
        colors[count++] = color;
    }

    /**
     * Catmull-Rom interpolation of one axis between {@code b} and {@code c}
     */
    public static float spline(float a, float b, float c, float d, float t) {
        float t2 = t * t, t3 = t2 * t;
        return 0.5f * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t2 + (3 * b - a - 3 * c + d) * t3);
    }

    public void emit(Sink sink) {
        if (count < 2) return;
        float sx = 0, sy = 0, sz = 0;
        for (int i = 0; i < count; i++) {
            int p = i * 3, previous = Math.max(0, i - 1) * 3, next = Math.min(count - 1, i + 1) * 3;
            // The tangent spans both neighbours, which mitres the joint
            float tx = points[next] - points[previous];
            float ty = points[next + 1] - points[previous + 1];
            float tz = points[next + 2] - points[previous + 2];
            float x = ty * points[p + 2] - tz * points[p + 1];
            float y = tz * points[p] - tx * points[p + 2];
            float z = tx * points[p + 1] - ty * points[p];
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            if (length > 1e-7f) {
                // Keep the side consistent so the strip never twists over itself
                float sign = x * sx + y * sy + z * sz < 0 ? -1 : 1;
                sx = x / length * sign;
                sy = y / length * sign;
                sz = z / length * sign;
            }
            edges[p] = sx * widths[i] * 0.5f;
            edges[p + 1] = sy * widths[i] * 0.5f;
            edges[p + 2] = sz * widths[i] * 0.5f;
        }
        for (int i = 1; i < count; i++) {
            float u0 = (i - 1) / (float) (count - 1), u1 = i / (float) (count - 1);
            corner(sink, i - 1, -1, u0, 0);
            corner(sink, i - 1, 1, u0, 1);
            corner(sink, i, 1, u1, 1);
            corner(sink, i, -1, u1, 0);
        }
    }

    private void corner(Sink sink, int i, int side, float u, float v) {
        int p = i * 3;
        sink.vertex(points[p] + edges[p] * side, points[p + 1] + edges[p + 1] * side,
                points[p + 2] + edges[p + 2] * side, u, v, colors[i]);
    }
}
