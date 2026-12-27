package com.furiusmax.prismengine.client;

/**
 * Ring buffer of timestamped points, allocation free
 */
final class Trail {
    static final int MAX = 256;
    private final double[] pos = new double[MAX * 3];
    private final float[] born = new float[MAX];
    private int first, count;

    void add(double x, double y, double z, float now) {
        if (count > 0) {
            int last = index(count - 1) * 3;
            double dx = x - pos[last], dy = y - pos[last + 1], dz = z - pos[last + 2];
            if (dx * dx + dy * dy + dz * dz < 1e-5) return;
        }
        if (count == MAX) {
            first = (first + 1) % MAX;
            count--;
        }
        int i = index(count++);
        pos[i * 3] = x;
        pos[i * 3 + 1] = y;
        pos[i * 3 + 2] = z;
        born[i] = now;
    }

    void expire(float oldest) {
        while (count > 0 && born[first] < oldest) {
            first = (first + 1) % MAX;
            count--;
        }
    }

    void clear() {
        count = 0;
    }

    int size() {
        return count;
    }

    double coordinate(int n, int axis) {
        return pos[index(n) * 3 + axis];
    }

    float born(int n) {
        return born[index(n)];
    }

    private int index(int n) {
        return (first + n) % MAX;
    }
}
