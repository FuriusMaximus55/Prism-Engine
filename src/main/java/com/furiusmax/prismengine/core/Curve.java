package com.furiusmax.prismengine.core;

/**
 * Keyframed value over the cycle of an effect
 *
 * @param times ascending key times, in seconds
 * @param values value of each key
 * @param eases how each key blends into the next one
 */
public record Curve(float[] times, float[] values, Ease[] eases) {

    public enum Ease { LINEAR, SMOOTH, STEP }

    /**
     * @param time seconds within the cycle
     * @return the interpolated value, held constant before the first key and after the last one
     */
    public float sample(float time) {
        int last = times.length - 1;
        if (time <= times[0]) return values[0];
        if (time >= times[last]) return values[last];
        int i = 0;
        while (time >= times[i + 1]) i++;
        float f = (time - times[i]) / (times[i + 1] - times[i]);
        if (eases[i] == Ease.STEP) f = 0;
        else if (eases[i] == Ease.SMOOTH) f = f * f * (3 - 2 * f);
        return values[i] + (values[i + 1] - values[i]) * f;
    }

    /**
     * @return the highest value of any key
     */
    public float max() {
        float max = values[0];
        for (float v : values) max = Math.max(max, v);
        return max;
    }
}
