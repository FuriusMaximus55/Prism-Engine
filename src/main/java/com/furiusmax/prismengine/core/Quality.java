package com.furiusmax.prismengine.core;

/**
 * How much of each effect is drawn, a setting of every player
 */
public enum Quality {
    LOW(0.4f, 5_000, false, false, 2, 4, 14, 6),
    MEDIUM(0.7f, 10_000, true, true, 4, 2, 24, 16),
    HIGH(1, 20_000, true, true, 8, 2, 36, 40);

    private static final double NEAR = 24, FAR = 72;
    private static final float FAR_DENSITY = 0.35f;
    /** Bursts this small shape an effect, such as a ring of swords, and are never thinned out */
    private static final int KEPT_BURST = 8;

    /** Fraction of the particles emitted */
    public final float density;
    public final int maxSprites;
    public final boolean bloom, distortion;
    public final int lights;
    /** Fog is computed with one pixel for this many of the screen, on each axis */
    public final int fogDivisor;
    /** Samples along each ray through a fog volume, and volumes drawn at once */
    public final int fogSteps, fogVolumes;

    Quality(float density, int maxSprites, boolean bloom, boolean distortion, int lights,
            int fogDivisor, int fogSteps, int fogVolumes) {
        this.density = density;
        this.maxSprites = maxSprites;
        this.bloom = bloom;
        this.distortion = distortion;
        this.lights = lights;
        this.fogDivisor = fogDivisor;
        this.fogSteps = fogSteps;
        this.fogVolumes = fogVolumes;
    }

    /**
     * @param distance blocks between the camera and the effect
     * @return fraction of particles worth emitting that far away
     */
    public static float falloff(double distance) {
        if (distance <= NEAR) return 1;
        if (distance >= FAR) return FAR_DENSITY;
        return (float) (1 - (1 - FAR_DENSITY) * (distance - NEAR) / (FAR - NEAR));
    }

    /** @return samples for each fog volume, fewer when many are on screen so the total stays bounded */
    public int fogSamples(int volumes) {
        return volumes <= 6 ? fogSteps : Math.max(8, fogSteps * 6 / volumes);
    }

    /** @return particles of a burst at a given density */
    public static int thin(int burst, float density) {
        return burst <= KEPT_BURST ? burst : Math.max(KEPT_BURST, Math.round(burst * density));
    }
}
