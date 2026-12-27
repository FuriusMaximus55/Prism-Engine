package com.furiusmax.prismengine.core;

import java.util.HashMap;
import java.util.Map;

/** Spheres where particles live slower or stand still, kept up by the time layers that are playing */
public final class TimeZones {
    private record Zone(double x, double y, double z, double radius, float factor, long until) {}

    private static final Map<Object, Zone> ZONES = new HashMap<>();

    private TimeZones() {
    }

    /**
     * Keeps a zone for a moment, called every tick
     *
     * @param key owner of the zone, so it moves instead of piling up
     * @param factor how fast time runs inside, {@code 0} stands still
     */
    public static void keep(Object key, double x, double y, double z, double radius, float factor) {
        ZONES.put(key, new Zone(x, y, z, radius, factor, System.currentTimeMillis() + 120));
    }

    /** @return whether any zone is up, dropping the lapsed ones */
    public static boolean active() {
        if (ZONES.isEmpty()) return false;
        long now = System.currentTimeMillis();
        ZONES.values().removeIf(zone -> zone.until < now);
        return !ZONES.isEmpty();
    }

    /** @return how fast time runs at a point, {@code 1} outside every zone */
    public static float factor(double x, double y, double z) {
        float factor = 1;
        for (Zone zone : ZONES.values()) {
            double dx = x - zone.x, dy = y - zone.y, dz = z - zone.z;
            if (dx * dx + dy * dy + dz * dz < zone.radius * zone.radius) factor = Math.min(factor, zone.factor);
        }
        return factor;
    }

    public static void clear() {
        ZONES.clear();
    }
}
