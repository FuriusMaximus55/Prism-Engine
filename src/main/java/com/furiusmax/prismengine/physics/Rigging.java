package com.furiusmax.prismengine.physics;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * What moves on a ship besides the ship: its sails, one by one, and its anchors. The server moves them and the client
 * is told every tick
 */
public final class Rigging {
    /** Farthest a yard turns to each side */
    public static final float YARD_LIMIT = 75;
    /** A sail takes four seconds to go all the way */
    public static final float HOIST = 0.0125f;
    public static final float BRACE = 1.5f;

    /** The sail of one mast, by the cell of its foot */
    public static final class Mast {
        public float set, lastSet, angle, lastAngle;
        float setGoal, angleGoal;

        void tick() {
            lastSet = set;
            lastAngle = angle;
            set = Mth.approach(set, setGoal, HOIST);
            angle = Mth.approach(angle, angleGoal, BRACE);
        }
    }

    /** One anchor, by the cell of its winch */
    public static final class Anchor {
        /** Whether it was let go */
        public boolean down;
        /** Blocks of chain out */
        public float out, lastOut;
        /** Where its ring is in the world, {@code null} while it is stowed */
        public Vec3 at, lastAt;
        /** Client: what the server last said */
        private float outGoal;
        private Vec3 atGoal;
        /** Client: the shape of its chain */
        public final ChainRope chain = new ChainRope();
        /** Server: how it is moving, whether it is on the bottom and how much chain it takes there */
        Vec3 velocity = Vec3.ZERO;
        boolean holding;
        float scope;
        /** Server: ticks left before the chain coming taut jolts the ship again */
        int jolted;
    }

    /** Longest chain of an anchor */
    static final int CHAIN = 48;

    /** A job on the ropes for whoever crews the ship, done from the station */
    public record Chore(Job job, BlockPos station) {}

    public enum Job { ANCHOR, YARD, SAIL }

    /** Farthest a brace reaches from its mast */
    private static final int REACH = 12;

    /** @return foot of the mast whose yard a brace turns, or {@code null} if none is close */
    public static BlockPos mastFor(BlockPos brace, Iterable<BlockPos> feet) {
        BlockPos best = null;
        double nearest = REACH * REACH + 1;
        for (BlockPos foot : feet) {
            double dx = foot.getX() - brace.getX(), dz = foot.getZ() - brace.getZ();
            // A mast on the same deck wins over one that starts far below
            double far = dx * dx + dz * dz + Math.abs(foot.getY() - brace.getY()) * 0.5;
            if (far < nearest) {
                nearest = far;
                best = foot;
            }
        }
        return best;
    }

    /** @return 1 for a brace to starboard of its mast, -1 to port */
    public static int side(BlockPos brace, BlockPos foot, Direction bow) {
        Direction right = bow.getClockWise();
        int off = (brace.getX() - foot.getX()) * right.getStepX() + (brace.getZ() - foot.getZ()) * right.getStepZ();
        return off < 0 ? -1 : 1;
    }

    /** @return foot of the mast furthest aft, the one with the gaff sail */
    public static BlockPos aftMost(Iterable<BlockPos> feet, Direction bow) {
        BlockPos last = null;
        int least = Integer.MAX_VALUE;
        for (BlockPos foot : feet) {
            int along = foot.getX() * bow.getStepX() + foot.getZ() * bow.getStepZ();
            if (along < least) {
                least = along;
                last = foot;
            }
        }
        return last;
    }

    public final Map<BlockPos, Mast> masts = new HashMap<>();
    public final Map<BlockPos, Anchor> anchors = new HashMap<>();
    /** Way the bow points, in cells */
    public Direction bow = Direction.SOUTH;
    public float windYaw, windStrength;
    /** Blocks a tick ahead, share of the hull that is full of water and turn of the wheel */
    public float speed, water, wheel;

    void write(FriendlyByteBuf buf) {
        buf.writeByte(bow.get2DDataValue());
        buf.writeFloat(windYaw);
        buf.writeFloat(windStrength);
        buf.writeFloat(speed);
        buf.writeFloat(water);
        buf.writeFloat(wheel);
        buf.writeVarInt(masts.size());
        masts.forEach((cell, mast) -> {
            buf.writeBlockPos(cell);
            buf.writeFloat(mast.set);
            buf.writeFloat(mast.angle);
        });
        buf.writeVarInt(anchors.size());
        anchors.forEach((cell, anchor) -> {
            buf.writeBlockPos(cell);
            buf.writeFloat(anchor.out);
            buf.writeBoolean(anchor.down);
            buf.writeBoolean(anchor.at != null);
            if (anchor.at != null) buf.writeVec3(anchor.at);
        });
    }

