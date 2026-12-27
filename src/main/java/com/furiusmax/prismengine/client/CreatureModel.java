package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.core.ModelMesh;
import com.furiusmax.prismengine.core.PrismDefinition.Grand;
import com.furiusmax.prismengine.core.SurfacePoints;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;

/**
 * The shape a creature layer takes: any entity of the game or of another mod, the caster, the target or an OBJ model.
 * Entities are drawn by their own renderer into memory, never to the screen, so they keep their animations.
 */
final class CreatureModel {
    /** Points over a model, facing +z with their feet at 0 */
    static final class Points {
        int count;
        float[] xyz = new float[0], height = new float[0], light = new float[0];
        /** Color of the skin under each point, {@code 0} if unknown */
        int[] color = new int[0];
        private long frame = -1;
        private float time = Float.NaN;

        private void room(int n) {
            if (xyz.length >= n * 3) return;
            xyz = new float[n * 3];
            height = new float[n];
            light = new float[n];
            color = new int[n];
        }
    }

    /** A stand in that only exists to be drawn into memory */
    private static final class Puppet {
        Entity entity;
        ClientLevel level;
        long ticked;
    }

    private static final Map<String, Points> CACHE = new HashMap<>();
    private static final Map<String, Puppet> PUPPETS = new HashMap<>();
    private static final Map<String, NativeImage> SKINS = new HashMap<>();
    private static final Set<String> FAILED = new HashSet<>();

    private CreatureModel() {
    }

    static void clear() {
        CACHE.clear();
        PUPPETS.clear();
        FAILED.clear();
        SKINS.values().forEach(image -> {
            if (image != null) image.close();
        });
        SKINS.clear();
    }

    /** @return the points of this frame, {@code null} if the model cannot be had */
    static Points points(PrismInstance instance, Grand grand, float time) {
        String source = grand.source();
        Entity real = source.equals("self") ? instance.entity() : source.equals("target") ? instance.targetEntity() : null;
        boolean alive = source.equals("self") || source.equals("target");
        if (alive && real == null) {
            // The editor preview has no caster
            if (Minecraft.getInstance().player == null) return null;
            real = Minecraft.getInstance().player;
        }
        String key = source + "#" + grand.count() + (real == null ? "" : "#" + real.getId());
        if (CACHE.size() > 32) CACHE.clear();
        Points points = CACHE.computeIfAbsent(key, k -> new Points());
        long frame = HandTracker.frame();
        if (points.frame == frame && points.time == time) return points.count > 0 ? points : null;
        points.frame = frame;
        points.time = time;
        if (grand.obj()) obj(source, grand.count(), points);
        else entity(source, real, grand, points);
        return points.count > 0 ? points : null;
    }

    private static void entity(String source, Entity real, Grand grand, Points out) {
        if (FAILED.contains(source)) return;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        Entity entity = real != null ? real : puppet(source, grand);
        if (entity == null) return;
        BodyCapture.Mesh mesh;
        try {
            mesh = BodyCapture.record(entity, partial);
        } catch (RuntimeException e) {
            // Renderers of other mods may expect the entity to be in the world
            FAILED.add(source);
            LogUtils.getLogger().error("Cannot take the shape of {}: {}", source, e.toString());
            return;
        }
        // A real one is turned back to face +z, the ender dragon is modelled backwards
        float yaw = real instanceof LivingEntity living ? living.yBodyRot : entity instanceof EnderDragon ? 180 : 0;
        float cos = (float) Math.cos(Math.toRadians(yaw)), sin = (float) Math.sin(Math.toRadians(yaw));
        BodyCapture.Mesh shape = mesh;
        out.room(grand.count());
        out.count = 0;
        SurfacePoints.spread(new SurfacePoints.Surface() {
            @Override
            public int faces() {
                return shape.count / 4;
            }

            @Override
            public int corners() {
                return 4;
            }

            @Override
            public void corner(int face, int corner, float[] to) {
                int at = (face * 4 + corner) * BodyCapture.STRIDE;
                to[0] = shape.data[at];
                to[1] = shape.data[at + 1];
                to[2] = shape.data[at + 2];
                to[3] = shape.data[at + 6];
                to[4] = shape.data[at + 7];
            }
        }, grand.count(), (i, face, x, y, z, u, v) -> {
            int texel = texel(shape.textures.get(shape.texture[face * 4]), u, v);
            // Cut out parts of a texture are not part of the body
            if (texel != 0 && (texel >>> 24) < 26) return;
            int n = out.count++;
            out.xyz[n * 3] = x * cos + z * sin;
            out.xyz[n * 3 + 1] = y;
            out.xyz[n * 3 + 2] = -x * sin + z * cos;
            out.color[n] = texel == 0 ? 0 : texel | 0xFF000000;
            out.light[n] = texel == 0 ? 0.65f
                    : ((texel >> 16 & 255) * 0.3f + (texel >> 8 & 255) * 0.59f + (texel & 255) * 0.11f) / 255;
        });
        heights(out);
    }

