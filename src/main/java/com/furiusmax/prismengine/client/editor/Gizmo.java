package com.furiusmax.prismengine.client.editor;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Coloured rings and arrows drawn over a viewport, dragged to change one value each
 */
final class Gizmo {
    static final int[] COLORS = {0xFFFF5C5C, 0xFF6BE675, 0xFF4DA3FF};
    private static final int SEGMENTS = 48;
    private static final double REACH = 6;

    /**
     * @param axis which value it changes, {@code 0} to {@code 2}
     * @param ring whether it turns rather than moves
     * @param direction rotation axis of a ring, or how far in the world one unit of the value moves an arrow
     */
    record Handle(int axis, boolean ring, Vector3f direction) {}

    /** A drawn piece of a handle: its ends on screen and the screen movement of one unit of the value there */
    private record Segment(Handle handle, float x0, float y0, float x1, float y1, float ux, float uy) {}

    private final List<Segment> segments = new ArrayList<>();
    private Segment held, hovered;

    void clear() {
        segments.clear();
        hovered = null;
    }

    boolean holding() {
        return held != null;
    }

    /**
     * @param pivot point the handles are around, in the world
     * @param size radius of the rings and length of the arrows in blocks
     */
    void draw(EditorUi ui, PreviewViewport viewport, Vec3 pivot, List<Handle> handles, double size) {
        segments.clear();
        for (Handle handle : handles) {
            if (handle.ring()) ring(viewport, pivot, handle, size);
            else arrow(viewport, pivot, handle, size);
        }
        hovered = held != null ? held : nearest(ui.mx, ui.my);
        for (Segment s : segments) {
            boolean lit = hovered != null && s.handle().axis() == hovered.handle().axis();
            ui.line(s.x0(), s.y0(), s.x1(), s.y1(), lit ? 3 : 1, lit ? 0xFFFFFFFF : COLORS[s.handle().axis()]);
        }
        float[] center = viewport.project(pivot.x, pivot.y, pivot.z);
        if (center != null) {
            ui.g.fill((int) center[0] - 2, (int) center[1] - 2, (int) center[0] + 3, (int) center[1] + 3, 0xFF000000);
            ui.g.fill((int) center[0] - 1, (int) center[1] - 1, (int) center[0] + 2, (int) center[1] + 2, 0xFFFFFFFF);
        }
    }

    private void ring(PreviewViewport viewport, Vec3 pivot, Handle handle, double size) {
        Vector3f axis = new Vector3f(handle.direction()).normalize();
        // Any two directions across the axis, the second a quarter turn from the first
        Vector3f other = Math.abs(axis.x) < 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f u = new Vector3f(axis).cross(other).normalize(), v = new Vector3f(axis).cross(u);
        float[] last = null;
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = Math.PI * 2 * i / SEGMENTS;
            float cos = (float) (Math.cos(angle) * size), sin = (float) (Math.sin(angle) * size);
            float[] next = viewport.project(pivot.x + u.x * cos + v.x * sin, pivot.y + u.y * cos + v.y * sin,
                    pivot.z + u.z * cos + v.z * sin);
            if (last != null && next != null) {
                // Screen movement of one degree along the ring
                float degrees = 360f / SEGMENTS;
                segments.add(new Segment(handle, last[0], last[1], next[0], next[1],
                        (next[0] - last[0]) / degrees, (next[1] - last[1]) / degrees));
            }
            last = next;
        }
    }

    private void arrow(PreviewViewport viewport, Vec3 pivot, Handle handle, double size) {
        Vector3f unit = handle.direction(), axis = new Vector3f(unit).normalize((float) size);
        float[] from = viewport.project(pivot.x, pivot.y, pivot.z);
        float[] to = viewport.project(pivot.x + axis.x, pivot.y + axis.y, pivot.z + axis.z);
        float[] one = viewport.project(pivot.x + unit.x, pivot.y + unit.y, pivot.z + unit.z);
        if (from == null || to == null || one == null) return;
        float ux = one[0] - from[0], uy = one[1] - from[1];
        segments.add(new Segment(handle, from[0], from[1], to[0], to[1], ux, uy));
        // Head of the arrow
        float dx = to[0] - from[0], dy = to[1] - from[1];
        float length = (float) Math.max(1, Math.sqrt(dx * dx + dy * dy));
        dx /= length;
        dy /= length;
        for (int side = -1; side <= 1; side += 2) {
            segments.add(new Segment(handle, to[0], to[1], to[0] - dx * 7 - dy * 4 * side,
                    to[1] - dy * 7 + dx * 4 * side, ux, uy));
        }
    }

    private Segment nearest(double x, double y) {
        Segment best = null;
        double closest = REACH;
        for (Segment s : segments) {
            double dx = s.x1() - s.x0(), dy = s.y1() - s.y0(), length = dx * dx + dy * dy;
            double t = length == 0 ? 0 : Math.max(0, Math.min(1, ((x - s.x0()) * dx + (y - s.y0()) * dy) / length));
            double distance = Math.hypot(x - s.x0() - dx * t, y - s.y0() - dy * t);
            if (distance < closest) {
                closest = distance;
                best = s;
            }
        }
        return best;
    }

    /** @return the handle now held, {@code null} if there is none under that point */
    Handle press(double x, double y) {
        held = nearest(x, y);
        return held == null ? null : held.handle();
    }

    /** @return how much the value of the held handle changes with that mouse movement */
    double drag(double dx, double dy) {
        if (held == null) return 0;
        double length = held.ux() * held.ux() + held.uy() * held.uy();
        // A handle seen end on would turn a small movement into a huge change
        double floor = held.handle().ring() ? 0.09 : 1e-3;
        return (dx * held.ux() + dy * held.uy()) / Math.max(floor, length);
    }

    void release() {
        held = null;
    }
}
