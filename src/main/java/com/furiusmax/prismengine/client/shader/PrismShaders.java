package com.furiusmax.prismengine.client.shader;

import com.furiusmax.prismengine.core.shader.ShaderParams;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;

/**
 * Entry point for mods: puts shader graphs on things and drives their parameters
 * <p>
 * Bindings by type are saved to {@code <game>/prisms/bindings.json}, bindings of one entity last until logout
 */
public final class PrismShaders {
    public enum Target { BLOCK, ITEM, ENTITY }

    private static final Map<Target, Map<ResourceLocation, ResourceLocation>> BY_TYPE = new EnumMap<>(Target.class);
    /** Bindings set by commands on the server, shared by every player and ahead of the local ones */
    private static final Map<Target, Map<ResourceLocation, ResourceLocation>> SERVER = new EnumMap<>(Target.class);
    private static final Map<Integer, ResourceLocation> BY_ENTITY = new HashMap<>();
    private static boolean loaded;
    private static int version;

    private PrismShaders() {}

    /**
     * @param target kind of thing
     * @param id registry id of the block, item or entity type
     * @param shader material to put on it, {@code null} to remove it
     */
    public static void bind(Target target, ResourceLocation id, ResourceLocation shader) {
        load();
        if (shader == null) BY_TYPE.get(target).remove(id);
        else BY_TYPE.get(target).put(id, shader);
        version++;
        save();
    }

    /** Used by the network, {@code null} removes the binding of the server */
    public static void serverBind(Target target, ResourceLocation id, ResourceLocation shader) {
        Map<ResourceLocation, ResourceLocation> map = SERVER.computeIfAbsent(target, t -> new HashMap<>());
        if (shader == null) map.remove(id);
        else map.put(id, shader);
        version++;
    }

    /** Takes a material off everything it was put on */
    public static void unbindShader(ResourceLocation shader) {
        load();
        BY_TYPE.values().forEach(map -> map.values().removeIf(shader::equals));
        BY_ENTITY.values().removeIf(shader::equals);
        version++;
        save();
    }

    /** Puts a material on one entity only, {@code null} removes it */
    public static void bind(Entity entity, ResourceLocation shader) {
        if (shader == null) BY_ENTITY.remove(entity.getId());
        else BY_ENTITY.put(entity.getId(), shader);
    }

    /** Applies a screen shader over the view, {@code null} removes it */
    public static void screen(ResourceLocation shader) {
        if (shader == null) ScreenEffects.clear();
        else ScreenEffects.set(shader);
    }

    /** Sets the value read by the parameter blocks with this name */
    public static void param(String name, float value) {
        ShaderParams.set(name, value);
    }

    public static void color(String name, float red, float green, float blue, float alpha) {
        ShaderParams.set(name, red, green, blue, alpha);
    }

    public static ResourceLocation of(Target target, ResourceLocation id) {
        load();
        ResourceLocation shared = SERVER.getOrDefault(target, Map.of()).get(id);
        return shared != null ? shared : BY_TYPE.get(target).get(id);
    }

    /** @return the material of one entity, {@code null} if it has none of its own */
    public static ResourceLocation of(Entity entity) {
        return BY_ENTITY.isEmpty() ? null : BY_ENTITY.get(entity.getId());
    }

    public static boolean any(Target target) {
        load();
        return !BY_TYPE.get(target).isEmpty() || !SERVER.getOrDefault(target, Map.of()).isEmpty();
    }

    public static boolean anyEntity() {
        return !BY_ENTITY.isEmpty() || any(Target.ENTITY);
    }

    /** @return a number that changes with every binding by type */
    static int version() {
        return version;
    }

    public static void removeAll() {
        load();
        BY_TYPE.values().forEach(Map::clear);
        SERVER.clear();
        BY_ENTITY.clear();
        version++;
        save();
    }

    /** Forgets what belongs to the world being left */
    public static void leaveWorld() {
        SERVER.clear();
        BY_ENTITY.clear();
        ShaderParams.clear();
        WorldCapture.reset();
        version++;
    }

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("prisms").resolve("bindings.json");
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        for (Target target : Target.values()) BY_TYPE.put(target, new HashMap<>());
        if (!Files.isRegularFile(file())) return;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file())).getAsJsonObject();
            for (var entry : root.entrySet()) {
                // Keys look like "item:minecraft:diamond_sword"
                String[] parts = entry.getKey().split(":", 2);
                ResourceLocation id = parts.length == 2 ? ResourceLocation.tryParse(parts[1]) : null;
                ResourceLocation shader = ResourceLocation.tryParse(entry.getValue().getAsString());
                if (id == null || shader == null) continue;
                BY_TYPE.get(Target.valueOf(parts[0].toUpperCase(Locale.ROOT))).put(id, shader);
            }
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().error("Cannot read {}: {}", file(), e.getMessage());
        }
    }

    private static void save() {
        JsonObject root = new JsonObject();
        BY_TYPE.forEach((target, map) -> map.forEach((id, shader) ->
                root.addProperty(target.name().toLowerCase(Locale.ROOT) + ":" + id, shader.toString())));
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(root));
        } catch (IOException e) {
            LogUtils.getLogger().error("Cannot save {}: {}", file(), e.getMessage());
        }
    }
}
