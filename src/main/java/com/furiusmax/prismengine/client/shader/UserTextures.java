package com.furiusmax.prismengine.client.shader;

import com.furiusmax.prismengine.client.RemoteFiles;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Images usable by layers and shaders: {@code <game>/prisms/<modid>/textures/<name>.png} takes priority over
 * {@code assets/<modid>/textures/prism/<name>.png}
 */
public final class UserTextures {
    private static final long CHECK_EVERY = 1000;

    private static final class Entry {
        private ResourceLocation location;
        private long checked, modified = -1;
        private byte[] remote;
    }

    private static final Map<String, Entry> CACHE = new HashMap<>();

    private UserTextures() {}

    /**
     * @param name image in {@code "modid:name"} form
     * @return the texture to bind, reloaded when the file of the user changes
     */
    public static ResourceLocation resolve(String name) {
        Entry entry = CACHE.computeIfAbsent(name, n -> new Entry());
        long now = System.currentTimeMillis();
        if (entry.location != null && now - entry.checked < CHECK_EVERY) return entry.location;
        entry.checked = now;

        ResourceLocation id = ResourceLocation.parse(name);
        ResourceLocation received = received(entry, id);
        if (received != null) return entry.location = received;
        ResourceLocation bundled = id.withPath("textures/prism/" + id.getPath() + ".png");
        Path file = folder().resolve(id.getNamespace()).resolve("textures").resolve(id.getPath() + ".png");
        if (id.getPath().contains("..") || !Files.isRegularFile(file)) return entry.location = bundled;
        try {
            long modified = Files.getLastModifiedTime(file).toMillis();
            ResourceLocation target = ResourceLocation.fromNamespaceAndPath("prismengine",
                    "user/" + id.getNamespace() + "/" + id.getPath());
            if (modified != entry.modified) {
                entry.modified = modified;
                try (var in = Files.newInputStream(file)) {
                    Minecraft.getInstance().getTextureManager().register(target, new DynamicTexture(NativeImage.read(in)));
                }
            }
            return entry.location = target;
        } catch (IOException e) {
            LogUtils.getLogger().error("Cannot read {}: {}", file, e.getMessage());
            return entry.location = bundled;
        }
    }

    /** @return the texture made from the image the server sent, {@code null} if it did not send one */
    private static ResourceLocation received(Entry entry, ResourceLocation id) {
        byte[] data = RemoteFiles.get(id.getNamespace() + "/textures/" + id.getPath() + ".png");
        if (data == null) {
            // Forget it, so the same image is uploaded again after reconnecting
            entry.remote = null;
            return null;
        }
        ResourceLocation target = ResourceLocation.fromNamespaceAndPath("prismengine",
                "server/" + id.getNamespace() + "/" + id.getPath());
        if (data != entry.remote) {
            entry.remote = data;
            entry.modified = -1;
            try {
                Minecraft.getInstance().getTextureManager()
                        .register(target, new DynamicTexture(NativeImage.read(new ByteArrayInputStream(data))));
            } catch (IOException e) {
                LogUtils.getLogger().error("Cannot read image {} of the server: {}", id, e.getMessage());
                return null;
            }
        }
        return target;
    }

    /** @return every available image, in {@code "modid:name"} form */
    public static List<String> list() {
        Set<String> out = new TreeSet<>();
        Minecraft.getInstance().getResourceManager()
                .listResources("textures/prism", l -> l.getPath().endsWith(".png")).keySet()
                .forEach(file -> out.add(file.getNamespace() + ":"
                        + file.getPath().substring("textures/prism/".length(), file.getPath().length() - 4)));
        Path root = folder();
        if (Files.isDirectory(root)) {
            try (Stream<Path> files = Files.walk(root)) {
                files.map(root::relativize)
                        .filter(p -> p.getNameCount() > 2 && p.getName(1).toString().equals("textures")
                                && p.toString().endsWith(".png"))
                        .forEach(p -> {
                            String path = p.subpath(2, p.getNameCount()).toString().replace('\\', '/');
                            String name = p.getName(0) + ":" + path.substring(0, path.length() - 4);
                            if (ResourceLocation.tryParse(name) != null) out.add(name);
                        });
            } catch (IOException e) {
                LogUtils.getLogger().error("Cannot list user images: {}", e.getMessage());
            }
        }
        return new ArrayList<>(out);
    }

    private static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("prisms");
    }
}
