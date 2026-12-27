package com.furiusmax.prismengine.core;

/**
 * Orientation frames, stored as nine floats: the right, up and forward axes
 */
public final class Frame {
    /** Camera space, where forward is negative z */
    public static final float[] VIEW = {1, 0, 0, 0, 1, 0, 0, 0, -1};

    private Frame() {}

    /**
     * @param yaw horizontal angle in degrees, {@code 0} faces positive z
     * @param pitch vertical angle in degrees, positive looks down
     * @param out receives the frame facing that way
     * @return {@code out}
     */
    public static float[] look(float yaw, float pitch, float[] out) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        float sy = (float) Math.sin(y), cy = (float) Math.cos(y);
        float sp = (float) Math.sin(p), cp = (float) Math.cos(p);
        out[0] = -cy;
        out[1] = 0;
        out[2] = -sy;
        out[3] = -sy * sp;
        out[4] = cp;
        out[5] = cy * sp;
        out[6] = -sy * cp;
        out[7] = -sp;
        out[8] = cy * cp;
        return out;
    }

    /**
     * @return the world component {@code axis} of a vector given as right, up and forward amounts
     */
    public static float apply(float[] frame, int axis, float right, float up, float forward) {
        return frame[axis] * right + frame[3 + axis] * up + frame[6 + axis] * forward;
    }
}
