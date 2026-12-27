package com.furiusmax.prismengine.client;

import com.mojang.logging.LogUtils;
import com.furiusmax.prismengine.client.shader.ShaderPrograms;
import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.core.PrismParser;
import com.furiusmax.prismengine.core.anim.PrismAnimation;
import com.furiusmax.prismengine.core.shader.ShaderGraph;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

/**
 * Loads {@code .prism} and {@code .prismshader} files from {@code assets/<modid>/prism/} and from {@code <game>/prisms/<modid>/}
 * <p>
 * Files in the game folder take priority and are reloaded as soon as they are saved
 */
public final class PrismLibrary implements ResourceManagerReloadListener {
    public static final PrismLibrary INSTANCE = new PrismLibrary();

    private final Map<ResourceLocation, PrismDefinition> bundled = new HashMap<>();
    private final Map<ResourceLocation, PrismDefinition> local = new HashMap<>();
    private final Map<ResourceLocation, String> bundledText = new HashMap<>(), localText = new HashMap<>();
    private final Map<ResourceLocation, String> bundledShaders = new HashMap<>(), localShaders = new HashMap<>();
    /** Kind of each shader text, so the editors do not parse every file every frame */
    private final Map<String, ShaderGraph.Kind> kinds = new HashMap<>();
    /** What the server sent, ahead of everything else while connected */
    private final Map<ResourceLocation, PrismDefinition> remote = new HashMap<>();
    private final Map<ResourceLocation, String> remoteText = new HashMap<>(), remoteShaders = new HashMap<>();
    private final Map<ResourceLocation, PrismAnimation> bundledAnimations = new HashMap<>(),
            localAnimations = new HashMap<>(), remoteAnimations = new HashMap<>();
    private final Map<Path, FileTime> seen = new HashMap<>();
    private int ticks;

    public PrismDefinition get(ResourceLocation id) {
        PrismDefinition d = remote.get(id);
        if (d != null) return d;
        d = local.get(id);
        return d != null ? d : bundled.get(id);
    }

    /** @return the raw JSON of an effect, the one in the game folder taking priority */
    public String source(ResourceLocation id) {
        if (remoteText.containsKey(id)) return remoteText.get(id);
        String text = localText.get(id);
        return text != null ? text : bundledText.get(id);
    }

    public Set<ResourceLocation> ids() {
        Set<ResourceLocation> all = new TreeSet<>(bundled.keySet());
        all.addAll(local.keySet());
        all.addAll(remote.keySet());
        return all;
    }

    /** @return a player animation, {@code null} if there is none */
    public PrismAnimation animation(ResourceLocation id) {
        PrismAnimation a = remoteAnimations.get(id);
        if (a != null) return a;
        a = localAnimations.get(id);
        return a != null ? a : bundledAnimations.get(id);
    }

    /** @return the content of a shader graph, the one in the game folder taking priority */
    public String shaderSource(ResourceLocation id) {
        if (remoteShaders.containsKey(id)) return remoteShaders.get(id);
        String text = localShaders.get(id);
        return text != null ? text : bundledShaders.get(id);
    }

    /** @return what a shader is applied to, {@code null} if there is no such shader */
    public ShaderGraph.Kind shaderKind(ResourceLocation id) {
        String text = shaderSource(id);
        return text == null ? null : kinds.computeIfAbsent(text, t -> ShaderGraph.parse(t).kind());
    }

    public Set<ResourceLocation> shaderIds() {
        Set<ResourceLocation> all = new TreeSet<>(bundledShaders.keySet());
        all.addAll(localShaders.keySet());
        all.addAll(remoteShaders.keySet());
        return all;
    }

    /** Makes a shader that was just saved available without waiting for the folder to be read */
    public void putShader(ResourceLocation id, String text) {
        localShaders.put(id, text);
    }

    /**
     * Takes or drops an effect or shader of the server. Other kinds of files are read where they are used
     *
     * @param path path inside the {@code prisms} folder
     * @param data contents, {@code null} when the server removed the file
     */
    void remote(String path, byte[] data) {
        boolean shader = path.endsWith(".prismshader");
        boolean animation = path.endsWith(".prismanim");
        if (!shader && !animation && !path.endsWith(".prism")) return;
        ResourceLocation id = idOf(Path.of(path));
        if (id == null) return;
        if (data == null) {
            if (shader) remoteShaders.remove(id);
            else if (animation) remoteAnimations.remove(id);
            else {
                remote.remove(id);
                remoteText.remove(id);
            }
            return;
        }
        String text = new String(data, StandardCharsets.UTF_8);
        try {
            if (shader) {
                ShaderGraph.parse(text);
                remoteShaders.put(id, text);
            } else if (animation) {
                remoteAnimations.put(id, PrismAnimation.parse(text));
            } else {
                remote.put(id, PrismParser.parse(text));
                remoteText.put(id, text);
            }
        } catch (IllegalArgumentException e) {
            report("server file " + path, e);
        }
    }

