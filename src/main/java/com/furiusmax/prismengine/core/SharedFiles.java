package com.furiusmax.prismengine.core;

import java.util.regex.Pattern;

/**
 * Which files of a {@code prisms} folder a server hands to its players, and their limits
 */
public final class SharedFiles {
    public static final int CHUNK = 30_000;
    public static final int MAX_FILE = 2 * 1024 * 1024;
    public static final int MAX_TOTAL = 16 * 1024 * 1024;
    public static final int MAX_FILES = 512;
    private static final int MAX_IMAGE_SIDE = 4096;

    private static final Pattern PATH = Pattern.compile(
            "[a-z0-9_.-]+/([a-z0-9_./-]+\\.(prism|prismshader|prismanim)|textures/[a-z0-9_./-]+\\.png|models/[a-z0-9_./-]+\\.obj)");

    private SharedFiles() {}

    /**
     * @param path file relative to the {@code prisms} folder, with {@code /} separators
     * @return whether it may be sent or received
     */
    public static boolean allowed(String path) {
        return path.length() <= 200 && !path.contains("..") && PATH.matcher(path).matches();
    }

    /**
     * @return whether the data is a PNG of a reasonable size, so decoding it cannot exhaust memory
     */
    public static boolean safeImage(byte[] png) {
        if (png.length < 24 || (png[0] & 255) != 0x89 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') return false;
        int width = number(png, 16), height = number(png, 20);
        return width > 0 && height > 0 && width <= MAX_IMAGE_SIDE && height <= MAX_IMAGE_SIDE;
    }

    private static int number(byte[] b, int at) {
        return (b[at] & 255) << 24 | (b[at + 1] & 255) << 16 | (b[at + 2] & 255) << 8 | b[at + 3] & 255;
    }
}
