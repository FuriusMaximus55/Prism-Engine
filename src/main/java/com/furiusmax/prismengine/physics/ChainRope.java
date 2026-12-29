package com.furiusmax.prismengine.physics;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The shape of an anchor chain, worked out by each client for itself: points that fall and swing, held together by
 * links that do not stretch, with both ends tied
 */
public final class ChainRope {
    private static final double LINK = 0.8;
    private static final int MOST = 60;

    private final List<Vec3> now = new ArrayList<>(), was = new ArrayList<>();

    /** Moves the chain a tick between the ship and the anchor */
    void tick(Level level, Vec3 hawse, Vec3 end, double length) {
        if (length < 0.3) {
            now.clear();
            was.clear();
            return;
        }
        int links = Math.max(1, Math.min(MOST, (int) Math.ceil(length / LINK)));
        if (now.isEmpty()) {
            for (int i = 0; i <= links; i++) {
                now.add(hawse.lerp(end, i / (double) links));
                was.add(now.get(i));
            }
        }
        // New links come out of the ship, and go back into it
        while (now.size() < links + 1) {
            now.add(1, now.get(0));
            was.add(1, was.get(0));
        }
        while (now.size() > links + 1) {
            now.remove(1);
            was.remove(1);
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 1; i < links; i++) {
            Vec3 point = now.get(i);
            boolean wet = !level.getFluidState(pos.set(point.x, point.y, point.z)).isEmpty();
            Vec3 velocity = point.subtract(was.get(i)).scale(wet ? 0.7 : 0.95);
            was.set(i, point);
            now.set(i, point.add(velocity).add(0, wet ? -0.03 : -0.06, 0));
        }
        was.set(0, now.get(0));
        was.set(links, now.get(links));
        now.set(0, hawse);
        now.set(links, end);
        double link = length / links;
        for (int pass = 0; pass < 24; pass++) {
            for (int i = 0; i < links; i++) {
                Vec3 a = now.get(i), b = now.get(i + 1), along = b.subtract(a);
                double far = along.length();
                if (far <= link || links == 1) continue;
                Vec3 fix = along.scale((far - link) / far);
                if (i == 0) now.set(i + 1, b.subtract(fix));
                else if (i == links - 1) now.set(i, a.add(fix));
                else {
                    now.set(i, a.add(fix.scale(0.5)));
                    now.set(i + 1, b.subtract(fix.scale(0.5)));
                }
            }
        }
        // It lies on the bottom instead of going through it
        for (int i = 1; i < links; i++) {
            Vec3 point = now.get(i);
            var shape = level.getBlockState(pos.set(point.x, point.y, point.z)).getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            double top = pos.getY() + shape.max(Direction.Axis.Y);
            if (point.y < top) now.set(i, new Vec3(point.x, top + 0.05, point.z));
        }
    }

    /** @return the points from the ship to the anchor, part of the way through the last tick */
    public List<Vec3> points(float partialTick) {
        List<Vec3> points = new ArrayList<>(now.size());
        for (int i = 0; i < now.size(); i++) points.add(was.get(i).lerp(now.get(i), partialTick));
        return points;
    }
}