    /** Client: takes what the server says, remembering what there was to draw in between */
    void read(FriendlyByteBuf buf) {
        bow = Direction.from2DDataValue(buf.readByte());
        windYaw = buf.readFloat();
        windStrength = buf.readFloat();
        speed = buf.readFloat();
        water = buf.readFloat();
        wheel = buf.readFloat();
        Map<BlockPos, Mast> told = new HashMap<>();
        for (int i = buf.readVarInt(); i > 0; i--) {
            BlockPos cell = buf.readBlockPos();
            float set = buf.readFloat(), angle = buf.readFloat();
            Mast mast = masts.get(cell);
            if (mast == null) {
                mast = new Mast();
                mast.set = mast.lastSet = set;
                mast.angle = mast.lastAngle = angle;
            }
            mast.setGoal = set;
            mast.angleGoal = angle;
            told.put(cell, mast);
        }
        masts.clear();
        masts.putAll(told);
        Map<BlockPos, Anchor> held = new HashMap<>();
        for (int i = buf.readVarInt(); i > 0; i--) {
            BlockPos cell = buf.readBlockPos();
            float out = buf.readFloat();
            boolean down = buf.readBoolean();
            Vec3 at = buf.readBoolean() ? buf.readVec3() : null;
            Anchor anchor = anchors.get(cell);
            if (anchor == null) {
                anchor = new Anchor();
                anchor.out = anchor.lastOut = out;
                anchor.at = anchor.lastAt = at;
            }
            anchor.down = down;
            anchor.outGoal = out;
            anchor.atGoal = at;
            held.put(cell, anchor);
        }
        anchors.clear();
        anchors.putAll(held);
    }

    /**
     * Client, once a tick: glides towards the last word of the server. Packets do not arrive evenly, and drawn as
     * they come the yards would move in jerks
     */
    void ease() {
        for (Mast mast : masts.values()) {
            mast.lastSet = mast.set;
            mast.lastAngle = mast.angle;
            mast.set += (mast.setGoal - mast.set) * 0.4f;
            mast.angle += (mast.angleGoal - mast.angle) * 0.4f;
        }
        for (Anchor anchor : anchors.values()) {
            anchor.lastOut = anchor.out;
            anchor.out += (anchor.outGoal - anchor.out) * 0.5f;
            if (anchor.atGoal == null || anchor.at == null) {
                anchor.at = anchor.lastAt = anchor.atGoal;
            } else {
                anchor.lastAt = anchor.at;
                anchor.at = anchor.at.lerp(anchor.atGoal, 0.5);
            }
        }
    }

    void save(CompoundTag tag) {
        ListTag sails = new ListTag();
        masts.forEach((cell, mast) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Cell", cell.asLong());
            entry.putFloat("Set", mast.set);
            entry.putFloat("Angle", mast.angle);
            sails.add(entry);
        });
        tag.put("Masts", sails);
        ListTag chains = new ListTag();
        anchors.forEach((cell, anchor) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Cell", cell.asLong());
            entry.putFloat("Out", anchor.out);
            entry.putBoolean("Down", anchor.down);
            if (anchor.at != null) {
                entry.putDouble("X", anchor.at.x);
                entry.putDouble("Y", anchor.at.y);
                entry.putDouble("Z", anchor.at.z);
                entry.putBoolean("Holding", anchor.holding);
                entry.putFloat("Scope", anchor.scope);
            }
            chains.add(entry);
        });
        tag.put("Anchors", chains);
    }

    void load(CompoundTag tag) {
        for (Tag element : tag.getList("Masts", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            Mast mast = new Mast();
            mast.set = mast.setGoal = entry.getFloat("Set");
            mast.angle = mast.angleGoal = entry.getFloat("Angle");
            masts.put(BlockPos.of(entry.getLong("Cell")), mast);
        }
        for (Tag element : tag.getList("Anchors", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            Anchor anchor = new Anchor();
            anchor.out = entry.getFloat("Out");
            anchor.down = entry.getBoolean("Down");
            if (entry.contains("X")) {
                anchor.at = new Vec3(entry.getDouble("X"), entry.getDouble("Y"), entry.getDouble("Z"));
                anchor.holding = entry.getBoolean("Holding");
                anchor.scope = entry.getFloat("Scope");
            }
            anchors.put(BlockPos.of(entry.getLong("Cell")), anchor);
        }
    }
}
