package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.core.PrismDefinition.AnchorType;
import com.furiusmax.prismengine.network.PrismPayloads;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Effects owned by the server. Each one is kept until the server removes it, so it can be
 * started again when its entity shows up or its item is held again
 */
public final class RemotePrisms {
    private static final class Remote {
        final PrismPayloads.Add data;
        final long received;
        PrismInstance instance;
        boolean done;

        Remote(PrismPayloads.Add data, long received) {
            this.data = data;
            this.received = received;
        }
    }

    private static final Map<UUID, Remote> REMOTES = new HashMap<>();
    private static long ticks;

    private RemotePrisms() {}

    public static void add(PrismPayloads.Add data) {
        remove(data.id());
        REMOTES.put(data.id(), new Remote(data, ticks));
    }

    public static void remove(UUID id) {
        Remote old = REMOTES.remove(id);
        if (old != null && old.instance != null) old.instance.stop();
    }

    public static void reset() {
        for (Remote remote : REMOTES.values()) {
            if (remote.instance != null) remote.instance.stop();
        }
        REMOTES.clear();
        PrismShots.clear();
    }

    /** The running instances were discarded along with the old level */
    static void levelChanged() {
        REMOTES.values().forEach(remote -> remote.instance = null);
    }

    static void tick(Minecraft mc) {
        ticks++;
        for (Remote remote : REMOTES.values()) {
            if (remote.done) continue;
            PrismPayloads.Add data = remote.data;
            PrismDefinition definition = PrismLibrary.INSTANCE.get(data.prism());
            if (definition == null) continue;
            PrismInstance running = remote.instance;
            if (running != null) {
                if (running.entity != null && running.entity.isRemoved()) {
                    running.stop();
                    remote.instance = null;
                } else if (!PrismManager.ACTIVE.contains(running)) {
                    remote.instance = null;
                    remote.done = !definition.loop();
                }
                continue;
            }
            Entity entity = null;
            if (data.mode() != AnchorType.WORLD) {
                entity = mc.level.getEntity(data.entity());
                if (entity == null || entity.isRemoved()) continue;
                if (data.mode() == AnchorType.HAND && entity instanceof LivingEntity living
                        && !HeldItems.matches(living, definition)) continue;
            }
            long waited = ticks - remote.received;
            // A short wait must not skip the opening bursts of a one shot effect
            long age = data.age() + (definition.loop() || waited > 10 ? waited : 0);
            remote.instance = PrismManager.restore(data, entity, age / 20f);
        }
    }
}
