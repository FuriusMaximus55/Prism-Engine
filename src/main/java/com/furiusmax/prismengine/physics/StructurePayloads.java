package com.furiusmax.prismengine.physics;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Messages about the blocks of moving structures
 */
public final class StructurePayloads {
    private StructurePayloads() {}

    /** A client finished mining a block of a structure */
    public record Mine(int entity, BlockPos cell) implements CustomPacketPayload {
        public static final Type<Mine> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "mine"));
        public static final StreamCodec<FriendlyByteBuf, Mine> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entity);
                    buf.writeBlockPos(p.cell);
                },
                buf -> new Mine(buf.readVarInt(), buf.readBlockPos()));

        @Override
        public Type<Mine> type() {
            return TYPE;
        }
    }

    /** A client used a block of a structure: opened it, switched it or built against it */
    public record Use(int entity, BlockPos cell, Direction face, Vec3 point) implements CustomPacketPayload {
        public static final Type<Use> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "use"));
        public static final StreamCodec<FriendlyByteBuf, Use> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entity);
                    buf.writeBlockPos(p.cell);
                    buf.writeEnum(p.face);
                    buf.writeDouble(p.point.x);
                    buf.writeDouble(p.point.y);
                    buf.writeDouble(p.point.z);
                },
                buf -> new Use(buf.readVarInt(), buf.readBlockPos(), buf.readEnum(Direction.class),
                        new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble())));

        @Override
        public Type<Use> type() {
            return TYPE;
        }
    }

    /**
     * @param cell position in the structure
     * @param state block state id, air when the block is gone
     * @param data what its block entity shows, or {@code null}
     */
    public record Change(BlockPos cell, int state, CompoundTag data) {}

    /** Blocks of a structure changed */
    public record Changed(int entity, List<Change> changes) implements CustomPacketPayload {
        public static final Type<Changed> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "changed"));
        public static final StreamCodec<FriendlyByteBuf, Changed> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entity);
                    buf.writeVarInt(p.changes.size());
                    for (Change change : p.changes) {
                        buf.writeBlockPos(change.cell);
                        buf.writeVarInt(change.state);
                        buf.writeNbt(change.data);
                    }
                },
                buf -> {
                    int entity = buf.readVarInt();
                    List<Change> changes = new ArrayList<>();
                    for (int i = buf.readVarInt(); i > 0; i--) {
                        changes.add(new Change(buf.readBlockPos(), buf.readVarInt(), buf.readNbt()));
                    }
                    return new Changed(entity, changes);
                });

        @Override
        public Type<Changed> type() {
            return TYPE;
        }
    }

    /** A player changed the settings of an assembly core, or asked it to assemble */
    public record Core(BlockPos pos, int[] range, boolean water, boolean outline, boolean assemble)
            implements CustomPacketPayload {
        public static final Type<Core> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "core"));
        public static final StreamCodec<FriendlyByteBuf, Core> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeBlockPos(p.pos);
                    for (int i = 0; i < 6; i++) buf.writeVarInt(p.range[i]);
                    buf.writeBoolean(p.water);
                    buf.writeBoolean(p.outline);
                    buf.writeBoolean(p.assemble);
                },
                buf -> {
                    BlockPos pos = buf.readBlockPos();
                    int[] range = new int[6];
                    for (int i = 0; i < 6; i++) range[i] = buf.readVarInt();
                    return new Core(pos, range, buf.readBoolean(), buf.readBoolean(), buf.readBoolean());
                });

        @Override
        public Type<Core> type() {
            return TYPE;
        }

        /** Server side of the message */
        public void apply(ServerPlayer player) {
            if (!(player.level().getBlockEntity(pos) instanceof AssemblyCoreEntity core) || !player.mayBuild()
                    || !player.canInteractWithBlock(pos, 4) || !player.level().mayInteract(player, pos)) return;
            core.configure(range, water, outline);
            if (assemble) PrismAssembly.assemble(player, core);
        }
    }

    /** A player used the core of a structure, its menu opens */
    public record CoreMenu(int entity, BlockPos cell) implements CustomPacketPayload {
        public static final Type<CoreMenu> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "core_menu"));
        public static final StreamCodec<FriendlyByteBuf, CoreMenu> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entity);
                    buf.writeBlockPos(p.cell);
                },
                buf -> new CoreMenu(buf.readVarInt(), buf.readBlockPos()));

        @Override
        public Type<CoreMenu> type() {
            return TYPE;
        }
    }

    /**
     * What was chosen in that menu
     *
     * @param core cell of the core it was chosen at
     * @param mast foot of the mast to dress
     * @param look a {@link SailLook}, or {@code null} to take the ship apart
     */
    public record Dress(int entity, BlockPos core, BlockPos mast, CompoundTag look) implements CustomPacketPayload {
        public static final Type<Dress> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "dress"));
        public static final StreamCodec<FriendlyByteBuf, Dress> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entity);
                    buf.writeBlockPos(p.core);
                    buf.writeBlockPos(p.mast);
                    buf.writeNbt(p.look);
                },
                buf -> new Dress(buf.readVarInt(), buf.readBlockPos(), buf.readBlockPos(), buf.readNbt()));

        @Override
        public Type<Dress> type() {
            return TYPE;
        }
    }

    /** A structure starts turning */
    public record Turn(int entity, Quaternionf from, Quaternionf to, int ticks) implements CustomPacketPayload {
        public static final Type<Turn> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "turn"));
        public static final StreamCodec<FriendlyByteBuf, Turn> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entity);
                    buf.writeQuaternion(p.from);
                    buf.writeQuaternion(p.to);
                    buf.writeVarInt(p.ticks);
                },
                buf -> new Turn(buf.readVarInt(), buf.readQuaternion(), buf.readQuaternion(), buf.readVarInt()));

        @Override
        public Type<Turn> type() {
            return TYPE;
        }
    }

    /** Where a ship is, every tick, and where those aboard are on it */
    public record Sail(int entity, Vec3 position, Quaternionf turn, float wheel, int sails, float flood,
                       int[] riders, Vec3[] places, byte[] rig) implements CustomPacketPayload {
        public static final Type<Sail> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "sail"));
        public static final StreamCodec<FriendlyByteBuf, Sail> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entity);
                    buf.writeVec3(p.position);
                    buf.writeQuaternion(p.turn);
                    buf.writeFloat(p.wheel);
                    buf.writeVarInt(p.sails + 1);
                    buf.writeFloat(p.flood);
                    buf.writeVarInt(p.riders.length);
                    for (int i = 0; i < p.riders.length; i++) {
                        buf.writeVarInt(p.riders[i]);
                        buf.writeVec3(p.places[i]);
                    }
                    buf.writeByteArray(p.rig);
                },
                buf -> {
                    int entity = buf.readVarInt();
                    Vec3 position = buf.readVec3();
                    Quaternionf turn = buf.readQuaternion();
                    float wheel = buf.readFloat();
                    int sails = buf.readVarInt() - 1;
                    float flood = buf.readFloat();
                    int[] riders = new int[buf.readVarInt()];
                    Vec3[] places = new Vec3[riders.length];
                    for (int i = 0; i < riders.length; i++) {
                        riders[i] = buf.readVarInt();
                        places[i] = buf.readVec3();
                    }
                    return new Sail(entity, position, turn, wheel, sails, flood, riders, places,
                            buf.readByteArray());
                });

        @Override
        public Type<Sail> type() {
            return TYPE;
        }
    }

    /** The player took the helm or let go of it */
    public record Helm(int entity, boolean piloting, BlockPos seat) implements CustomPacketPayload {
        public static final Type<Helm> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "helm"));
        public static final StreamCodec<FriendlyByteBuf, Helm> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entity);
                    buf.writeBoolean(p.piloting);
                    buf.writeBlockPos(p.seat);
                },
                buf -> new Helm(buf.readVarInt(), buf.readBoolean(), buf.readBlockPos()));

        @Override
        public Type<Helm> type() {
            return TYPE;
        }
    }

    /** Keys held at the helm */
    public record Steer(int entity, int turn, int sail, int lift, boolean leave) implements CustomPacketPayload {
        public static final Type<Steer> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "steer"));
        public static final StreamCodec<FriendlyByteBuf, Steer> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entity);
                    buf.writeByte(p.turn);
                    buf.writeByte(p.sail);
                    buf.writeByte(p.lift);
                    buf.writeBoolean(p.leave);
                },
                buf -> new Steer(buf.readVarInt(), buf.readByte(), buf.readByte(), buf.readByte(),
                        buf.readBoolean()));

        @Override
        public Type<Steer> type() {
            return TYPE;
        }
    }

    /** The player grabbed a structure with a kinetic gun, or let go */
    public record Kinetic(boolean holding) implements CustomPacketPayload {
        public static final Type<Kinetic> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "kinetic"));
        public static final StreamCodec<FriendlyByteBuf, Kinetic> CODEC =
                StreamCodec.of((buf, p) -> buf.writeBoolean(p.holding), buf -> new Kinetic(buf.readBoolean()));

        @Override
        public Type<Kinetic> type() {
            return TYPE;
        }
    }

    /** Scrolling while holding a structure */
    public record Reach(int steps) implements CustomPacketPayload {
        public static final Type<Reach> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "reach"));
        public static final StreamCodec<FriendlyByteBuf, Reach> CODEC =
                StreamCodec.of((buf, p) -> buf.writeByte(p.steps), buf -> new Reach(buf.readByte()));

        @Override
        public Type<Reach> type() {
            return TYPE;
        }
    }

    /** Where a flying structure is */
    public record Motion(int entity, Vec3 position, Vec3 velocity) implements CustomPacketPayload {
        public static final Type<Motion> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "motion"));
        public static final StreamCodec<FriendlyByteBuf, Motion> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entity);
                    buf.writeDouble(p.position.x);
                    buf.writeDouble(p.position.y);
                    buf.writeDouble(p.position.z);
                    buf.writeDouble(p.velocity.x);
                    buf.writeDouble(p.velocity.y);
                    buf.writeDouble(p.velocity.z);
                },
                buf -> new Motion(buf.readVarInt(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                        new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble())));

        @Override
        public Type<Motion> type() {
            return TYPE;
        }
    }

    /** A block event of a structure block, such as a lid opening */
    public record Event(int entity, BlockPos cell, int id, int param) implements CustomPacketPayload {
        public static final Type<Event> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", "block_event"));
        public static final StreamCodec<FriendlyByteBuf, Event> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entity);
                    buf.writeBlockPos(p.cell);
                    buf.writeVarInt(p.id);
                    buf.writeVarInt(p.param);
                },
                buf -> new Event(buf.readVarInt(), buf.readBlockPos(), buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<Event> type() {
            return TYPE;
        }
    }
}