    /**
     * Takes the faces of a model to break it apart
     *
     * @param origin where a model that is not a real entity is put
     * @param yaw heading of the cast, a stand in looks back at the caster
     * @return the pieces, {@code null} if there is nothing to break
     */
    static Shatter shatter(PrismInstance instance, Grand grand, net.minecraft.world.phys.Vec3 origin, float yaw) {
        String source = grand.source();
        float scale = grand.scale();
        float[] quads;
        int[] textures;
        java.util.List<String> names = new java.util.ArrayList<>();
        float turn = yaw + 180;
        net.minecraft.world.phys.Vec3 at = origin;
        int id = -1;
        if (grand.obj()) {
            float[] data = ModelLibrary.get(source).data();
            int faces = data.length / ModelMesh.STRIDE / 3;
            quads = new float[faces * 20];
            textures = new int[faces];
            float lowest = Float.MAX_VALUE;
            for (int i = 1; i < data.length; i += ModelMesh.STRIDE) lowest = Math.min(lowest, data[i]);
            for (int f = 0; f < faces; f++) {
                for (int k = 0; k < 4; k++) {
                    int from = (f * 3 + Math.min(k, 2)) * ModelMesh.STRIDE, to = (f * 4 + k) * 5;
                    System.arraycopy(data, from, quads, to, 5);
                    for (int n = 0; n < 3; n++) quads[to + n] *= 3 * scale;
                    quads[to + 1] -= lowest * 3 * scale;
                }
            }
            names.add("prismengine:textures/prism/white.png");
        } else {
            Entity real = source.equals("self") ? instance.entity()
                    : source.equals("target") ? instance.targetEntity() : null;
            boolean needsReal = source.equals("self") || source.equals("target");
            if (needsReal && real == null || FAILED.contains(source)) return null;
            Entity entity = real != null ? real : puppet(source, grand);
            if (entity == null) return null;
            BodyCapture.Mesh mesh;
            try {
                mesh = BodyCapture.record(entity, 1);
            } catch (RuntimeException e) {
                FAILED.add(source);
                LogUtils.getLogger().error("Cannot take the shape of {}: {}", source, e.toString());
                return null;
            }
            if (real != null) {
                // The recording is already turned the way the entity stands
                turn = 0;
                at = real.position();
                id = real.getId();
            } else if (entity instanceof EnderDragon) {
                turn += 180;
            }
            int faces = mesh.count / 4;
            quads = new float[faces * 20];
            textures = new int[faces];
            names.addAll(mesh.textures);
            for (int f = 0; f < faces; f++) {
                textures[f] = mesh.texture[f * 4];
                for (int k = 0; k < 4; k++) {
                    int from = (f * 4 + k) * BodyCapture.STRIDE, to = (f * 4 + k) * 5;
                    for (int n = 0; n < 3; n++) quads[to + n] = mesh.data[from + n] * scale;
                    quads[to + 3] = mesh.data[from + 6];
                    quads[to + 4] = mesh.data[from + 7];
                }
            }
        }
        float cos = (float) Math.cos(Math.toRadians(turn)), sin = (float) Math.sin(Math.toRadians(turn));
        float height = 0.1f;
        for (int i = 0; i < quads.length; i += 5) {
            float x = quads[i], z = quads[i + 2];
            quads[i] = x * cos - z * sin;
            quads[i + 2] = x * sin + z * cos;
            height = Math.max(height, quads[i + 1]);
        }
        var pieces = com.furiusmax.prismengine.core.ShatterMesh.cut(quads, textures);
        return pieces.isEmpty() ? null : new Shatter(at, id, names, pieces, height);
    }