    void clearRemote() {
        remote.clear();
        remoteText.clear();
        remoteShaders.clear();
        remoteAnimations.clear();
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        bundled.clear();
        bundledText.clear();
        PrismInstancer.reset();
        ShaderPrograms.reset();
        bundledShaders.clear();
        manager.listResources("prism", l -> l.getPath().endsWith(".prismshader")).forEach((file, resource) -> {
            String path = file.getPath();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(),
                    path.substring("prism/".length(), path.length() - ".prismshader".length()));
            try (var in = resource.open()) {
                String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                ShaderGraph.parse(text);
                bundledShaders.put(id, text);
            } catch (IOException | IllegalArgumentException e) {
                report(file.toString(), e);
            }
        });
        bundledAnimations.clear();
        manager.listResources("prism", l -> l.getPath().endsWith(".prismanim")).forEach((file, resource) -> {
            String path = file.getPath();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(),
                    path.substring("prism/".length(), path.length() - ".prismanim".length()));
            try (var in = resource.open()) {
                bundledAnimations.put(id, PrismAnimation.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
            } catch (IOException | IllegalArgumentException e) {
                report(file.toString(), e);
            }
        });
        manager.listResources("prism", l -> l.getPath().endsWith(".prism")).forEach((file, resource) -> {
            String path = file.getPath();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(),
                    path.substring("prism/".length(), path.length() - ".prism".length()));
            try (var in = resource.open()) {
                String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                bundled.put(id, PrismParser.parse(text));
                bundledText.put(id, text);
            } catch (IOException | IllegalArgumentException e) {
                report(file.toString(), e);
            }
        });
    }

    public void pollFolder() {
        if (++ticks % 10 != 0) return;
        Path root = Minecraft.getInstance().gameDirectory.toPath().resolve("prisms");
        Set<Path> present = new HashSet<>();
        try {
            Files.createDirectories(root);
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : (Iterable<Path>) files::iterator) {
                    Path relative = root.relativize(file);
                    boolean ours = file.toString().endsWith(".prism") || file.toString().endsWith(".prismshader")
                            || file.toString().endsWith(".prismanim");
                    if (!ours || relative.getNameCount() < 2) continue;
                    present.add(file);
                    FileTime time = Files.getLastModifiedTime(file);
                    if (!time.equals(seen.put(file, time))) load(relative, file);
                }
            }
        } catch (IOException e) {
            report("prisms/", e);
            return;
        }
        seen.keySet().removeIf(file -> {
            if (present.contains(file)) return false;
            ResourceLocation id = idOf(root.relativize(file));
            if (id == null) return true;
            if (file.toString().endsWith(".prismshader")) {
                localShaders.remove(id);
            } else if (file.toString().endsWith(".prismanim")) {
                localAnimations.remove(id);
            } else {
                local.remove(id);
                localText.remove(id);
            }
            return true;
        });
    }

    private void load(Path relative, Path file) {
        ResourceLocation id = idOf(relative);
        if (id == null) {
            report(relative.toString(), new IllegalArgumentException("names may only use lowercase letters, digits, _ - ."));
            return;
        }
        try {
            // On failure the last valid version is kept
            String text = Files.readString(file);
            if (file.toString().endsWith(".prismshader")) {
                ShaderGraph.parse(text);
                localShaders.put(id, text);
                say("Prism shader loaded: " + id);
            } else if (file.toString().endsWith(".prismanim")) {
                localAnimations.put(id, PrismAnimation.parse(text));
                say("Prism animation loaded: " + id);
            } else {
                local.put(id, PrismParser.parse(text));
                localText.put(id, text);
                say("Prism loaded: " + id);
            }
        } catch (IOException | IllegalArgumentException e) {
            report(relative.toString(), e);
        }
    }

    private static ResourceLocation idOf(Path relative) {
        String namespace = relative.getName(0).toString();
        String path = relative.subpath(1, relative.getNameCount()).toString().replace('\\', '/');
        return ResourceLocation.tryBuild(namespace, path.substring(0, path.lastIndexOf('.')));
    }

    private static void report(String file, Exception e) {
        LogUtils.getLogger().error("Error in {}: {}", file, e.getMessage());
        say("§cError in " + file + ": " + e.getMessage());
    }

    private static void say(String text) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.displayClientMessage(Component.literal(text), false);
    }
}
