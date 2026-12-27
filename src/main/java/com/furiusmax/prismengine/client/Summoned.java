package com.furiusmax.prismengine.client;

import java.util.List;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** One cast of a domain, debris or creature layer, fixed where it was made */
final class Summoned {
    /** Age of the effect when it appeared */
    private final float born;
    private final Vec3 origin;
    /** Heading of the cast, see {@link com.furiusmax.prismengine.core.Frame} */
    private final float[] frame;
    /** Blocks of a debris layer, empty otherwise */
    private final List<Piece> pieces;
    /** Model broken apart by a shatter layer */
    Shatter shatter;
    /** Seconds after appearing at which a creature struck something, negative while it has not */
    float hit = -1;
    /** Seconds after appearing at which debris reaches the ground or its target, negative until known */
    float lands = -1;
    /** Whether the landing has been announced */
    boolean landed;
    /** Where the creature was last seen, or where thrown blocks end */
    Vec3 last;

    Summoned(float born, Vec3 origin, float[] frame, List<Piece> pieces) {
        this.born = born;
        this.origin = origin;
        this.frame = frame;
        this.pieces = pieces;
        last = origin;
    }

    float born() {
        return born;
    }

    Vec3 origin() {
        return origin;
    }

    float[] frame() {
        return frame;
    }

    List<Piece> pieces() {
        return pieces;
    }

    /**
     * @param home center of the block it copies, relative to the origin
     * @param delay share of the rise it waits before leaving the ground
     * @param light brightness above the block when it was taken
     */
    record Piece(BlockState state, Vec3 home, float size, float delay, float seed, float light) {}
}
