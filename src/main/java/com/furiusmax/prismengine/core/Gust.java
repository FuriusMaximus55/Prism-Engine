package com.furiusmax.prismengine.core;

/**
 * A wave of force spreading from a point in a cone, which parts what other effects have in the air. Nothing is
 * really moved: the wave only says how far aside a point is shown at a given time, and that returns to zero
 *
 * @param x apex of the cone
 * @param y apex of the cone
 * @param z apex of the cone
 * @param dx unit direction the wave travels
 * @param dy unit direction the wave travels
 * @param dz unit direction the wave travels
 * @param range reach in blocks
 * @param angle half angle of the cone, in degrees
 * @param speed blocks per second the front advances
 * @param strength blocks things are pushed aside at the peak
 * @param lift blocks things are raised at the peak
 * @param hold seconds the way stays open
 * @param recover seconds it then takes to close again
 */
public record Gust(double x, double y, double z, double dx, double dy, double dz, float range, float angle,
                   float speed, float strength, float lift, float hold, float recover) {

    /** Seconds it takes to open, fast enough to read as a blow */
    private static final double ATTACK = 0.035;
    /** Degrees over which the edge of the cone fades out */
    private static final double EDGE = 14;
    /** Heights count for less, so ground effects in front of the caster are still caught */
    private static final double FLAT = 0.55;

    /**
     * @param px point to test
     * @param py point to test
     * @param pz point to test
     * @param age seconds since the gust started
     * @return how open the way is at that point, from 0 to 1
     */
    public double openness(double px, double py, double pz, double age) {
        double ox = px - x, oy = (py - y) * FLAT, oz = pz - z;
        double distance = Math.sqrt(ox * ox + oy * oy + oz * oz);
        double tau = age - distance / speed;
        if (tau <= 0 || distance > range) return 0;
        double length = Math.sqrt(dx * dx + dy * dy * FLAT * FLAT + dz * dz);
        double along = distance < 1e-4 ? 1 : (ox * dx + oy * dy * FLAT + oz * dz) / (distance * length);
        double off = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, along))));
        // Right next to the caster everything is caught
        double side = distance < 1 ? 1 : 1 - smooth((off - angle) / EDGE);
        double far = 1 - smooth((distance - range * 0.8) / (range * 0.2));
        double time = (1 - Math.exp(-tau / ATTACK)) * (1 - smooth((tau - hold) / recover));
        return side * far * time;
    }

    /**
     * Adds how far aside a point is shown: away from the axis of the cone, and a little forwards and up
     *
     * @param seed from 0 to 1, spreads apart what sits right on the axis
     * @param out offset the displacement is added to
     * @return the openness at the point
     */
    public double part(double px, double py, double pz, double age, float seed, float[] out) {
        double open = openness(px, py, pz, age);
        if (open <= 0) return 0;
        double ox = px - x, oy = py - y, oz = pz - z;
        double along = ox * dx + oy * dy + oz * dz;
        double rx = ox - dx * along, ry = oy - dy * along, rz = oz - dz * along;
        double radial = Math.sqrt(rx * rx + ry * ry + rz * rz);
        // On the axis there is no side to go to, each thing picks its own around it
        double turn = seed * Math.PI * 2, own = Math.max(0, 1 - radial / 0.5);
        double flat = Math.max(1e-4, Math.hypot(dx, dz));
        rx = rx / Math.max(radial, 1e-4) * (1 - own) + Math.cos(turn) * -dz / flat * own;
        ry = ry / Math.max(radial, 1e-4) * (1 - own) + Math.abs(Math.sin(turn)) * own;
        rz = rz / Math.max(radial, 1e-4) * (1 - own) + Math.cos(turn) * dx / flat * own;
        // Never down into the ground
        if (ry < 0) ry *= 0.15;
        double push = strength * open;
        out[0] += (float) ((rx * 0.85 + dx * 0.5) * push);
        out[1] += (float) ((ry * 0.6 + dy * 0.5) * push + lift * open);
        out[2] += (float) ((rz * 0.85 + dz * 0.5) * push);
        return open;
    }

    /** @return seconds until nothing is displaced any more */
    public float duration() {
        return range / speed + hold + recover;
    }

    private static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }
}
