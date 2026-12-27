package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.core.GlassDome;
import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.core.PrismDefinition.Layer;
import com.furiusmax.prismengine.core.ShatterMesh;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/**
 * A model cut into pieces where it stood. It holds still for a while, then bursts like ice, comes apart wearing its
 * own skin or burns away into ash
 *
 * @param at where the feet of the model were
 * @param entity id of the entity it stands in for, {@code -1} if none
 * @param textures textures of the model, pieces refer to them by index
 */
record Shatter(Vec3 at, int entity, List<String> textures, List<ShatterMesh.Piece> pieces, float height) {
    /**
     * Sends the faces of this batch to the vertex sink
     *
     * @param texture only pieces of this texture, {@code -1} for all
     */
    void draw(Layer layer, float time, Vec3 eye, int texture, GrandGeometry.ColorVertex out) {
        var grand = layer.grand();
        var style = grand.style();
        boolean ice = style == PrismDefinition.Style.ICE, ash = style == PrismDefinition.Style.ASH;
        float life = layer.life(), hold = Math.min(grand.gather(), life);
        float ox = (float) (at.x - eye.x), oy = (float) (at.y - eye.y), oz = (float) (at.z - eye.z);
        float fade = Math.min(1, (life - time) / 0.6f);
        int tint = layer.colors()[0];
        float[][] moved = new float[3][5];
        for (int i = 0; i < pieces.size(); i++) {
            ShatterMesh.Piece piece = pieces.get(i);
            if (texture >= 0 && piece.texture() != texture) continue;
            float chance = hash(i), other = hash(i + 7919), third = hash(i + 104729);
            float[] c = piece.center();
            // Ash leaves from the top down, everything else all at once
            float release = ash ? hold * 0.3f + Math.max(0, 1 - c[1] / height) * 1.2f + chance * 0.25f
                    : hold + chance * 0.06f;
            float since = Math.max(0, time - release);
            float outX = c[0], outY = c[1] - height * 0.5f, outZ = c[2];
            float length = Math.max(0.05f, (float) Math.sqrt(outX * outX + outY * outY + outZ * outZ));
            float push = grand.speed() * (ash ? 0.08f : 0.35f + 0.65f * other) / length;
            // Air takes the speed off quickly
            float travel = (1 - (float) Math.exp(-2.2f * since)) / 2.2f;
            float cx = c[0] + outX * push * travel, cz = c[2] + outZ * push * travel;
            float cy = c[1] + outY * push * travel;
            if (ash) {
                cy += since * since * (0.35f + third * 0.5f);
                cx += (float) Math.sin(since * 3 + chance * 20) * 0.25f * since;
                cz += (float) Math.cos(since * 2.4f + other * 20) * 0.25f * since;
            } else {
                cy += 2.5f * third * travel - 7 * since * since;
            }
            float floor = 0.02f + chance * 0.03f;
            boolean rests = !ash && since > 0 && cy < floor;
            if (rests) cy = floor;
            float angle = rests ? 1.57f : since * (3 + third * 7) * (ash ? 0.4f : 1);
            float ax = chance - 0.5f, ay = other - 0.5f, az = third - 0.5f;
            float axis = Math.max(0.05f, (float) Math.sqrt(ax * ax + ay * ay + az * az));
            ax /= axis;
            ay /= axis;
            az /= axis;
            float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
            float size = ash && since > 0 ? Math.max(0, 1 - since / (1.2f + other)) : 1;
            if (size <= 0) continue;
            // A frozen shell sits a little over what it covers
            float swell = ice && since <= 0 ? 1.04f : 1;
            for (int k = 0; k < 3; k++) {
                float[] corner = piece.corners();
                float x = corner[k * 5] * swell - c[0], y = corner[k * 5 + 1] * swell - c[1],
                        z = corner[k * 5 + 2] * swell - c[2];
                float along = (ax * x + ay * y + az * z) * (1 - cos);
                moved[k][0] = ox + cx + (x * cos + (ay * z - az * y) * sin + ax * along) * size;
                moved[k][1] = oy + cy + (y * cos + (az * x - ax * z) * sin + ay * along) * size;
                moved[k][2] = oz + cz + (z * cos + (ax * y - ay * x) * sin + az * along) * size;
                moved[k][3] = corner[k * 5 + 3];
                moved[k][4] = corner[k * 5 + 4];
            }
            int color;
            if (ice) {
                color = tint & 0xFFFFFF | (int) ((tint >>> 24) * fade * Math.min(1, time / 0.2f)) << 24;
            } else if (ash) {
                // Glowing as it lifts off, then grey
                float burnt = Math.min(1, since * 2.2f);
                int glow = since <= 0 ? 0xFF2A2420 : mix(0xFFFF8A20, 0xFF4A4440, burnt);
                if (since <= 0 && release - time < 0.15f) glow = 0xFFFFB040;
                color = glow & 0xFFFFFF | (int) (255 * fade) << 24;
            } else {
                color = 0xFFFFFF | (int) (255 * fade) << 24;
            }
            for (int k = 0; k < 4; k++) {
                float[] p = moved[Math.min(k, 2)];
                out.put(p[0], p[1], p[2], ice ? GlassDome.SHARD : p[3], ice ? 0 : p[4], color);
            }
            // Cracks run over the ice before it gives way
            if (ice && time > hold * 0.4f && chance < (time - hold * 0.4f) / Math.max(0.05f, hold * 0.6f)) {
                line(moved[0], moved[1], 0.006f, color, out);
            }
        }
    }

    /** A thin quad between two points, turned towards the camera */
    private static void line(float[] a, float[] b, float width, int color, GrandGeometry.ColorVertex out) {
        float dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2];
        float x = dy * a[2] - dz * a[1], y = dz * a[0] - dx * a[2], z = dx * a[1] - dy * a[0];
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        if (length < 1e-6f) return;
        x *= width / length;
        y *= width / length;
        z *= width / length;
        // Pulled towards the camera so the face does not hide it
        float near = 0.99f;
        out.put((a[0] - x) * near, (a[1] - y) * near, (a[2] - z) * near, GlassDome.CRACK, 0, color);
        out.put((b[0] - x) * near, (b[1] - y) * near, (b[2] - z) * near, GlassDome.CRACK, 0, color);
        out.put((b[0] + x) * near, (b[1] + y) * near, (b[2] + z) * near, GlassDome.CRACK, 0, color);
        out.put((a[0] + x) * near, (a[1] + y) * near, (a[2] + z) * near, GlassDome.CRACK, 0, color);
    }

    private static int mix(int from, int to, float t) {
        int out = 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int a = from >> shift & 255, b = to >> shift & 255;
            out |= (int) (a + (b - a) * t) << shift;
        }
        return out;
    }

    private static float hash(int i) {
        int h = i * 0x9E3779B1;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return (h >>> 8) / (float) (1 << 24);
    }
}
