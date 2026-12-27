package com.furiusmax.prismengine.server;

import com.furiusmax.prismengine.core.PrismCast;
import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.core.PrismDefinition.AnchorType;
import com.furiusmax.prismengine.network.PrismPayloads;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server side API for mods. Effects started here are seen by every nearby player with the mod
 * and are saved with the world: looping ones until removed, the rest until they finish
 * <p>
 * Call these from the server thread
 */
public final class PrismEffects {
    public static final int MAX_EFFECTS = 4096;
    /** Distance at which players start seeing an effect, and the larger one at which they stop */
    private static final double SHOW = 128, HIDE = 160;

    /** Effects each player has been told about */
    private static final Map<UUID, Set<UUID>> SENT = new HashMap<>();
    private static int ticks;

    /** Ticks between one link of a chain and the next */
    private static final int JUMP_TICKS = 2;

    private record Pending(int tick, Runnable run) {}

    private static final List<Pending> PENDING = new ArrayList<>();

    private PrismEffects() {}

    /**
     * Places an effect in the world
     *
     * @param level level it belongs to
     * @param prism effect file
     * @param pos position
     * @return a handle for {@link #stop}, {@code null} if the effect is unknown or the limit is reached
     */
    public static UUID spawn(ServerLevel level, ResourceLocation prism, Vec3 pos) {
        return spawn(level, prism, pos, 0, 0);
    }

    /**
     * Places an effect in the world facing a direction, for layers using {@code orient}
     *
     * @param yaw heading in degrees
     * @param pitch elevation in degrees, positive looks down
     * @return a handle for {@link #stop}, {@code null} if it could not be created
     */
    public static UUID spawn(ServerLevel level, ResourceLocation prism, Vec3 pos, float yaw, float pitch) {
        return spawn(level, prism, pos, yaw, pitch, PrismCast.NONE);
    }

    /**
     * Places an effect with another color or size
     *
     * @param cast changes over the file, for example {@code new PrismCast(0x40A0FF, 2)}
     * @return a handle for {@link #stop}, {@code null} if it could not be created
     */
    public static UUID spawn(ServerLevel level, ResourceLocation prism, Vec3 pos, float yaw, float pitch,
                             PrismCast cast) {
        return add(level, prism, AnchorType.WORLD, pos, null, yaw, pitch, cast, null);
    }

    /**
     * Places an effect where an entity stands and aims it at that entity, without following anyone
     *
     * @param yaw heading in degrees
     * @param pitch elevation in degrees, positive looks down
     * @return a handle for {@link #stop}, {@code null} if it could not be created
     */
    public static UUID aim(Entity target, ResourceLocation prism, float yaw, float pitch, PrismCast cast) {
        if (!(target.level() instanceof ServerLevel level)) return null;
        return add(level, prism, AnchorType.WORLD, target.position(), null, yaw, pitch, cast, target.getUUID());
    }

    /**
     * Makes an effect follow an entity, from its hand if the file declares a hand anchor
     *
     * @return a handle for {@link #stop}, {@code null} if it could not be created
     */
    public static UUID attach(Entity entity, ResourceLocation prism) {
        return attach(entity, prism, entity.getViewYRot(1), entity.getViewXRot(1));
    }

    /**
     * Like {@link #attach(Entity, ResourceLocation)} with an explicit cast direction
     */
    public static UUID attach(Entity entity, ResourceLocation prism, float yaw, float pitch) {
        return attach(entity, prism, yaw, pitch, PrismCast.NONE);
    }

    /** Like {@link #attach(Entity, ResourceLocation)} with another color or size */
    public static UUID attach(Entity entity, ResourceLocation prism, PrismCast cast) {
        return attach(entity, prism, entity.getViewYRot(1), entity.getViewXRot(1), cast);
    }

    /** Like {@link #attach(Entity, ResourceLocation, float, float)} with another color or size */
    public static UUID attach(Entity entity, ResourceLocation prism, float yaw, float pitch, PrismCast cast) {
        PrismDefinition definition = ServerPrisms.get(prism);
        boolean hand = definition != null && definition.anchor().type() == AnchorType.HAND;
        return attach(entity, prism, hand, yaw, pitch, cast);
    }

