package com.furiusmax.prismengine.server;

import com.furiusmax.prismengine.network.PrismPayloads;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Materials put on blocks, items and entity types by commands, saved with the world, and the shader
 * parameters set while the server runs. Both reach every player, also those who join later
 */
final class ServerShaders {
    /** Keys look like {@code item:minecraft:diamond_sword} */
    private static final class Data extends SavedData {
        final Map<String, String> bindings = new LinkedHashMap<>();

        static Data get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(
                    new SavedData.Factory<>(Data::new, Data::load, null), "prismengine_shaders");
        }

        private static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            Data data = new Data();
            CompoundTag saved = tag.getCompound("Bindings");
            for (String key : saved.getAllKeys()) data.bindings.put(key, saved.getString(key));
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            CompoundTag saved = new CompoundTag();
            bindings.forEach(saved::putString);
            tag.put("Bindings", saved);
            return tag;
        }
    }

    private static final Map<String, Float> PARAMS = new LinkedHashMap<>();

    private ServerShaders() {}

    /**
     * @param target {@code block}, {@code item} or {@code entity}
     * @param shader material, {@code null} to remove it
     */
    static void bind(MinecraftServer server, String target, ResourceLocation id, ResourceLocation shader) {
        Data data = Data.get(server);
        String key = target + ":" + id;
        if (shader == null) data.bindings.remove(key);
        else data.bindings.put(key, shader.toString());
        data.setDirty();
        broadcast(server, binding(key, shader == null ? "" : shader.toString()));
    }

    static void clear(MinecraftServer server) {
        Data data = Data.get(server);
        data.bindings.clear();
        data.setDirty();
        broadcast(server, new PrismPayloads.Action("unbind_all", "", "", 0));
    }

    static void param(MinecraftServer server, String name, float value) {
        PARAMS.put(name, value);
        broadcast(server, new PrismPayloads.Action("param", name, "", value));
    }

    static void join(ServerPlayer player) {
        if (!player.connection.hasChannel(PrismPayloads.Action.TYPE)) return;
        Data.get(player.server).bindings.forEach((key, shader) ->
                PacketDistributor.sendToPlayer(player, binding(key, shader)));
        PARAMS.forEach((name, value) ->
                PacketDistributor.sendToPlayer(player, new PrismPayloads.Action("param", name, "", value)));
    }

    static void stopped() {
        PARAMS.clear();
    }

    private static PrismPayloads.Action binding(String key, String shader) {
        return new PrismPayloads.Action("bind", key, shader, 0);
    }

    private static void broadcast(MinecraftServer server, PrismPayloads.Action action) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.connection.hasChannel(PrismPayloads.Action.TYPE)) PacketDistributor.sendToPlayer(player, action);
        }
    }
}
