package com.furiusmax.prismengine.server;

import com.furiusmax.prismengine.core.SharedFiles;
import com.furiusmax.prismengine.network.PrismPayloads;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Sends the {@code prisms} folder of the server to its players, and again whenever a file changes, so
 * nobody has to copy effects by hand
 */
final class ServerFiles {
    private static final int CHECK_TICKS = 100;

    private record Shared(long modified, byte[] data) {}

    private static final Map<String, Shared> FILES = new TreeMap<>();
    private static boolean scanned;
    private static int ticks;

    private ServerFiles() {}

    /** Sends every file to a player who just joined */
    static void join(ServerPlayer player) {
        if (!receives(player.server, player)) return;
        if (!scanned) scan(player.server);
        PacketDistributor.sendToPlayer(player, new PrismPayloads.FilesClear());
        FILES.forEach((path, file) -> send(player, path, file.data()));
    }

    static void tick(MinecraftServer server) {
        if (++ticks % CHECK_TICKS == 0) scan(server);
    }

    static void stopped() {
        FILES.clear();
        scanned = false;
    }

    /** The host of a singleplayer world already reads the folder itself */
    private static boolean receives(MinecraftServer server, ServerPlayer player) {
        return !server.isSingleplayerOwner(player.getGameProfile())
                && player.connection.hasChannel(PrismPayloads.FileData.TYPE);
    }

    private static void scan(MinecraftServer server) {
        scanned = true;
        Path root = FMLPaths.GAMEDIR.get().resolve("prisms");
        Map<String, Shared> found = new TreeMap<>();
        int total = 0;
        if (Files.isDirectory(root)) {
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path file : (Iterable<Path>) walk.sorted()::iterator) {
                    String path = root.relativize(file).toString().replace('\\', '/');
                    if (!SharedFiles.allowed(path) || !Files.isRegularFile(file)) continue;
                    long size = Files.size(file);
                    if (size > SharedFiles.MAX_FILE || total + size > SharedFiles.MAX_TOTAL
                            || found.size() >= SharedFiles.MAX_FILES) continue;
                    total += (int) size;
                    long modified = Files.getLastModifiedTime(file).toMillis();
                    Shared old = FILES.get(path);
                    found.put(path, old != null && old.modified() == modified ? old
                            : new Shared(modified, Files.readAllBytes(file)));
                }
            } catch (IOException e) {
                LogUtils.getLogger().error("Cannot read the prisms folder: {}", e.getMessage());
                return;
            }
        }

        List<String> changed = new ArrayList<>(), removed = new ArrayList<>(FILES.keySet());
        removed.removeAll(found.keySet());
        found.forEach((path, file) -> {
            if (FILES.get(path) != file) changed.add(path);
        });
        FILES.clear();
        FILES.putAll(found);
        if (changed.isEmpty() && removed.isEmpty()) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!receives(server, player)) continue;
            for (String path : removed) PacketDistributor.sendToPlayer(player, new PrismPayloads.FileRemove(path));
            for (String path : changed) send(player, path, FILES.get(path).data());
        }
    }

    private static void send(ServerPlayer player, String path, byte[] data) {
        int count = Math.max(1, (data.length + SharedFiles.CHUNK - 1) / SharedFiles.CHUNK);
        for (int i = 0; i < count; i++) {
            byte[] part = Arrays.copyOfRange(data, i * SharedFiles.CHUNK,
                    Math.min(data.length, (i + 1) * SharedFiles.CHUNK));
            PacketDistributor.sendToPlayer(player, new PrismPayloads.FileData(path, i, count, part));
        }
    }
}
