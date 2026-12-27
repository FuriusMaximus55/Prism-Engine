package com.furiusmax.prismengine.server;

import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.core.PrismParser;
import com.furiusmax.prismengine.core.anim.PrismAbilityDefinition;
import com.furiusmax.prismengine.core.anim.PrismAnimation;
import com.furiusmax.prismengine.core.anim.PrismTriggerDefinition;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Reads effect files on the server, which has no resource manager for assets.
 * Looks in {@code <game>/prisms/<namespace>/} first, then inside the mod with that id
 */
final class ServerPrisms {
    private record Entry(PrismDefinition definition, FileTime time) {}

    private static final Map<ResourceLocation, Entry> CACHE = new HashMap<>();

    private ServerPrisms() {}

    /** Files inside the installed mods never change while the game runs */
    private static final Map<String, Set<ResourceLocation>> BUNDLED = new HashMap<>();

    /**
     * @param extension such as {@code .prism}
     * @return every file of that kind the server can find, sorted
     */
    static Set<ResourceLocation> ids(String extension) {
        Set<ResourceLocation> out = new TreeSet<>(BUNDLED.computeIfAbsent(extension, key -> {
            Set<ResourceLocation> found = new HashSet<>();
            for (var mod : ModList.get().getMods()) {
                collect(found, mod.getOwningFile().getFile().findResource("assets", mod.getModId(), "prism"),
                        mod.getModId(), key);
            }
            return found;
        }));
        Path folder = FMLPaths.GAMEDIR.get().resolve("prisms");
        if (Files.isDirectory(folder)) {
            try (Stream<Path> namespaces = Files.list(folder)) {
                namespaces.filter(Files::isDirectory)
                        .forEach(dir -> collect(out, dir, dir.getFileName().toString(), extension));
            } catch (IOException e) {
                LogUtils.getLogger().error("Cannot list the prisms folder: {}", e.getMessage());
            }
        }
        return out;
    }

    private static void collect(Set<ResourceLocation> into, Path root, String namespace, String extension) {
        if (!Files.isDirectory(root)) return;
        try (Stream<Path> files = Files.walk(root)) {
            files.forEach(file -> {
                String path = root.relativize(file).toString().replace('\\', '/');
                if (!path.endsWith(extension)) return;
                ResourceLocation id = ResourceLocation.tryBuild(namespace, path.substring(0, path.length() - extension.length()));
                if (id != null) into.add(id);
            });
        } catch (IOException e) {
            LogUtils.getLogger().error("Cannot list {}: {}", root, e.getMessage());
        }
    }

    /** @return the definition of an ability, {@code null} if the server cannot find or read it */
    static PrismAbilityDefinition ability(ResourceLocation id) {
        return read(id, ".prismability", PrismAbilityDefinition::parse);
    }

    /** @return the definition of an animation, {@code null} if the server cannot find or read it */
    static PrismAnimation animation(ResourceLocation id) {
        return read(id, ".prismanim", PrismAnimation::parse);
    }

    private record Parsed(PrismTriggerDefinition trigger, FileTime time) {}

    private static final Map<ResourceLocation, Parsed> TRIGGERS = new HashMap<>();

    /** @return every valid trigger. A broken file is reported once, until it changes */
    static Map<ResourceLocation, PrismTriggerDefinition> triggers() {
        Map<ResourceLocation, PrismTriggerDefinition> out = new LinkedHashMap<>();
        for (ResourceLocation id : ids(".prismtrigger")) {
            try {
                Path file = find(id, ".prismtrigger");
                if (file == null) continue;
                FileTime time = Files.getLastModifiedTime(file);
                Parsed cached = TRIGGERS.get(id);
                if (cached == null || !cached.time.equals(time)) {
                    PrismTriggerDefinition trigger = null;
                    try {
                        trigger = PrismTriggerDefinition.parse(Files.readString(file));
                    } catch (IllegalArgumentException e) {
                        LogUtils.getLogger().error("Cannot load trigger {}: {}", id, e.getMessage());
                    }
                    cached = new Parsed(trigger, time);
                    TRIGGERS.put(id, cached);
                }
                if (cached.trigger != null) out.put(id, cached.trigger);
            } catch (IOException e) {
                LogUtils.getLogger().error("Cannot read trigger {}: {}", id, e.getMessage());
            }
        }
        return out;
    }

    /** Small files read when used, so edits apply at once */
    private static <T> T read(ResourceLocation id, String extension, Function<String, T> parser) {
        try {
            Path file = find(id, extension);
            return file == null ? null : parser.apply(Files.readString(file));
        } catch (IOException | IllegalArgumentException e) {
            LogUtils.getLogger().error("Cannot load {}{}: {}", id, extension, e.getMessage());
            return null;
        }
    }

    /** @return the text of a shader graph, {@code null} if the server cannot find it */
    static String shader(ResourceLocation id) {
        try {
            Path file = find(id, ".prismshader");
            return file == null ? null : Files.readString(file);
        } catch (IOException e) {
            LogUtils.getLogger().error("Cannot load shader {}: {}", id, e.getMessage());
            return null;
        }
    }

    private static Path find(ResourceLocation id, String extension) {
        Path file = FMLPaths.GAMEDIR.get().resolve("prisms").resolve(id.getNamespace()).resolve(id.getPath() + extension);
        if (Files.isRegularFile(file)) return file;
        var mod = ModList.get().getModFileById(id.getNamespace());
        if (mod == null) return null;
        file = mod.getFile().findResource("assets", id.getNamespace(), "prism", id.getPath() + extension);
        return Files.isRegularFile(file) ? file : null;
    }

    /** @return the definition of an effect, {@code null} if the server cannot find or read it */
    static PrismDefinition get(ResourceLocation id) {
        try {
            Path file = find(id, ".prism");
            if (file == null) return null;
            FileTime time = Files.getLastModifiedTime(file);
            Entry cached = CACHE.get(id);
            if (cached == null || !cached.time.equals(time)) {
                cached = new Entry(PrismParser.parse(Files.readString(file)), time);
                CACHE.put(id, cached);
            }
            return cached.definition;
        } catch (IOException | IllegalArgumentException e) {
            LogUtils.getLogger().error("Cannot load prism {}: {}", id, e.getMessage());
            return null;
        }
    }
}
