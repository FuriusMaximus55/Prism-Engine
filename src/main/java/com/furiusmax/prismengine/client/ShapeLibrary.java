package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.core.PrismDefinition.Silhouette;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * Points of a text or a picture: x and y pairs sorted from left to right, centered, with the width being one
 */
final class ShapeLibrary {
    private static final long CHECK_EVERY = 2000;

    private record Entry(float[] points, long made) {}

    private static final Map<String, Entry> CACHE = new HashMap<>();

    private ShapeLibrary() {
    }

    static float[] points(Silhouette shape) {
        String key = shape.text() != null ? "t:" + shape.text() : "i:" + shape.image();
        long now = System.currentTimeMillis();
        Entry entry = CACHE.get(key);
        if (entry == null || shape.image() != null && now - entry.made > CHECK_EVERY) {
            List<float[]> found = shape.text() != null ? text(shape.text()) : image(shape.image());
            entry = new Entry(normalize(found), now);
            CACHE.put(key, entry);
        }
        return entry.points;
    }

    /** The glyphs of the game font, read from its sheet of 16 by 16 characters */
    private static List<float[]> text(String text) {
        List<float[]> points = new ArrayList<>();
        try (NativeImage sheet = read(ResourceLocation.withDefaultNamespace("textures/font/ascii.png"))) {
            if (sheet == null) return points;
            int cell = sheet.getWidth() / 16;
            int pen = 0;
            for (char c : text.toCharArray()) {
                if (c == ' ' || c > 255) {
                    pen += cell / 2 + 1;
                    continue;
                }
                int left = c % 16 * cell, top = c / 16 * cell, width = 0;
                for (int x = 0; x < cell; x++) {
                    for (int y = 0; y < cell; y++) {
                        if ((sheet.getPixelRGBA(left + x, top + y) >>> 24) < 128) continue;
                        width = Math.max(width, x + 1);
                        // Several points per pixel so the strokes read solid
                        for (int i = 0; i < 9; i++) {
                            points.add(new float[] {pen + x + (i % 3 + 0.5f) / 3, -(y + (i / 3 + 0.5f) / 3)});
                        }
                    }
                }
                pen += width + 1;
            }
        }
        return points;
    }

    private static List<float[]> image(String name) {
        List<float[]> points = new ArrayList<>();
        try (NativeImage picture = read(ResourceLocation.parse(name))) {
            if (picture == null) return points;
            int step = Math.max(1, (int) Math.ceil(Math.sqrt(picture.getWidth() * picture.getHeight() / 16000.0)));
            for (int y = 0; y < picture.getHeight(); y += step) {
                for (int x = 0; x < picture.getWidth(); x += step) {
                    if ((picture.getPixelRGBA(x, y) >>> 24) >= 128) points.add(new float[] {x, -y});
                }
            }
        }
        return points;
    }

    /** Looks for a picture like materials do: sent by the server, in the prisms folder or in the resources */
    private static NativeImage read(ResourceLocation id) {
        if (id.getPath().contains("..")) return null;
        try {
            if (id.getPath().endsWith(".png")) return open(id);
            byte[] remote = RemoteFiles.get(id.getNamespace() + "/textures/" + id.getPath() + ".png");
            if (remote != null) return NativeImage.read(new ByteArrayInputStream(remote));
            Path file = Minecraft.getInstance().gameDirectory.toPath().resolve("prisms").resolve(id.getNamespace())
                    .resolve("textures").resolve(id.getPath() + ".png");
            if (Files.isRegularFile(file)) {
                try (InputStream in = Files.newInputStream(file)) {
                    return NativeImage.read(in);
                }
            }
            return open(id.withPath("textures/prism/" + id.getPath() + ".png"));
        } catch (IOException e) {
            LogUtils.getLogger().error("Cannot read the shape {}: {}", id, e.getMessage());
            return null;
        }
    }

    private static NativeImage open(ResourceLocation id) throws IOException {
        var resource = Minecraft.getInstance().getResourceManager().getResource(id);
        if (resource.isEmpty()) return null;
        try (InputStream in = resource.get().open()) {
            return NativeImage.read(in);
        }
    }

    private static float[] normalize(List<float[]> found) {
        if (found.isEmpty()) return new float[0];
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (float[] p : found) {
            minX = Math.min(minX, p[0]);
            maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]);
            maxY = Math.max(maxY, p[1]);
        }
        float width = Math.max(1, maxX - minX);
        found.sort(Comparator.comparingDouble(p -> p[0]));
        float[] out = new float[found.size() * 2];
        for (int i = 0; i < found.size(); i++) {
            out[i * 2] = (found.get(i)[0] - minX) / width - 0.5f;
            out[i * 2 + 1] = (found.get(i)[1] - (minY + maxY) / 2) / width;
        }
        return out;
    }
}
