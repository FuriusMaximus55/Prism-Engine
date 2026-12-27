package com.furiusmax.prismengine.server;

import com.furiusmax.prismengine.core.PrismCast;
import com.furiusmax.prismengine.core.PrismDefinition.AnchorType;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/**
 * Every running effect of a world, stored in {@code data/prismengine_effects.dat}
 */
final class PrismEffectData extends SavedData {
    /**
     * @param entity {@code null} for effects placed in the world
     * @param start game time of the overworld when it started
     * @param end game time at which it expires, {@code -1} for effects that loop until removed
     * @param cast color and size of this cast
     * @param target entity it is aimed at, {@code null} for none
     */
    record Effect(UUID id, ResourceLocation prism, AnchorType mode, ResourceKey<Level> dimension, Vec3 pos,
                  UUID entity, float yaw, float pitch, long start, long end, PrismCast cast, UUID target) {}

    final Map<UUID, Effect> effects = new LinkedHashMap<>();

    static PrismEffectData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PrismEffectData::new, PrismEffectData::load, null), "prismengine_effects");
    }

    private static PrismEffectData load(CompoundTag tag, HolderLookup.Provider registries) {
        PrismEffectData data = new PrismEffectData();
        ListTag list = tag.getList("Effects", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            ResourceLocation prism = ResourceLocation.tryParse(t.getString("Prism"));
            ResourceLocation dimension = ResourceLocation.tryParse(t.getString("Dimension"));
            int mode = t.getByte("Mode");
            if (prism == null || dimension == null || mode < 0 || mode >= AnchorType.values().length) continue;
            Effect effect = new Effect(t.getUUID("Id"), prism, AnchorType.values()[mode],
                    ResourceKey.create(Registries.DIMENSION, dimension),
                    new Vec3(t.getDouble("X"), t.getDouble("Y"), t.getDouble("Z")),
                    t.hasUUID("Entity") ? t.getUUID("Entity") : null,
                    t.getFloat("Yaw"), t.getFloat("Pitch"), t.getLong("Start"), t.getLong("End"),
                    // Worlds saved by older versions have no cast
                    t.contains("Scale") ? PrismCast.of(t.getInt("Tint"), t.getFloat("Scale"), t.getByte("Hand"))
                            : PrismCast.NONE,
                    t.hasUUID("Target") ? t.getUUID("Target") : null);
            data.effects.put(effect.id(), effect);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Effect effect : effects.values()) {
            CompoundTag t = new CompoundTag();
            t.putUUID("Id", effect.id());
            t.putString("Prism", effect.prism().toString());
            t.putByte("Mode", (byte) effect.mode().ordinal());
            t.putString("Dimension", effect.dimension().location().toString());
            t.putDouble("X", effect.pos().x);
            t.putDouble("Y", effect.pos().y);
            t.putDouble("Z", effect.pos().z);
            if (effect.entity() != null) t.putUUID("Entity", effect.entity());
            t.putFloat("Yaw", effect.yaw());
            t.putFloat("Pitch", effect.pitch());
            t.putLong("Start", effect.start());
            t.putLong("End", effect.end());
            t.putInt("Tint", effect.cast().tint());
            t.putFloat("Scale", effect.cast().scale());
            t.putByte("Hand", (byte) effect.cast().handCode());
            if (effect.target() != null) t.putUUID("Target", effect.target());
            list.add(t);
        }
        tag.put("Effects", list);
        return tag;
    }
}