    private static void obj(String source, int count, Points out) {
        ModelMesh mesh = ModelLibrary.get(source);
        float[] data = mesh.data();
        float lowest = Float.MAX_VALUE;
        for (int i = 1; i < data.length; i += ModelMesh.STRIDE) lowest = Math.min(lowest, data[i]);
        float floor = lowest;
        out.room(count);
        out.count = 0;
        SurfacePoints.spread(new SurfacePoints.Surface() {
            @Override
            public int faces() {
                return mesh.vertices() / 3;
            }

            @Override
            public int corners() {
                return 3;
            }

            @Override
            public void corner(int face, int corner, float[] to) {
                int at = (face * 3 + corner) * ModelMesh.STRIDE;
                System.arraycopy(data, at, to, 0, 5);
            }
        }, count, (i, face, x, y, z, u, v) -> {
            int n = out.count++;
            // Models come one block long, three reads well for a creature
            out.xyz[n * 3] = x * 3;
            out.xyz[n * 3 + 1] = (y - floor) * 3;
            out.xyz[n * 3 + 2] = z * 3;
            out.color[n] = 0;
            out.light[n] = 0.65f;
        });
        heights(out);
    }

    /** Where each point sits from the top, 0, to the bottom, 1 */
    private static void heights(Points out) {
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE;
        for (int i = 0; i < out.count; i++) {
            low = Math.min(low, out.xyz[i * 3 + 1]);
            high = Math.max(high, out.xyz[i * 3 + 1]);
        }
        float range = Math.max(0.01f, high - low);
        for (int i = 0; i < out.count; i++) out.height[i] = (high - out.xyz[i * 3 + 1]) / range;
    }

    /** @return the stand in of an entity type, walking on the spot */
    private static Entity puppet(String source, Grand grand) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return null;
        Puppet puppet = PUPPETS.computeIfAbsent(source, s -> new Puppet());
        if (puppet.level != level) {
            puppet.level = level;
            puppet.entity = null;
            try {
                var type = BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(source));
                if (type.isPresent()) puppet.entity = type.get().create(level);
            } catch (RuntimeException e) {
                LogUtils.getLogger().error("Cannot create {}: {}", source, e.toString());
            }
            if (puppet.entity == null) {
                FAILED.add(source);
                LogUtils.getLogger().error("No entity to take the shape of: {}", source);
            }
        }
        if (puppet.entity == null) return null;
        Entity entity = puppet.entity;
        // Where the light and the world are looked up from
        if (Minecraft.getInstance().player != null) entity.setPos(Minecraft.getInstance().player.position());
        entity.setOnGround(true);
        long now = level.getGameTime();
        if (now != puppet.ticked) {
            puppet.ticked = now;
            entity.tickCount++;
            if (entity instanceof LivingEntity living) living.walkAnimation.update(1, 0.4f);
            if (entity instanceof EnderDragon dragon) {
                dragon.oFlapTime = dragon.flapTime;
                dragon.flapTime += 0.06f;
            }
        }
        return entity;
    }

    /** @return the pixel of a texture as ARGB, {@code 0} for textures that only exist on the graphics card */
    private static int texel(String texture, float u, float v) {
        NativeImage image = SKINS.computeIfAbsent(texture, t -> {
            var resource = Minecraft.getInstance().getResourceManager().getResource(ResourceLocation.parse(t));
            if (resource.isEmpty()) return null;
            try (var in = resource.get().open()) {
                return NativeImage.read(in);
            } catch (IOException e) {
                return null;
            }
        });
        if (image == null) return 0;
        int x = Math.floorMod((int) (u * image.getWidth()), image.getWidth());
        int y = Math.floorMod((int) (v * image.getHeight()), image.getHeight());
        // Stored as ABGR
        int abgr = image.getPixelRGBA(x, y);
        int argb = abgr & 0xFF00FF00 | (abgr & 255) << 16 | abgr >> 16 & 255;
        // A see through pixel must not read as unknown
        return argb == 0 ? 1 : argb;
    }
}
