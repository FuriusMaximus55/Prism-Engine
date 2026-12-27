package com.furiusmax.prismengine.server;

import com.furiusmax.prismengine.network.PrismPayloads;
import java.util.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server side API for player animations ({@code .prismanim} files) without a full ability
 */
public final class PrismAnimations {
    /** Distance at which other players receive an animation */
    private static final double RANGE = 128;
    /** Looping animations, sent again to whoever starts seeing the player */
    private static final Map<UUID, ResourceLocation> LOOPING = new HashMap<>();

    private PrismAnimations() {}

    /**
     * @param player who moves
     * @param id animation file
     * @return {@code false} if the server has no valid file for it
     */
    public static boolean play(ServerPlayer player, ResourceLocation id) {
        var animation = ServerPrisms.animation(id);
        if (animation == null) return false;
        if (animation.loop()) LOOPING.put(player.getUUID(), id);
        else LOOPING.remove(player.getUUID());
        broadcast(player, id.toString());
        return true;
    }

    /** Blends the current animation of the player back to the normal pose */
    public static void stop(ServerPlayer player) {
        LOOPING.remove(player.getUUID());
        broadcast(player, "");
    }

    static void startTracking(ServerPlayer viewer, ServerPlayer target) {
        ResourceLocation id = LOOPING.get(target.getUUID());
        if (id != null) send(viewer, target, id.toString());
    }

    static void forget(ServerPlayer player) {
        LOOPING.remove(player.getUUID());
    }

    static void clear() {
        LOOPING.clear();
    }

    private static void broadcast(ServerPlayer player, String id) {
        for (ServerPlayer viewer : player.serverLevel().players()) {
            if (viewer == player || viewer.position().closerThan(player.position(), RANGE)) send(viewer, player, id);
        }
    }

    private static void send(ServerPlayer viewer, ServerPlayer target, String id) {
        if (viewer.connection.hasChannel(PrismPayloads.Anim.TYPE)) {
            PacketDistributor.sendToPlayer(viewer, new PrismPayloads.Anim(target.getId(), id));
        }
    }
}