    static UUID attach(Entity entity, ResourceLocation prism, boolean hand, float yaw, float pitch, PrismCast cast) {
        if (!(entity.level() instanceof ServerLevel level)) return null;
        AnchorType mode = hand && entity instanceof LivingEntity ? AnchorType.HAND : AnchorType.ENTITY;
        return add(level, prism, mode, entity.position(), entity.getUUID(), yaw, pitch, cast, null);
    }

    /**
     * Joins two entities: beams that aim where the caster looks end at the target instead, layers
     * {@code at: "target"} are drawn on it and layers with {@code orient} point towards it
     *
     * @param source entity the effect comes out of, from its hand if the file declares a hand anchor
     * @param target entity it is aimed at, followed while it moves
     * @return a handle for {@link #stop}, {@code null} if it could not be created
     */
    public static UUID link(Entity source, Entity target, ResourceLocation prism, PrismCast cast) {
        PrismDefinition definition = ServerPrisms.get(prism);
        boolean hand = definition != null && definition.anchor().type() == AnchorType.HAND;
        return link(source, target, prism, hand, cast);
    }

    private static UUID link(Entity source, Entity target, ResourceLocation prism, boolean hand, PrismCast cast) {
        if (!(source.level() instanceof ServerLevel level) || target.level() != level) return null;
        AnchorType mode = hand && source instanceof LivingEntity ? AnchorType.HAND : AnchorType.ENTITY;
        Vec3 to = target.getBoundingBox().getCenter().subtract(source.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        float pitch = (float) Math.toDegrees(-Math.atan2(to.y, to.horizontalDistance()));
        return add(level, prism, mode, source.position(), source.getUUID(), yaw, pitch, cast, target.getUUID());
    }

    /**
     * Links the source to the first target and each target to the next one, a moment apart
     *
     * @param path enemies in the order they are reached, see {@link PrismTargets#chain}
     */
    public static void chain(Entity source, List<? extends Entity> path, ResourceLocation prism, PrismCast cast) {
        Entity from = source;
        for (int i = 0; i < path.size(); i++) {
            Entity start = from, end = path.get(i);
            if (i == 0) link(start, end, prism, cast);
            else PENDING.add(new Pending(ticks + i * JUMP_TICKS, () -> {
                if (!start.isRemoved() && !end.isRemoved()) link(start, end, prism, false, cast);
            }));
            from = end;
        }
    }

    /** @return whether the effect with that handle is still running */
    public static boolean running(MinecraftServer server, UUID handle) {
        return PrismEffectData.get(server).effects.containsKey(handle);
    }

    /** @return whether there was an effect with that handle */
    public static boolean stop(MinecraftServer server, UUID handle) {
        return removeIf(server, effect -> effect.id().equals(handle)) > 0;
    }

    /** @return the amount of effects removed from the entity */
    public static int stopAll(Entity entity) {
        MinecraftServer server = entity.getServer();
        return server == null ? 0 : removeIf(server, effect -> entity.getUUID().equals(effect.entity())
                // A leash to something that is gone would hang in the air for ever
                || effect.end() < 0 && entity.getUUID().equals(effect.target()));
    }

    /**
     * Removes one kind of effect from an entity, for abilities that toggle an aura
     *
     * @return the amount of effects removed
     */
    public static int stop(Entity entity, ResourceLocation prism) {
        MinecraftServer server = entity.getServer();
        return server == null ? 0 : removeIf(server,
                effect -> entity.getUUID().equals(effect.entity()) && effect.prism().equals(prism));
    }

    static int removeNearby(ServerLevel level, Vec3 center, double radius) {
        return removeIf(level.getServer(), effect -> effect.entity() == null
                && effect.dimension() == level.dimension() && effect.pos().closerThan(center, radius));
    }

    static int removeAll(MinecraftServer server) {
        return removeIf(server, effect -> true);
    }

    static Collection<PrismEffectData.Effect> all(MinecraftServer server) {
        return PrismEffectData.get(server).effects.values();
    }

    private static int removeIf(MinecraftServer server, Predicate<PrismEffectData.Effect> test) {
        PrismEffectData data = PrismEffectData.get(server);
        int before = data.effects.size();
        data.effects.values().removeIf(test);
        int removed = before - data.effects.size();
        if (removed > 0) {
            data.setDirty();
            sync(server);
        }
        return removed;
    }

    private static UUID add(ServerLevel level, ResourceLocation prism, AnchorType mode, Vec3 pos, UUID entity,
                            float yaw, float pitch, PrismCast cast, UUID target) {
        PrismDefinition definition = ServerPrisms.get(prism);
        MinecraftServer server = level.getServer();
        PrismEffectData data = PrismEffectData.get(server);
        if (definition == null || data.effects.size() >= MAX_EFFECTS) return null;
        long now = server.overworld().getGameTime();
        long end = -1;
        if (!definition.loop()) {
            // Particles born at the very end still need to live
            float tail = 0;
            for (var layer : definition.layers()) tail = Math.max(tail, layer.life());
            end = now + (long) Math.ceil((definition.duration() + tail) * 20);
        }
        UUID id = UUID.randomUUID();
        data.effects.put(id, new PrismEffectData.Effect(id, prism, mode, level.dimension(), pos, entity,
                yaw, pitch, now, end, cast, target));
        data.setDirty();
        sync(server);
        return id;
    }

    static void tick(MinecraftServer server) {
        ticks++;
        for (Iterator<Pending> it = PENDING.iterator(); it.hasNext(); ) {
            Pending pending = it.next();
            if (pending.tick() > ticks) continue;
            it.remove();
            pending.run().run();
        }
        if (ticks % 5 != 0) return;
        long now = server.overworld().getGameTime();
        PrismEffectData data = PrismEffectData.get(server);
        if (data.effects.values().removeIf(effect -> effect.end() >= 0 && now >= effect.end())) data.setDirty();
        sync(server);
    }

    /** Tells each player what appeared and disappeared around them */
    private static void sync(MinecraftServer server) {
        PrismEffectData data = PrismEffectData.get(server);
        long now = server.overworld().getGameTime();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.connection.hasChannel(PrismPayloads.Add.TYPE)) continue;
            Set<UUID> sent = SENT.computeIfAbsent(player.getUUID(), key -> new HashSet<>());
            Set<UUID> visible = new HashSet<>();
            for (PrismEffectData.Effect effect : data.effects.values()) {
                double range = sent.contains(effect.id()) ? HIDE : SHOW;
                Entity entity = null;
                if (effect.entity() == null) {
                    if (effect.dimension() != player.level().dimension()
                            || !effect.pos().closerThan(player.position(), range)) continue;
                } else {
                    entity = player.serverLevel().getEntity(effect.entity());
                    if (entity == null || !entity.isAlive()
                            || !entity.position().closerThan(player.position(), range)) continue;
                }
                visible.add(effect.id());
                if (sent.add(effect.id())) {
                    PacketDistributor.sendToPlayer(player, new PrismPayloads.Add(effect.id(), effect.prism(),
                            effect.mode(), effect.pos(), entity == null ? -1 : entity.getId(),
                            effect.yaw(), effect.pitch(), now - effect.start(),
                            effect.cast().tint(), effect.cast().scale(), effect.cast().handCode(),
                            targetId(player, effect.target())));
                }
            }
            sent.removeIf(id -> {
                if (visible.contains(id)) return false;
                PacketDistributor.sendToPlayer(player, new PrismPayloads.Remove(id));
                return true;
            });
        }
    }

    private static int targetId(ServerPlayer player, UUID target) {
        Entity entity = target == null ? null : player.serverLevel().getEntity(target);
        return entity == null ? -1 : entity.getId();
    }

    /** The client of this player lost its level, everything has to be sent again */
    static void forget(ServerPlayer player) {
        SENT.remove(player.getUUID());
        if (player.connection.hasChannel(PrismPayloads.Reset.TYPE)) {
            PacketDistributor.sendToPlayer(player, new PrismPayloads.Reset());
        }
    }

    static void serverStopped() {
        SENT.clear();
        PENDING.clear();
    }
}
