package com.furiusmax.prismengine.network;

import com.furiusmax.prismengine.core.PrismDefinition.AnchorType;
import com.furiusmax.prismengine.core.SharedFiles;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/**
 * Messages keeping the effects of the server visible on every client
 */
public final class PrismPayloads {
    private PrismPayloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payloadType(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("prismengine", path));
    }

    /**
     * An effect the receiving player should now see
     *
     * @param id identifier of this running effect
     * @param prism effect file
     * @param mode what it is anchored to
     * @param pos world position, only used by world effects
     * @param entity network id of the entity, {@code -1} for world effects
     * @param yaw heading when it was cast
     * @param pitch elevation when it was cast
     * @param age ticks since it was started
     * @param tint color of this cast, {@code -1} to keep the file
     * @param scale size of this cast
     * @param hand hand forced by this cast, {@code 0} to follow the file, otherwise the ordinal of the side plus one
     * @param target network id of the entity it is aimed at, {@code -1} for none
     */
    public record Add(UUID id, ResourceLocation prism, AnchorType mode, Vec3 pos, int entity,
                      float yaw, float pitch, long age, int tint, float scale,
                      int hand, int target) implements CustomPacketPayload {
        public static final Type<Add> TYPE = payloadType("add");
        public static final StreamCodec<FriendlyByteBuf, Add> CODEC = StreamCodec.of(Add::write, Add::read);

        private static void write(FriendlyByteBuf buf, Add p) {
            buf.writeUUID(p.id);
            buf.writeResourceLocation(p.prism);
            buf.writeByte(p.mode.ordinal());
            buf.writeDouble(p.pos.x);
            buf.writeDouble(p.pos.y);
            buf.writeDouble(p.pos.z);
            buf.writeInt(p.entity);
            buf.writeFloat(p.yaw);
            buf.writeFloat(p.pitch);
            buf.writeLong(p.age);
            buf.writeInt(p.tint);
            buf.writeFloat(p.scale);
            buf.writeByte(p.hand);
            buf.writeInt(p.target);
        }

        private static Add read(FriendlyByteBuf buf) {
            return new Add(buf.readUUID(), buf.readResourceLocation(), AnchorType.values()[buf.readByte()],
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readInt(),
                    buf.readFloat(), buf.readFloat(), buf.readLong(), buf.readInt(), buf.readFloat(), buf.readByte(),
                    buf.readInt());
        }

        @Override
        public Type<Add> type() {
            return TYPE;
        }
    }

    /** An effect that ended or went out of sight */
    public record Remove(UUID id) implements CustomPacketPayload {
        public static final Type<Remove> TYPE = payloadType("remove");
        public static final StreamCodec<FriendlyByteBuf, Remove> CODEC =
                StreamCodec.of((buf, p) -> buf.writeUUID(p.id), buf -> new Remove(buf.readUUID()));

        @Override
        public Type<Remove> type() {
            return TYPE;
        }
    }

    /** The player moved to another level, everything previously sent is void */
    public record Reset() implements CustomPacketPayload {
        public static final Type<Reset> TYPE = payloadType("reset");
        public static final StreamCodec<FriendlyByteBuf, Reset> CODEC = StreamCodec.of((buf, p) -> {}, buf -> new Reset());

        @Override
        public Type<Reset> type() {
            return TYPE;
        }
    }

    /** Sent by the example key, the only effect a client may start on its own */
    public record CastIgni(float yaw, float pitch) implements CustomPacketPayload {
        public static final Type<CastIgni> TYPE = payloadType("cast_igni");
        public static final StreamCodec<FriendlyByteBuf, CastIgni> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeFloat(p.yaw);
            buf.writeFloat(p.pitch);
        }, buf -> new CastIgni(buf.readFloat(), buf.readFloat()));

        @Override
        public Type<CastIgni> type() {
            return TYPE;
        }
    }

    /** Sent when the key of the charged example is pressed or let go */
    public record ChargeExample(boolean start) implements CustomPacketPayload {
        public static final Type<ChargeExample> TYPE = payloadType("charge_example");
        public static final StreamCodec<FriendlyByteBuf, ChargeExample> CODEC = StreamCodec.of(
                (buf, p) -> buf.writeBoolean(p.start), buf -> new ChargeExample(buf.readBoolean()));

        @Override
        public Type<ChargeExample> type() {
            return TYPE;
        }
    }

    /** One piece of a file of the server, see {@link com.furiusmax.prismengine.core.SharedFiles} */
    public record FileData(String path, int index, int count, byte[] data) implements CustomPacketPayload {
        public static final Type<FileData> TYPE = payloadType("file");
        public static final StreamCodec<FriendlyByteBuf, FileData> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUtf(p.path);
            buf.writeVarInt(p.index);
            buf.writeVarInt(p.count);
            buf.writeByteArray(p.data);
        }, buf -> new FileData(buf.readUtf(200), buf.readVarInt(), buf.readVarInt(),
                buf.readByteArray(SharedFiles.CHUNK)));

        @Override
        public Type<FileData> type() {
            return TYPE;
        }
    }

    /** A file the server no longer has */
    public record FileRemove(String path) implements CustomPacketPayload {
        public static final Type<FileRemove> TYPE = payloadType("file_remove");
        public static final StreamCodec<FriendlyByteBuf, FileRemove> CODEC =
                StreamCodec.of((buf, p) -> buf.writeUtf(p.path), buf -> new FileRemove(buf.readUtf(200)));

        @Override
        public Type<FileRemove> type() {
            return TYPE;
        }
    }

    /** Sent before the whole folder, anything received earlier is void */
    public record FilesClear() implements CustomPacketPayload {
        public static final Type<FilesClear> TYPE = payloadType("files_clear");
        public static final StreamCodec<FriendlyByteBuf, FilesClear> CODEC =
                StreamCodec.of((buf, p) -> {}, buf -> new FilesClear());

        @Override
        public Type<FilesClear> type() {
            return TYPE;
        }
    }

    /**
     * A player starts or stops an animation
     *
     * @param entity network id of the player
     * @param animation animation file, empty to blend back to the normal pose
     */
    public record Anim(int entity, String animation) implements CustomPacketPayload {
        public static final Type<Anim> TYPE = payloadType("anim");
        public static final StreamCodec<FriendlyByteBuf, Anim> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeVarInt(p.entity);
            buf.writeUtf(p.animation);
        }, buf -> new Anim(buf.readVarInt(), buf.readUtf(256)));

        @Override
        public Type<Anim> type() {
            return TYPE;
        }
    }

    /**
     * Something a command asks of the screen or the settings of a player
     *
     * @param action what to do
     * @param first first argument, empty when unused
     * @param second second argument, empty when unused
     * @param value numeric argument
     */
    public record Action(String action, String first, String second, float value) implements CustomPacketPayload {
        public static final Type<Action> TYPE = payloadType("action");
        public static final StreamCodec<FriendlyByteBuf, Action> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUtf(p.action);
            buf.writeUtf(p.first);
            buf.writeUtf(p.second);
            buf.writeFloat(p.value);
        }, buf -> new Action(buf.readUtf(32), buf.readUtf(256), buf.readUtf(256), buf.readFloat()));

        @Override
        public Type<Action> type() {
            return TYPE;
        }
    }

    private static void write(FriendlyByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static Vec3 vector(FriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    /**
     * A projectile in flight, see {@link com.furiusmax.prismengine.server.PrismProjectile}
     *
     * @param velocity blocks per second
     * @param gravity blocks per second squared
     */
    public record Shot(UUID id, ResourceLocation prism, Vec3 pos, Vec3 velocity, float gravity, int tint,
                       float scale) implements CustomPacketPayload {
        public static final Type<Shot> TYPE = payloadType("shot");
        public static final StreamCodec<FriendlyByteBuf, Shot> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUUID(p.id);
            buf.writeResourceLocation(p.prism);
            PrismPayloads.write(buf, p.pos);
            PrismPayloads.write(buf, p.velocity);
            buf.writeFloat(p.gravity);
            buf.writeInt(p.tint);
            buf.writeFloat(p.scale);
        }, buf -> new Shot(buf.readUUID(), buf.readResourceLocation(), vector(buf), vector(buf), buf.readFloat(),
                buf.readInt(), buf.readFloat()));

        @Override
        public Type<Shot> type() {
            return TYPE;
        }
    }

    /** Where a projectile really is */
    public record ShotMove(UUID id, Vec3 pos, Vec3 velocity) implements CustomPacketPayload {
        public static final Type<ShotMove> TYPE = payloadType("shot_move");
        public static final StreamCodec<FriendlyByteBuf, ShotMove> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUUID(p.id);
            PrismPayloads.write(buf, p.pos);
            PrismPayloads.write(buf, p.velocity);
        }, buf -> new ShotMove(buf.readUUID(), vector(buf), vector(buf)));

        @Override
        public Type<ShotMove> type() {
            return TYPE;
        }
    }

    /** A projectile that hit something or vanished */
    public record ShotEnd(UUID id, Vec3 pos) implements CustomPacketPayload {
        public static final Type<ShotEnd> TYPE = payloadType("shot_end");
        public static final StreamCodec<FriendlyByteBuf, ShotEnd> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeUUID(p.id);
            PrismPayloads.write(buf, p.pos);
        }, buf -> new ShotEnd(buf.readUUID(), vector(buf)));

        @Override
        public Type<ShotEnd> type() {
            return TYPE;
        }
    }
}
