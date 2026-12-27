package com.furiusmax.prismengine.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Points spread evenly over a cone seen from above, to look for what lies under it
 */
public final class ConeSamples {
    private static final double SPACING = 0.75;

    private ConeSamples() {
    }

    /**
     * @param range reach in blocks
     * @param angle half angle in degrees
     * @return distance from the apex and heading off the aim in radians of each point, nearest first
     */
    public static List<double[]> of(double range, double angle) {
        List<double[]> points = new ArrayList<>();
        double half = Math.toRadians(angle);
        for (double distance = 0.75; distance <= range + 1e-6; distance += SPACING) {
            int across = Math.max(1, (int) Math.ceil(2 * half * distance / SPACING) + 1);
            for (int i = 0; i < across; i++) {
                double side = across == 1 ? 0 : -half + 2 * half * i / (across - 1);
                points.add(new double[] {distance, side});
            }
        }
        return points;
    }
}
