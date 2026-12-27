package com.furiusmax.prismengine.core;

/**
 * How opaque a fog volume is along a line of sight. It follows the fog shader with the noise at its average, for what
 * is drawn before the fog and has to know how buried behind it will be.
 */
public final class FogSight {
    private static final int SAMPLES = 8;

    /** What is left of the density at a point, lower than 1 where a gust opened the fog */
    @FunctionalInterface
    public interface Thinning {
        float at(double x, double y, double z);
    }

    private FogSight() {
    }

    /**
     * Coordinates are relative to the center of the volume.
     *
     * @param volume   shape of the volume
     * @param radius   radius, or half width of a box
     * @param half     half height
     * @param softness part of the volume where it thins out
     * @param noise    amount of noise of the fog
     * @param density  density per block
     * @param thinning density left at each point, or null for all of it
     * @return opacity between the eye at {@code (ex, ey, ez)} and the point {@code (px, py, pz)}, from 0 to 1
     */
    public static float opacity(PrismDefinition.Volume volume, double radius, double half, double softness, double noise,
                                double density, double ex, double ey, double ez, double px, double py, double pz,
                                Thinning thinning) {
        double dx = px - ex, dy = py - ey, dz = pz - ez;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1e-4) return 0;
        // Only the stretch of the line inside the box around the volume is sampled
        double top = volume == PrismDefinition.Volume.SPHERE ? radius : half;
        double from = 0, to = 1;
        double[] origin = {ex, ey, ez}, way = {dx, dy, dz}, size = {radius, top, radius};
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(way[axis]) < 1e-9) {
                if (Math.abs(origin[axis]) > size[axis]) return 0;
                continue;
            }
            double a = (-size[axis] - origin[axis]) / way[axis], b = (size[axis] - origin[axis]) / way[axis];
            from = Math.max(from, Math.min(a, b));
            to = Math.min(to, Math.max(a, b));
        }
        if (to <= from) return 0;
        double step = (to - from) / SAMPLES, soft = Math.max(0.02, softness), sum = 0;
        for (int i = 0; i < SAMPLES; i++) {
            double t = from + step * (i + 0.5);
            double x = ex + dx * t, y = ey + dy * t, z = ez + dz * t;
            double n = switch (volume) {
                case SPHERE -> Math.sqrt(x * x + y * y + z * z) / radius;
                case BOX -> Math.max(Math.max(Math.abs(x), Math.abs(z)) / radius, Math.max(y, 0) / half);
                default -> Math.max(Math.sqrt(x * x + z * z) / radius, Math.max(y, 0) / half);
            };
            double e = Math.max(0, Math.min(1, (n - (1 - soft)) / soft));
            double edge = 1 - e * e * (3 - 2 * e);
            if (edge <= 0) continue;
            double body = Math.max(0, Math.min(1, edge * (1 + noise) - noise * 0.625));
            sum += body * (thinning == null ? 1 : thinning.at(x, y, z));
        }
        return (float) (1 - Math.exp(-sum * density * step * length * 1.4));
    }
}
