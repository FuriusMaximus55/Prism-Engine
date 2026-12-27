package com.furiusmax.prismengine.client;

import net.minecraft.world.phys.Vec3;

/**
 * Ring buffer of the two ends of a blade over time, allocation free
 */
final class Blade {
    private static final int MAX = 64;
    /** Seconds without samples after which the next one starts a new slash */
    private static final float BREAK = 0.12f;
    private final double[] points = new double[MAX * 6];
    private final float[] born = new float[MAX];
    private int first, count;

    void add(Vec3 base, Vec3 tip, float now) {
        if (count > 0 && now - born(count - 1) > BREAK) count = 0;
        if (count == MAX) {
            first = (first + 1) % MAX;
            count--;
        }
        int i = index(count++);
        points[i * 6] = base.x;
        points[i * 6 + 1] = base.y;
        points[i * 6 + 2] = base.z;
        points[i * 6 + 3] = tip.x;
        points[i * 6 + 4] = tip.y;
        points[i * 6 + 5] = tip.z;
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

    /** @param axis 0 to 2 for the base, 3 to 5 for the tip */
    double coordinate(int n, int axis) {
        return points[index(n) * 6 + axis];
    }

    float born(int n) {
        return born[index(n)];
    }

    private int index(int n) {
        return (first + n) % MAX;
    }
}
