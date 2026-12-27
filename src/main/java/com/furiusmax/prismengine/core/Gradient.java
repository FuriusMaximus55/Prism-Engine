package com.furiusmax.prismengine.core;

/**
 * Color gradients with stops at any position. Effects store evenly spaced colors, so gradients with their
 * own positions are resampled once when the file is read and cost nothing while drawing
 */
public final class Gradient {
    /** Colors of a resampled gradient, one per hundredth so positions written with two decimals are exact */
    public static final int SAMPLES = 101;

    private Gradient() {}

    /** @return positions spreading that many colors evenly from 0 to 1 */
    public static float[] even(int count) {
        float[] out = new float[count];
        for (int i = 1; i < count; i++) out[i] = i / (float) (count - 1);
        return out;
    }

    /** @return whether the positions are the ones {@link #even} would give */
    public static boolean isEven(float[] stops) {
        float[] even = even(stops.length);
        for (int i = 0; i < stops.length; i++) if (Math.abs(stops[i] - even[i]) > 0.002f) return false;
        return true;
    }

    /**
     * @param colors ARGB colors
     * @param stops ascending position of each, from 0 to 1
     * @return the color at {@code t}, the end colors reaching out to the ends
     */
    public static int sample(int[] colors, float[] stops, float t) {
        int last = colors.length - 1;
        if (t <= stops[0]) return colors[0];
        if (t >= stops[last]) return colors[last];
        int i = 0;
        while (t >= stops[i + 1]) i++;
        return SpritePool.colorAt(new int[] {colors[i], colors[i + 1]}, (t - stops[i]) / (stops[i + 1] - stops[i]));
    }

    /** @return the same gradient as evenly spaced colors */
    public static int[] resample(int[] colors, float[] stops) {
        if (isEven(stops)) return colors;
        int[] out = new int[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) out[i] = sample(colors, stops, i / (float) (SAMPLES - 1));
        return out;
    }
}
