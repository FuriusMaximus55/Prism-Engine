package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.core.PrismDefinition.AnchorType;
import com.furiusmax.prismengine.network.PrismPayloads;
import com.furiusmax.prismengine.core.PrismCast;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Public client side API, owner of every running effect
 */
public final class PrismManager {
    public static final int MAX_SPRITES = 20_000;
    public static final int MAX_INSTANCES = 512;

    static final List<PrismInstance> ACTIVE = new ArrayList<>();
    private static Object level;
    private static final Map<Key, PrismInstance> BOUND = new HashMap<>();

    private record Key(int entity, ResourceLocation id) {}

    private record Event(ResourceLocation id, Vec3 pos, float yaw, float pitch, PrismCast cast, int depth) {}

    /** Effects asked for by sprites while the instances are being ticked */
    private static final List<Event> EVENTS = new ArrayList<>();
    /** Collision rays left in this tick, shared by every effect */
    static int traces;

    /**
     * Plays an effect at a world position, moving if the file declares {@code anchor.motion}
     *
     * @param id effect identifier
     * @param position world position
     * @return the running instance, {@code null} if the effect is unknown or the limit is reached
     */
    public static PrismInstance playAt(ResourceLocation id, Vec3 position) {
        return playAt(id, position, PrismCast.NONE);
    }

    /** Like {@link #playAt(ResourceLocation, Vec3)} with another color or size */
    public static PrismInstance playAt(ResourceLocation id, Vec3 position, PrismCast cast) {
        return add(new PrismInstance(id, AnchorType.WORLD, position, null), id, cast);
    }

    /**
     * Attaches an effect to an entity
     *
     * @param id effect identifier
     * @param entity entity to follow
     * @return the running instance, {@code null} if it could not be created
     */
    public static PrismInstance attach(ResourceLocation id, Entity entity) {
        return attach(id, entity, PrismCast.NONE);
    }

    /** Like {@link #attach(ResourceLocation, Entity)} with another color or size */
    public static PrismInstance attach(ResourceLocation id, Entity entity, PrismCast cast) {
        return add(new PrismInstance(id, AnchorType.ENTITY, null, entity), id, cast);
    }

    /**
     * Attaches an effect to the hand of an entity
     *
     * @param id effect identifier
     * @param entity owner of the hand
     * @return the running instance, {@code null} if it could not be created
     */
    public static PrismInstance attachToHand(ResourceLocation id, Entity entity) {
        return attachToHand(id, entity, PrismCast.NONE);
    }

    /** Like {@link #attachToHand(ResourceLocation, Entity)} with another color or size */
    public static PrismInstance attachToHand(ResourceLocation id, Entity entity, PrismCast cast) {
        return add(new PrismInstance(id, AnchorType.HAND, null, entity), id, cast);
    }

    static PrismInstance restore(PrismPayloads.Add data, Entity entity, float seconds) {
        PrismDefinition definition = PrismLibrary.INSTANCE.get(data.prism());
        if (definition == null) return null;
        PrismInstance instance = new PrismInstance(data.prism(), data.mode(), data.pos(), entity);
        instance.targetId(data.target());
        instance.resume(data.yaw(), data.pitch(), seconds,
                definition.loop() ? seconds % definition.duration() : seconds);
        return add(instance, data.prism(), PrismCast.of(data.tint(), data.scale(), data.hand()));
    }

    static void queue(ResourceLocation id, Vec3 pos, float yaw, float pitch, PrismCast cast, int depth) {
        EVENTS.add(new Event(id, pos, yaw, pitch, cast, depth));
    }

    private static PrismInstance add(PrismInstance instance, ResourceLocation id, PrismCast cast) {
        instance.cast = cast;
        PrismDefinition definition = PrismLibrary.INSTANCE.get(id);
        if (definition == null || ACTIVE.size() >= MAX_INSTANCES) return null;
        level = Minecraft.getInstance().level;
        ACTIVE.add(instance);
        return instance;
    }

    public static void clear() {
        ACTIVE.clear();
        BOUND.clear();
        EVENTS.clear();
        PrismShots.clear();
        BodyCapture.clear();
        CreatureModel.clear();
        com.furiusmax.prismengine.core.TimeZones.clear();
        PrismFeedback.clear();
        PrismHits.clear();
        PrismWind.clear();
        BurntBlocks.clear();
    }

    public static int spriteCount() {
        int n = 0;
        for (PrismInstance i : ACTIVE) n += i.sprites();
        return n;
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            clear();
            RemotePrisms.levelChanged();
            level = mc.level;
        }
        if (mc.level == null || mc.isPaused()) return;
        bindHeld(mc);
        RemotePrisms.tick(mc);
        PrismShots.tick(mc);
        int used = spriteCount();
        int limit = Math.min(MAX_SPRITES, PrismConfig.QUALITY.get().maxSprites);
        PrismHits.tick();
        PrismWind.tick();
        BurntBlocks.tick();
        PrismFeedback.tick();
        traces = 800;
        List<PrismInstance> swept = new ArrayList<>();
        for (Iterator<PrismInstance> it = ACTIVE.iterator(); it.hasNext(); ) {
            PrismInstance instance = it.next();
            int before = instance.sprites();
            boolean alive = instance.tick(Math.max(0, limit - used));
            used += instance.sprites() - before;
            if (!alive) it.remove();
            else if (instance.definition != null && instance.definition.hit() != null) swept.add(instance);
        }
        // Added after the loop, the list cannot change while it is being walked
        for (Event event : EVENTS) {
            PrismInstance spawned = new PrismInstance(event.id(), AnchorType.WORLD, event.pos(), null);
            spawned.inherit(event.yaw(), event.pitch(), event.cast(), event.depth());
            add(spawned, event.id(), event.cast());
        }
        EVENTS.clear();
        // Separate pass, reaching an entity adds instances to the list
        swept.forEach(PrismHits::sweep);
    }

    /**
     * Attaches and detaches the effects declaring an automatic {@code bind}, for every visible player
     */
    private static void bindHeld(Minecraft mc) {
        Set<Key> wanted = new HashSet<>();
        for (ResourceLocation id : PrismLibrary.INSTANCE.ids()) {
            PrismDefinition definition = PrismLibrary.INSTANCE.get(id);
            if (definition.bind() == null || !definition.bind().auto()) continue;
            for (var player : mc.level.players()) {
                if (!player.isAlive() || player.isSpectator() || player.isInvisible()
                        || !HeldItems.matches(player, definition)) continue;
                Key key = new Key(player.getId(), id);
                wanted.add(key);
                PrismInstance running = BOUND.get(key);
                // A respawned player is a new entity reusing the key
                if (running != null && running.entity == player) continue;
                PrismInstance created = attachToHand(id, player);
                if (created != null) BOUND.put(key, created);
            }
        }
        BOUND.entrySet().removeIf(entry -> {
            if (wanted.contains(entry.getKey())) return false;
            entry.getValue().stop();
            return true;
        });
    }
}
