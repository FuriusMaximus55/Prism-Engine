package com.furiusmax.prismengine.core;

import java.util.function.DoubleUnaryOperator;

/**
 * Where a cone of fire thrown from a hand actually reaches the ground
 */
public final class ConeBurn {
    /** Degrees the flames reach above and below the aim */
    private static final double THICKNESS = 25;
    private static final double STEP = 0.25;

    private ConeBurn() {}

    /**
     * Walks away from the caster along the aim and keeps the stretch where the cone meets the ground
     *
     * @param height height of the hand over the feet
     * @param pitch radians the caster aims, positive upwards
     * @param range length of the cone
     * @param ground height of the ground over the feet at a horizontal distance, {@code NaN} where there is none
     * @return nearest and farthest horizontal distance burned, {@code null} if the fire never touches the ground
     */
    public static float[] stretch(double height, double pitch, double range, DoubleUnaryOperator ground) {
        double spread = Math.toRadians(THICKNESS), limit = Math.toRadians(89);
        double low = Math.tan(Math.max(-limit, pitch - spread)), high = Math.tan(Math.min(limit, pitch + spread));
        // The cone is as long as its range along the aim, so it covers less floor when aiming steeply
        double far = range * Math.max(0.25, Math.cos(pitch));
        double first = -1, last = -1;
        for (double x = STEP; x <= far + 1.0e-6; x += STEP) {
            double floor = ground.applyAsDouble(x);
            if (Double.isNaN(floor)) continue;
            if (height + x * low > floor + 0.2 || height + x * high < floor - 0.5) continue;
            if (first < 0) first = x;
            last = x;
        }
        if (first < 0) return null;
        return new float[] {(float) Math.max(0, first - STEP), (float) last};
    }
}
