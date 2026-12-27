package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.core.ModelMesh;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * Models used by particles. The built in ones are {@code prismengine:<name>}, the rest are OBJ files taken
 * from the server, {@code <game>/prisms/<modid>/models/<name>.obj} or {@code assets/<modid>/models/prism/<name>.obj}
 */
public final class ModelLibrary {
    private static final long CHECK_EVERY = 1000;

    private static final class Entry {
        private ModelMesh mesh;
        private long checked;
        private String text;
    }

    private static final Map<String, Entry> CACHE = new HashMap<>();
    private static final ModelMesh MISSING = ModelMesh.builtIn("cube");

    private ModelLibrary() {}

    /**
     * @param name model in {@code "modid:name"} form
     * @return the model, a cube if it cannot be found or read
     */
    public static ModelMesh get(String name) {
        Entry entry = CACHE.computeIfAbsent(name, n -> new Entry());
        long now = System.currentTimeMillis();
        if (entry.mesh != null && now - entry.checked < CHECK_EVERY) return entry.mesh;
        entry.checked = now;

        ResourceLocation id = ResourceLocation.parse(name);
        if (id.getNamespace().equals("prismengine") && ModelMesh.BUILT_IN.contains(id.getPath())) {
            if (entry.mesh == null) entry.mesh = ModelMesh.builtIn(id.getPath());
            return entry.mesh;
        }
        String text = read(id);
        if (text == null) return entry.mesh = MISSING;
        if (!text.equals(entry.text)) {
            entry.text = text;
            try {
                entry.mesh = ModelMesh.obj(text);
            } catch (IllegalArgumentException e) {
                LogUtils.getLogger().error("Error in model {}: {}", name, e.getMessage());
                entry.mesh = MISSING;
            }
        }
        return entry.mesh;
    }

    private static String read(ResourceLocation id) {
        if (id.getPath().contains("..")) return null;
        byte[] remote = RemoteFiles.get(id.getNamespace() + "/models/" + id.getPath() + ".obj");
        if (remote != null) return new String(remote, StandardCharsets.UTF_8);
        Minecraft mc = Minecraft.getInstance();
        try {
            Path file = mc.gameDirectory.toPath().resolve("prisms").resolve(id.getNamespace())
                    .resolve("models").resolve(id.getPath() + ".obj");
            if (Files.isRegularFile(file)) return Files.readString(file);
            var resource = mc.getResourceManager().getResource(id.withPath("models/prism/" + id.getPath() + ".obj"));
            if (resource.isEmpty()) return null;
            try (var in = resource.get().open()) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            LogUtils.getLogger().error("Cannot read model {}: {}", id, e.getMessage());
            return null;
        }
    }
}
