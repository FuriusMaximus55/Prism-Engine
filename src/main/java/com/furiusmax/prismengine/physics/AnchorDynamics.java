package com.furiusmax.prismengine.physics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Server side of an anchor: a weight on a length of chain. It falls with the way the ship had, the water slows it
 * and it lies where it lands, so the ship runs on until the chain comes taut
 */
final class AnchorDynamics {
    private AnchorDynamics() {}

    /** From the ring, where the chain is made fast, to the bottom of the anchor */
    static final double TALL = 1.38;

    /**
     * Moves an anchor a tick
     *
     * @param hawse where the chain leaves the ship
     * @param way velocity of the ship
     */
    static void tick(Level level, Rigging.Anchor anchor, Vec3 hawse, Vec3 way) {
        anchor.lastOut = anchor.out;
        if (!anchor.down && (anchor.out <= 0 || anchor.at == null)) {
            stow(anchor);
            return;
        }
        if (anchor.at == null) {
            anchor.at = hawse;
            anchor.velocity = new Vec3(way.x, 0, way.z);
            anchor.out = 0;
        }
        if (anchor.down) {
            if (anchor.holding) {
                // Once on the bottom only the last bit of slack runs out, then the length stays as it is
                anchor.out = Mth.approach(anchor.out, anchor.scope, 0.35f);
                return;
            }
            boolean landed = fall(level, anchor);
            double far = anchor.at.distanceTo(hawse);
            anchor.out = (float) Math.min(Rigging.CHAIN, Math.max(anchor.out, Math.min(anchor.out + 0.45, far + 0.4)));
            tether(anchor, hawse);
            if (landed) {
                anchor.holding = true;
                anchor.scope = (float) Math.min(Rigging.CHAIN, Math.max(anchor.out, anchor.at.distanceTo(hawse) + 0.5));
            }
        } else {
            anchor.holding = false;
            anchor.out = Math.max(0, anchor.out - 0.14f);
            if (anchor.out <= 0) {
                stow(anchor);
                return;
            }
            fall(level, anchor);
            tether(anchor, hawse);
        }
    }

    static void stow(Rigging.Anchor anchor) {
        anchor.at = null;
        anchor.velocity = Vec3.ZERO;
        anchor.out = 0;
        anchor.holding = false;
    }

    /** The chain does not stretch */
    private static void tether(Rigging.Anchor anchor, Vec3 hawse) {
        Vec3 off = anchor.at.subtract(hawse);
        double far = off.length();
        if (far <= anchor.out || far < 1.0E-4) return;
        anchor.at = hawse.add(off.scale(anchor.out / far));
        anchor.velocity = anchor.velocity.scale(0.9);
    }

    /** @return whether it is resting on something */
    private static boolean fall(Level level, Rigging.Anchor anchor) {
        BlockPos under = BlockPos.containing(anchor.at.x, anchor.at.y - TALL, anchor.at.z);
        if (!level.isLoaded(under)) return false;
        boolean wet = !level.getFluidState(under).isEmpty();
        double drag = wet ? 0.86 : 0.98;
        Vec3 velocity = anchor.velocity.add(0, wet ? -0.045 : -0.06, 0).scale(drag);
        Vec3 next = anchor.at.add(velocity);
        BlockPos pos = BlockPos.containing(next.x, next.y - TALL, next.z);
        var shape = level.getBlockState(pos).getCollisionShape(level, pos);
        if (!shape.isEmpty()) {
            double top = pos.getY() + shape.max(Direction.Axis.Y);
            if (next.y - TALL <= top) {
                anchor.at = new Vec3(next.x, top + TALL, next.z);
                anchor.velocity = Vec3.ZERO;
                return true;
            }
        }
        anchor.at = next;
        anchor.velocity = velocity;
        return false;
    }
}
