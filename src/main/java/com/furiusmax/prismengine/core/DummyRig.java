package com.furiusmax.prismengine.core;

/**
 * The mannequin of the editor: faces {@code +z} and raises an arm when the timeline starts, so hand
 * effects can be tuned against something that moves like a caster
 */
public final class DummyRig {
    public static final float SHOULDER_HEIGHT = 1.38f, SHOULDER_SIDE = 0.31f, ARM = 0.68f;
    private static final float LOWER = 0.25f, RAISE = 0.2f;

    private DummyRig() {}

    /**
     * @param time seconds within the cycle
     * @param duration length of the cycle
     * @return angle of the casting arm in radians, {@code 0} hanging down and {@code pi/2} pointing forward
     */
    public static float armAngle(float time, float duration) {
        float hold = Math.min(duration * 0.6f, 1);
        float raised;
        if (time <= hold) raised = 1;
        else if (time < hold + LOWER) raised = 1 - (time - hold) / LOWER;
        // Winds up again just before the next cast
        else raised = Math.max(0, (time - (duration - RAISE)) / RAISE);
        raised = Math.max(0, Math.min(1, raised));
        return (float) (Math.PI / 2) * raised * raised * (3 - 2 * raised);
    }

    /**
     * @param left whether it is the left hand
     * @return position of the hand relative to the feet
     */
    public static float[] hand(float time, float duration, boolean left) {
        float angle = armAngle(time, duration);
        return new float[] {left ? SHOULDER_SIDE : -SHOULDER_SIDE, SHOULDER_HEIGHT - ARM * (float) Math.cos(angle),
                ARM * (float) Math.sin(angle)};
    }
}
