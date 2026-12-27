package com.furiusmax.prismengine.client.editor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * Files an editor can open: those of the game folder and those shipped inside mods
 */
final class EditorFiles {
    private static final long FRESH = 2000;
    private static final java.util.Map<String, Set<ResourceLocation>> LISTS = new java.util.HashMap<>();
    private static long listed;

    private EditorFiles() {}

    private static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("prisms");
    }

    static Path path(ResourceLocation id, String extension) {
        return folder().resolve(id.getNamespace()).resolve(id.getPath() + extension);
    }

    /** @return every file with that extension, read again every couple of seconds */
    static Set<ResourceLocation> list(String extension) {
        long now = System.currentTimeMillis();
        if (now - listed > FRESH) {
            LISTS.clear();
            listed = now;
        }
        return LISTS.computeIfAbsent(extension, EditorFiles::scan);
    }

    private static Set<ResourceLocation> scan(String extension) {
        Set<ResourceLocation> out = new TreeSet<>();
        Minecraft.getInstance().getResourceManager()
                .listResources("prism", l -> l.getPath().endsWith(extension))
                .keySet().forEach(file -> out.add(ResourceLocation.fromNamespaceAndPath(file.getNamespace(),
                        file.getPath().substring("prism/".length(), file.getPath().length() - extension.length()))));
        Path root = folder();
        if (!Files.isDirectory(root)) return out;
        try (Stream<Path> files = Files.walk(root)) {
            files.forEach(file -> {
                Path relative = root.relativize(file);
                String name = relative.toString().replace('\\', '/');
                if (relative.getNameCount() < 2 || !name.endsWith(extension)) return;
                int slash = name.indexOf('/');
                ResourceLocation id = ResourceLocation.tryBuild(name.substring(0, slash),
                        name.substring(slash + 1, name.length() - extension.length()));
                if (id != null) out.add(id);
            });
        } catch (IOException ignored) {
            // The files of the mods are still listed
        }
        return out;
    }

    /** @return the content, the game folder taking priority */
    static String read(ResourceLocation id, String extension) throws IOException {
        Path file = path(id, extension);
        if (Files.isRegularFile(file)) return Files.readString(file);
        var resource = Minecraft.getInstance().getResourceManager().getResource(
                ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "prism/" + id.getPath() + extension));
        if (resource.isEmpty()) throw new IOException("There is no " + id + extension);
        try (var in = resource.get().open()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static void write(ResourceLocation id, String extension, String text) throws IOException {
        Path file = path(id, extension);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
        LISTS.clear();
    }
}
