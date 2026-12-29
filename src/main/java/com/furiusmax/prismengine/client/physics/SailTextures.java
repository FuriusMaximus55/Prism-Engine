package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.SailLook;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Paints the cloth of a design. Each different one is painted once and kept
 */
public final class SailTextures {
    private SailTextures() {}

    private static final int SIZE = 256;
    /** Textures kept, the one used longest ago goes first */
    private static final int KEPT = 96;

    /** A design on a piece of cloth of a shape: width over height and where the emblem goes, in shares of it */
    private record Key(SailLook.Design design, float aspect, float x, float y, float size) {}

    private static final Map<Key, ResourceLocation> PAINTED = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<ResourceLocation, int[]> SOURCES = new HashMap<>();
    private static final Map<ResourceLocation, Integer> WIDTHS = new HashMap<>();
    private static int next;

    /**
     * @param aspect width of the cloth over its height
     * @param x middle of the emblem, 0 to 1 across
     * @param y the same, downwards
     * @param size height of the emblem, as a share of the cloth
     * @return texture to draw the cloth with
     */
    public static ResourceLocation of(SailLook.Design design, float aspect, float x, float y, float size) {
        if (!design.image().isEmpty()) {
            ResourceLocation image = ResourceLocation.tryParse(design.image());
            if (image != null && Minecraft.getInstance().getResourceManager().getResource(image).isPresent()) {
                return image;
            }
        }
        // Rounded, so sails of nearly the same shape share their texture
        Key key = new Key(design.withImage(""), round(aspect, 4), round(x, 20), round(y, 20), round(size, 20));
        ResourceLocation known = PAINTED.get(key);
        if (known != null) return known;
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("prismengine", "sail/painted_" + next++);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(paint(key)));
        PAINTED.put(key, id);
        Iterator<ResourceLocation> oldest = PAINTED.values().iterator();
        while (PAINTED.size() > KEPT) {
            Minecraft.getInstance().getTextureManager().release(oldest.next());
            oldest.remove();
        }
        return id;
    }

    /** @return textures of resource packs and mods that can be used as they are */
    public static List<String> images() {
        List<String> found = new ArrayList<>();
        Minecraft.getInstance().getResourceManager()
                .listResources("textures/sail/custom", path -> path.getPath().endsWith(".png"))
                .keySet().forEach(path -> found.add(path.toString()));
        found.sort(null);
        return found;
    }

    private static float round(float value, int steps) {
        return Math.max(1, Math.round(value * steps)) / (float) steps;
    }

    private static NativeImage paint(Key key) {
        SailLook.Design design = key.design();
        ResourceLocation canvas = ResourceLocation.fromNamespaceAndPath("prismengine", "textures/entity/sail.png");
        int[] cloth = source(canvas);
        int[] emblem = design.emblem() == SailLook.Emblem.NONE ? null : source(ResourceLocation.fromNamespaceAndPath(
                "prismengine", "textures/sail/emblem/" + design.emblem().name().toLowerCase(java.util.Locale.ROOT)
                        + ".png"));
        int wide = WIDTHS.getOrDefault(canvas, 1);
        float aspect = Math.max(0.25f, key.aspect());
        NativeImage image = new NativeImage(SIZE, SIZE, false);
        for (int j = 0; j < SIZE; j++) {
            float v = (j + 0.5f) / SIZE;
            for (int i = 0; i < SIZE; i++) {
                float u = (i + 0.5f) / SIZE;
                // The weave of the canvas is kept under any color
                int weave = cloth.length == 0 ? 0xFFFFFFFF : cloth[(j * wide / SIZE) % wide * wide + i * wide / SIZE];
                int color = design.color() == SailLook.NATURAL ? -1 : SailLook.rgb(design.color());
                if (second(design.pattern(), u, v, aspect)) color = SailLook.rgb(design.second());
                int rgb = color < 0 ? abgrToRgb(weave) : shade(color, weave);
                if (emblem != null) {
                    float cover = emblemAt(design.emblem(), emblem, key, u, v, aspect);
                    if (cover > 0) rgb = mix(rgb, shade(SailLook.rgb(design.tint()), weave), cover);
                }
                int alpha = design.torn() && hole(u, v) ? 0 : 255;
                image.setPixelRGBA(i, j, alpha << 24 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | rgb >> 16 & 0xFF);
            }
        }
        return image;
    }

    private static boolean second(SailLook.Pattern pattern, float u, float v, float aspect) {
        return switch (pattern) {
            case PLAIN -> false;
            case STRIPES -> ((int) (u * 7) & 1) == 1;
            case BANDS -> ((int) (v * 5) & 1) == 1;
            case CHECKS -> (((int) (u * aspect * 6) + (int) (v * 6)) & 1) == 1;
            case HALVES -> u > 0.5f;
            case BORDER -> Math.min(u, 1 - u) * aspect < 0.07f || Math.min(v, 1 - v) < 0.07f;
        };
    }

    /** @return how much of a point the emblem covers, 0 to 1 */
    private static float emblemAt(SailLook.Emblem kind, int[] mask, Key key, float u, float v, float aspect) {
        int side = (int) Math.sqrt(mask.length);
        if (side == 0) return 0;
        float s, t;
        if (kind == SailLook.Emblem.FLEURS) {
            // Sown all over, as many as fit
            s = u * aspect * 3;
            t = v * 3;
            s -= (int) s;
            t -= (int) t;
        } else {
            // As large as asked, but never wider than the cloth
            float size = Math.min(key.size(), aspect * 0.8f);
            s = (u - key.x()) * aspect / size + 0.5f;
            t = (v - key.y()) / size + 0.5f;
            if (s < 0 || s >= 1 || t < 0 || t >= 1) return 0;
        }
        return (mask[(int) (t * side) * side + (int) (s * side)] >>> 24) / 255f;
    }

    /** Rags at the foot and a few holes, always the same ones */
    private static boolean hole(float u, float v) {
        float ragged = 0.86f + 0.07f * (float) Math.sin(u * 23) + 0.06f * (float) Math.sin(u * 61 + 2);
        if (v > ragged) return true;
        float[][] holes = {{0.2f, 0.35f, 0.05f}, {0.73f, 0.22f, 0.035f}, {0.62f, 0.68f, 0.065f}, {0.31f, 0.74f, 0.03f},
                {0.86f, 0.55f, 0.04f}};
        for (float[] at : holes) {
            float dx = u - at[0], dy = (v - at[1]) * 1.6f;
            float edge = at[2] * (1 + 0.35f * (float) Math.sin(Math.atan2(dy, dx) * 5 + at[0] * 40));
            if (dx * dx + dy * dy < edge * edge) return true;
        }
        return false;
    }

    private static int abgrToRgb(int abgr) {
        return (abgr & 0xFF) << 16 | (abgr & 0xFF00) | abgr >> 16 & 0xFF;
    }

    private static int shade(int rgb, int weave) {
        float light = Math.min(1.1f, ((weave & 0xFF) + (weave >> 8 & 0xFF) + (weave >> 16 & 0xFF)) / 3f / 195f);
        int r = Math.min(255, (int) ((rgb >> 16 & 0xFF) * light));
        int g = Math.min(255, (int) ((rgb >> 8 & 0xFF) * light));
        int b = Math.min(255, (int) ((rgb & 0xFF) * light));
        return r << 16 | g << 8 | b;
    }

    private static int mix(int from, int to, float share) {
        int r = (int) ((from >> 16 & 0xFF) + ((to >> 16 & 0xFF) - (from >> 16 & 0xFF)) * share);
        int g = (int) ((from >> 8 & 0xFF) + ((to >> 8 & 0xFF) - (from >> 8 & 0xFF)) * share);
        int b = (int) ((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * share);
        return r << 16 | g << 8 | b;
    }

    /** @return pixels of a square texture, empty if it is missing */
    private static int[] source(ResourceLocation path) {
        return SOURCES.computeIfAbsent(path, key -> {
            var resource = Minecraft.getInstance().getResourceManager().getResource(key);
            if (resource.isEmpty()) return new int[0];
            try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
                int side = Math.min(image.getWidth(), image.getHeight());
                int[] pixels = new int[side * side];
                for (int y = 0; y < side; y++) {
                    for (int x = 0; x < side; x++) pixels[y * side + x] = image.getPixelRGBA(x, y);
                }
                WIDTHS.put(key, side);
                return pixels;
            } catch (IOException error) {
                return new int[0];
            }
        });
    }
}
