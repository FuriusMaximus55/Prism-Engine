package com.furiusmax.prismengine.client.editor;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;

/**
 * Groups kept for reuse in other shaders, in {@code <game>/prisms/blocks/}
 */
final class SavedBlocks {
    private static final String EXTENSION = ".prismblock";

    /** The list is asked for every frame, the folder is read once a second */
    private static List<String> cached = List.of();
    private static long listed;

    private SavedBlocks() {}

    private static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("prisms").resolve("blocks");
    }

    static List<String> names() {
        long now = System.currentTimeMillis();
        if (now - listed > 1000) {
            cached = read();
            listed = now;
        }
        return cached;
    }

    private static List<String> read() {
        if (!Files.isDirectory(folder())) return List.of();
        try (Stream<Path> files = Files.list(folder())) {
            return files.map(p -> p.getFileName().toString()).filter(n -> n.matches("[a-z0-9_]+\\.prismblock"))
                    .map(n -> n.substring(0, n.length() - EXTENSION.length())).sorted().toList();
        } catch (IOException e) {
            LogUtils.getLogger().error("Cannot list saved blocks: {}", e.getMessage());
            return List.of();
        }
    }

    /** @return the definition of a saved block, {@code null} if it cannot be read */
    static JsonObject load(String name) {
        try {
            return JsonParser.parseString(Files.readString(folder().resolve(name + EXTENSION))).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().error("Cannot read block {}: {}", name, e.getMessage());
            return null;
        }
    }

    static void save(String name, JsonObject definition) throws IOException {
        Files.createDirectories(folder());
        Files.writeString(folder().resolve(name + EXTENSION),
                new GsonBuilder().setPrettyPrinting().create().toJson(definition));
        listed = 0;
    }
}
