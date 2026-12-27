package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.core.SharedFiles;
import com.furiusmax.prismengine.network.PrismPayloads;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Files received from the server. They only live in memory and take priority over the local ones
 * while connected, so nothing a server sends is ever written to disk
 */
public final class RemoteFiles {
    private static final class Partial {
        private final ByteArrayOutputStream data = new ByteArrayOutputStream();
        private int next;
    }

    private static final Map<String, byte[]> FILES = new HashMap<>();
    private static final Map<String, Partial> PENDING = new HashMap<>();
    private static int total;

    private RemoteFiles() {}

    /** @return the content of a file of the server, {@code null} if it did not send it */
    public static byte[] get(String path) {
        return FILES.get(path);
    }

    public static void receive(PrismPayloads.FileData part) {
        String path = part.path();
        if (!PrismConfig.SERVER_FILES.get() || !SharedFiles.allowed(path)) return;
        Partial partial = part.index() == 0 ? new Partial() : PENDING.get(path);
        if (partial == null || part.index() != partial.next
                || partial.data.size() + part.data().length > SharedFiles.MAX_FILE) {
            PENDING.remove(path);
            return;
        }
        partial.data.writeBytes(part.data());
        partial.next++;
        if (partial.next < part.count()) {
            PENDING.put(path, partial);
            return;
        }
        PENDING.remove(path);
        store(path, partial.data.toByteArray());
    }

    private static void store(String path, byte[] data) {
        remove(path);
        if (total + data.length > SharedFiles.MAX_TOTAL || FILES.size() >= SharedFiles.MAX_FILES
                || path.endsWith(".png") && !SharedFiles.safeImage(data)) return;
        FILES.put(path, data);
        total += data.length;
        PrismLibrary.INSTANCE.remote(path, data);
    }

    public static void remove(String path) {
        byte[] old = FILES.remove(path);
        if (old == null) return;
        total -= old.length;
        PrismLibrary.INSTANCE.remote(path, null);
    }

    public static void clear() {
        FILES.clear();
        PENDING.clear();
        total = 0;
        PrismLibrary.INSTANCE.clearRemote();
    }
}
