package com.furiusmax.prismengine.client.physics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import org.joml.Vector3f;

/**
 * A rope tied at both ends. What is simulated is how far it strays from the straight line between them, so the ends
 * are always exactly where they are tied, however fast that moves, and the rest of the rope lags and swings behind
 */
final class SoftRope {
    private static final int PARTS = 10;

    /** The ropes of one mast */
    static final class Set {
        private final SoftRope[] ropes = new SoftRope[40];
        private int tick = Integer.MIN_VALUE;
        private boolean moving;
        /** Where the boom of the gaff sail is, degrees off the stern, positive to starboard, and a tick ago */
        private float boom = Float.NaN, lastBoom;
        private float partial;

        /** Lets the boom swing towards a place, a bit every tick. @return where it is */
        float boom(float towards) {
            if (Float.isNaN(boom)) boom = lastBoom = towards;
            else if (moving) {
                lastBoom = boom;
                boom = net.minecraft.util.Mth.approach(boom, towards, 2);
            }
            return lastBoom + (boom - lastBoom) * partial;
        }

        /** @return the side the boom is on, 1 to starboard */
        int boomSide() {
            return boom < 0 ? -1 : 1;
        }

        /**
         * To be called once a frame before drawing
         *
         * @param time ticks, with the part of the current one
         */
        void frame(float time) {
            int now = (int) Math.floor(time);
            moving = now != tick;
            partial = time - now;
            // Out of sight for a while: it settles again instead of whipping across
            if (moving && Math.abs(now - tick) > 5) java.util.Arrays.fill(ropes, null);
            tick = now;
        }

        /**
         * Moves and draws one rope
         *
         * @param slot which of the ropes of the mast it is
         * @param sag how far the middle hangs below the straight line
         * @param wind how far the wind bows the middle
         */
        void draw(int slot, PoseStack pose, VertexConsumer out, Vector3f from, Vector3f to, float sag, Vector3f wind,
                  float time, int light) {
            SoftRope rope = ropes[slot];
            if (rope == null) {
                rope = ropes[slot] = new SoftRope();
                rope.tick(from, to, sag, wind, time + slot * 7);
            } else if (moving) {
                rope.tick(from, to, sag, wind, time + slot * 7);
            }
            rope.draw(pose, out, from, to, time - (float) Math.floor(time), light);
        }
    }

    private static final Map<Object, java.util.HashMap<BlockPos, Set>> SETS = new WeakHashMap<>();

    /** @return the ropes of a mast, which live as long as what owns it */
    static Set of(Object owner, BlockPos foot) {
        return SETS.computeIfAbsent(owner, key -> new java.util.HashMap<>())
                .computeIfAbsent(foot.immutable(), cell -> new Set());
    }

    private final Vector3f[] off = new Vector3f[PARTS + 1], was = new Vector3f[PARTS + 1],
            line = new Vector3f[PARTS + 1];

    private SoftRope() {
        for (int i = 0; i <= PARTS; i++) {
            off[i] = new Vector3f();
            was[i] = new Vector3f();
        }
    }

    private void tick(Vector3f from, Vector3f to, float sag, Vector3f wind, float time) {
        Vector3f[] before = new Vector3f[PARTS + 1];
        for (int i = 0; i <= PARTS; i++) before[i] = new Vector3f(off[i]);
        for (int i = 1; i < PARTS; i++) {
            float t = i / (float) PARTS, arch = 4 * t * (1 - t);
            Vector3f base = new Vector3f(from).lerp(to, t);
            Vector3f moved = line[i] == null ? new Vector3f() : new Vector3f(base).sub(line[i]);
            line[i] = base;
            // Gusts come slowly: a taut rope does not flutter
            float gust = 0.9f + 0.1f * (float) Math.sin(time * 0.05f + i * 0.2f);
            Vector3f rest = new Vector3f(wind).mul(arch * gust);
            rest.y -= sag * arch;
            Vector3f pull = new Vector3f(before[i - 1]).add(before[i + 1]).mul(0.5f).sub(before[i]);
            off[i].add(new Vector3f(before[i]).sub(was[i]).mul(0.7f)).sub(moved.mul(0.35f)).add(pull.mul(0.25f))
                    .add(rest.sub(before[i]).mul(0.12f));
            if (off[i].lengthSquared() > 1) off[i].normalize();
        }
        // The offsets of the tick before give the rope its swing, and are what is drawn from
        for (int i = 0; i <= PARTS; i++) was[i].set(before[i]);
    }

    private void draw(PoseStack pose, VertexConsumer out, Vector3f from, Vector3f to, float partialTick, int light) {
        Vector3f start = new Vector3f(from);
        for (int i = 1; i <= PARTS; i++) {
            Vector3f end = new Vector3f(from).lerp(to, i / (float) PARTS)
                    .add(new Vector3f(was[i]).lerp(off[i], partialTick));
            MastRenderer.line(pose, out, start.x, start.y, start.z, end.x, end.y, end.z, 0.022f, light);
            start = end;
        }
    }
}
