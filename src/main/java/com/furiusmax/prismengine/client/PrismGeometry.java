package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.core.PrismDefinition.*;
import com.furiusmax.prismengine.core.Ribbon;
import com.furiusmax.prismengine.core.SpritePool;
import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Turns layers into quads, always relative to the camera
 */
final class PrismGeometry {
    static final Vector3f RIGHT = new Vector3f(), UP = new Vector3f();
    private static final Ribbon RIBBON = new Ribbon();
    private static final Quaternionf ROTATION = new Quaternionf();

    private BufferBuilder buffer;
    /** Material of the batch being built, afterimages only add the faces using its texture */
    String material = "";
    private InstanceData instances;

    /** Prepares a batch of trails and beams, built as plain quads */
    void begin(BufferBuilder buffer) {
        this.buffer = buffer;
    }

    /** Prepares a batch of sprites or meshes, only their attributes get written */
    void begin(InstanceData instances) {
        this.instances = instances;
    }

    static void camera(org.joml.Quaternionf rotation) {
        if (rotation == null) {
            RIGHT.set(1, 0, 0);
            UP.set(0, 1, 0);
        } else {
            rotation.transform(RIGHT.set(1, 0, 0));
            rotation.transform(UP.set(0, 1, 0));
        }
    }

    void layer(PrismInstance instance, int index, boolean viewSpace, float partial, Vec3 eye) {
        SpritePool pool = instance.pools[index];
        Layer layer = pool.layer;
        float scale = instance.scale(pool);
        float alpha = 1;
        switch (layer.type()) {
            case SPRITES -> sprites(instance, pool, partial, eye, scale, alpha);
            case TRAIL -> trail(instance, instance.trails[index], layer, partial, eye, scale, alpha);
            case BLADE -> blade(instance, instance.blades[index], layer, partial, eye, alpha);
            case GHOST -> ghost(instance, instance.ghosts[index], layer, partial, eye, alpha);
            case MARK -> marks(instance, instance.marks[index], layer, partial, eye);
            case DOMAIN, DEBRIS, CREATURE, SHATTER -> {
                Summoned cast = instance.summoned[index];
                if (cast == null) return;
                float time = instance.age + partial / 20f - cast.born();
                if (time < 0 || time >= layer.life()) return;
                if (layer.type() == Type.DOMAIN) GrandGeometry.dome(cast, layer, time, eye, this::vertex);
                else if (layer.type() == Type.DEBRIS) GrandGeometry.debris(cast, layer, time, eye, this::vertex);
                else if (layer.type() == Type.SHATTER) {
                    int texture = material.startsWith("%")
                            ? cast.shatter.textures().indexOf(material.substring(1)) : -1;
                    cast.shatter.draw(layer, time, eye, texture, this::vertex);
                }
                else GrandGeometry.creature(instance, cast, layer, time, eye, instances);
            }
            case SCAN, SOUND, SHAKE, FLASH, LIGHT, DISTORT, FOG, CAMERA, FORCE -> {} // Not geometry, see ScanRenderer, PrismFeedback and LightRenderer
            case BEAM, MESH -> {
                float time = instance.cycleTime(partial);
                int clip = layer.clipAt(time);
                if (!instance.active(layer, time) || clip < 0) return;
                float start = layer.clips()[clip][0];
                float end = Math.min(layer.clips()[clip][1], instance.definition.duration());
                float t = Math.max(0, Math.min(1, (time - start) / Math.max(0.05f, end - start)));
                float size = layer.value(Channel.SIZE, time);
                Vec3 origin = instance.emitter(pool, partial, scale);
                int color = fade(SpritePool.colorAt(layer.colors(), t), alpha * layer.value(Channel.ALPHA, time));
                if (layer.type() == Type.BEAM) {
                    beam(instance, index, pool, origin, viewSpace, partial, eye, scale * size, t, color);
                } else if (layer.extra().shape() == PrismDefinition.Shape.DISC
                        || layer.extra().shape() == PrismDefinition.Shape.LENS
                        || layer.extra().shape() == PrismDefinition.Shape.BAND) {
                    disc(pool, origin.subtract(eye), instance.age + partial / 20f, scale * size, t, color);
                } else {
                    mesh(layer, origin.subtract(eye), instance.age + partial / 20f, scale * size, t, color);
                }
            }
        }
    }

    private void sprites(PrismInstance instance, SpritePool pool, float partial, Vec3 eye, float scale, float alpha) {
        Layer layer = pool.layer;
        double ox = -eye.x, oy = -eye.y, oz = -eye.z;
        if (layer.space() == Space.LOCAL) {
            Vec3 origin = instance.renderPoint(pool, partial).add(instance.shift(pool, instance.cycleTime(partial), scale));
            ox += origin.x;
            oy += origin.y;
            oz += origin.z;
        }
        float[] size = layer.size();
        float grow = layer.value(Channel.SIZE, instance.cycleTime(partial)) * scale;
        alpha *= layer.value(Channel.ALPHA, instance.cycleTime(partial));
        Art art = layer.art();
        boolean model = art.model() != null;
        // Solid particles are lit by the world, which only makes sense with world positions
        ClientLevel level = art.solid() && !instance.preview() && !pool.viewSpace ? Minecraft.getInstance().level : null;
        for (int i = 0; i < pool.count; i++) {
            int j = i * 3;
            float lived = pool.age[i] + partial / 20f;
            float life = pool.life(i);
            float t = Math.min(1, lived / life);
            float half = (size[0] + (size[1] - size[0]) * t) * grow * 0.5f * pool.sizeFactor(i);
            if (half <= 0) continue;
            float x = (float) (pool.prev[j] + (pool.pos[j] - pool.prev[j]) * partial + ox);
            float y = (float) (pool.prev[j + 1] + (pool.pos[j + 1] - pool.prev[j + 1]) * partial + oy);
            float z = (float) (pool.prev[j + 2] + (pool.pos[j + 2] - pool.prev[j + 2]) * partial + oz);
            if (!pool.viewSpace && layer.body().pushable() && !PrismWind.BLOWING.isEmpty()) {
                PrismWind.part(instance, layer, x + eye.x, y + eye.y, z + eye.z, pool.seed[i], partial, parted);
                x += parted[0];
                y += parted[1];
                z += parted[2];
            }
            int color = fade(pool.tint(i, SpritePool.colorAt(layer.colors(), t)), alpha);
            if (level != null) {
                color = lit(color, level, x + eye.x, y + eye.y, z + eye.z, partial);
                // Matter behind or deep inside fog fades into it, it is drawn after the fog and would sit on top
                if (FogRenderer.foggy()) {
                    color = fade(color, 1 - 0.75f * FogRenderer.cover(x + eye.x, y + eye.y, z + eye.z));
                }
            }
            int frame = art.frame(lived, life, pool.seed[i]);
            if (model) {
                instances.next(PrismInstancer.MODEL_STRIDE);
                instances.put(x, y, z, half * 2);
                orientation(instance, pool, i, lived);
                instances.put(ROTATION.x, ROTATION.y, ROTATION.z, ROTATION.w);
            } else {
                instances.next(PrismInstancer.SPRITE_STRIDE);
                instances.put(x, y, z, half);
            }
            instances.color(color);
            instances.particle(Math.min(1, t), pool.seed[i], frame);
        }
    }

    private final float[] parted = new float[3];

    /** Leaves the rotation of a model particle in {@link #ROTATION} */
    private void orientation(PrismInstance instance, SpritePool pool, int i, float lived) {
        Art art = pool.layer.art();
        ROTATION.identity();
        if (art.face() == Face.VELOCITY) {
            float x = pool.vel[i * 3], y = pool.vel[i * 3 + 1], z = pool.vel[i * 3 + 2];
            if (x * x + y * y + z * z > 1e-6f) ROTATION.rotationTo(0, 1, 0, x, y, z);
        } else if (art.face() == Face.LOOK) {
            Vec3 aim = instance.facing(pool);
            ROTATION.rotationTo(0, 1, 0, (float) aim.x, (float) aim.y, (float) aim.z);
        }
        float seed = pool.seed[i], spread = art.randomRotation();
        float[] base = art.rotation(), spin = art.spin();
        float pitch = base[0] + signed(seed, 13.7f) * spread;
        float yaw = base[1] + signed(seed, 71.3f) * spread;
        float roll = base[2] + signed(seed, 137.9f) * spread;
        ROTATION.rotateYXZ(radians(yaw), radians(pitch), radians(roll));
        ROTATION.rotateXYZ(radians(spin[0] * lived), radians(spin[1] * lived), radians(spin[2] * lived));
    }

    /** A number from -1 to 1 derived from the seed of a particle */
    private static float signed(float seed, float salt) {
        float v = seed * salt;
        return (v - (float) Math.floor(v)) * 2 - 1;
    }

    private static float radians(float degrees) {
        return (float) Math.toRadians(degrees % 360);
    }

    private static int lit(int argb, ClientLevel level, double x, double y, double z, float partial) {
        float light = SceneLight.at(level, BlockPos.containing(x, y, z), partial);
        int r = (int) ((argb >> 16 & 255) * light), g = (int) ((argb >> 8 & 255) * light), b = (int) ((argb & 255) * light);
        return argb & 0xFF000000 | r << 16 | g << 8 | b;
    }

    private void marks(PrismInstance instance, java.util.List<GroundMark> marks, Layer layer, float partial, Vec3 eye) {
        float[] radius = layer.extra().radius();
        var impact = layer.impact();
        for (GroundMark mark : marks) {
            float lived = instance.age + partial / 20f - mark.born;
            if (lived < 0 || lived >= layer.life()) continue;
            float grown = impact.grow() <= 0 ? 1 : Math.min(1, lived / impact.grow());
            // Fast at first, like something hitting the ground
            float size = (radius[0] + (radius[1] - radius[0]) * grown * (2 - grown))
                    * layer.value(Channel.SIZE, layer.clips()[0][0]);
            if (size <= 0.01f) continue;
            float alpha = mark.strength * Math.min(1, lived / 0.05f);
            if (impact.fade() > 0) alpha *= Math.min(1, (layer.life() - lived) / impact.fade());
            int tinted = fade(SpritePool.colorAt(layer.colors(), lived / layer.life()), alpha);
            if (mark.stretch != null) {
                // The material of a fan reads its shape from the color: near end, far end as it sweeps, half angle
                size = impact.cone()[0] * PrismInstance.CONE_HALF;
                float reached = impact.grow() <= 0 ? 1 : Math.min(1, lived / impact.grow());
                tinted = tinted & 0xFF000000 | channel(mark.stretch[0]) << 16 | channel(mark.stretch[1] * reached) << 8
                        | channel(impact.cone()[1] / 90);
            }
            int color = tinted;
            float turn = mark.angle + radians(layer.extra().spin() * lived);
            // Seen through fog a burn all but disappears, what still glows on it shows through more
            float hidden = instance.preview() || !FogRenderer.foggy() ? 0 : impact.additive() ? 0.45f : 0.9f;
            mark.quads(size, turn, (float) (mark.x - eye.x), (float) (mark.y - eye.y), (float) (mark.z - eye.z),
                    (x, y, z, u, v) -> vertex(x, y, z, u, v, hidden == 0 ? color
                            : fade(color, 1 - hidden * Math.min(1, 1.6f * FogRenderer.cover(x + eye.x, y + eye.y, z + eye.z)))));
        }
    }

    private void trail(PrismInstance instance, Trail trail, Layer layer, float partial, Vec3 eye,
                       float scale, float alpha) {
        float now = instance.age + partial / 20f;
        float[] width = layer.extra().width();
        float grow = layer.value(Channel.SIZE, instance.cycleTime(partial)) * scale;
        alpha *= layer.value(Channel.ALPHA, instance.cycleTime(partial));
        int size = trail.size();
        RIBBON.clear();
        for (int n = 0; n < size - 1; n++) {
            int a = Math.max(0, n - 1), d = Math.min(size - 1, n + 2);
            double dx = trail.coordinate(n + 1, 0) - trail.coordinate(n, 0);
            double dy = trail.coordinate(n + 1, 1) - trail.coordinate(n, 1);
            double dz = trail.coordinate(n + 1, 2) - trail.coordinate(n, 2);
            // Longer gaps between samples get more subdivisions
            int steps = (int) Math.max(1, Math.min(8, Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz) / 0.05)));
            for (int s = n == 0 ? 0 : 1; s <= steps; s++) {
                float f = s / (float) steps;
                float born = trail.born(n) + (trail.born(n + 1) - trail.born(n)) * f;
                float t = Math.max(0, Math.min(1, (now - born) / layer.life()));
                RIBBON.add(axis(trail, a, n, n + 1, d, 0, eye.x, f), axis(trail, a, n, n + 1, d, 1, eye.y, f),
                        axis(trail, a, n, n + 1, d, 2, eye.z, f), (width[0] + (width[1] - width[0]) * t) * grow,
                        fade(SpritePool.colorAt(layer.colors(), t), alpha));
            }
        }
        RIBBON.emit(this::vertex);
    }

    /** A surface swept by the blade, smoothed because a swing only lasts a few frames */
    private void blade(PrismInstance instance, Blade blade, Layer layer, float partial, Vec3 eye, float alpha) {
        float now = instance.age + partial / 20f;
        alpha *= layer.value(Channel.ALPHA, instance.cycleTime(partial));
        int size = blade.size();
        for (int n = 0; n < size - 1; n++) {
            float fromX = 0, fromY = 0, fromZ = 0, toX = 0, toY = 0, toZ = 0, fromU = 0;
            int fromColor = 0;
            for (int s = 0; s <= 6; s++) {
                float f = s / 6f;
                float born = blade.born(n) + (blade.born(n + 1) - blade.born(n)) * f;
                float t = Math.max(0, Math.min(1, (now - born) / layer.life()));
                float ax = curve(blade, n, 0, f, eye.x), ay = curve(blade, n, 1, f, eye.y), az = curve(blade, n, 2, f, eye.z);
                float bx = curve(blade, n, 3, f, eye.x), by = curve(blade, n, 4, f, eye.y), bz = curve(blade, n, 5, f, eye.z);
                int color = fade(SpritePool.colorAt(layer.colors(), t), alpha);
                if (s > 0) {
                    vertex(fromX, fromY, fromZ, fromU, 0, fromColor);
                    vertex(toX, toY, toZ, fromU, 1, fromColor);
                    vertex(bx, by, bz, t, 1, color);
                    vertex(ax, ay, az, t, 0, color);
                }
                fromX = ax;
                fromY = ay;
                fromZ = az;
                toX = bx;
                toY = by;
                toZ = bz;
                fromU = t;
                fromColor = color;
            }
        }
    }

    private static float curve(Blade blade, int n, int axis, float t, double eye) {
        int before = Math.max(0, n - 1), after = Math.min(blade.size() - 1, n + 2);
        return Ribbon.spline((float) (blade.coordinate(before, axis) - eye), (float) (blade.coordinate(n, axis) - eye),
                (float) (blade.coordinate(n + 1, axis) - eye), (float) (blade.coordinate(after, axis) - eye), t);
    }

    /** Silhouettes left behind. Faces turned to the camera are fainter, which keeps the outline readable */
    private void ghost(PrismInstance instance, Ghosts images, Layer layer, float partial, Vec3 eye, float alpha) {
        float now = instance.age + partial / 20f;
        alpha *= layer.value(Channel.ALPHA, instance.cycleTime(partial));
        float rim = layer.body().rim();
        for (Ghosts.Image image : images.list) {
            float lived = now - image.born();
            // A brand new image would only brighten the entity itself
            if (lived < 0.04f) continue;
            float t = Math.min(1, lived / layer.life());
            int color = SpritePool.colorAt(layer.colors(), t);
            float left = alpha * (1 - t);
            float x = (float) (image.origin().x - eye.x), y = (float) (image.origin().y - eye.y);
            float z = (float) (image.origin().z - eye.z);
            float[] data = image.data();
            boolean textured = material.startsWith("#");
            int wanted = textured ? image.textures().indexOf(material.substring(1)) : -1;
            if (textured && wanted < 0) continue;
            for (int i = 0; i < image.count(); i++) {
                if (textured && image.texture()[i] != wanted) continue;
                int j = i * BodyCapture.STRIDE;
                float px = data[j] + x, py = data[j + 1] + y, pz = data[j + 2] + z;
                float length = (float) Math.sqrt(px * px + py * py + pz * pz);
                float facing = length < 1e-3f ? 0
                        : Math.abs(px * data[j + 3] + py * data[j + 4] + pz * data[j + 5]) / length;
                vertex(px, py, pz, data[j + 6], data[j + 7],
                        fade(color, left * (1 - rim * Math.min(1, facing))));
            }
        }
    }

    private static float axis(Trail trail, int a, int b, int c, int d, int axis, double eye, float t) {
        return Ribbon.spline((float) (trail.coordinate(a, axis) - eye), (float) (trail.coordinate(b, axis) - eye),
                (float) (trail.coordinate(c, axis) - eye), (float) (trail.coordinate(d, axis) - eye), t);
    }

    private void beam(PrismInstance instance, int index, SpritePool pool, Vec3 origin, boolean viewSpace,
                      float partial, Vec3 eye, float scale, float t, int color) {
        Layer layer = pool.layer;
        Extra extra = layer.extra();
        Vec3 from = origin.subtract(eye);
        Vec3 to = instance.beamEnd(pool, origin, viewSpace, partial).subtract(eye);
        float width = (extra.width()[0] + (extra.width()[1] - extra.width()[0]) * t) * scale;
        long step = (long) ((instance.age + partial / 20f) * extra.flicker());
        for (int strand = 0; strand < extra.strands(); strand++) {
            Random random = new Random(instance.seed + step * 31 + index * 977L + strand * 7919L);
            RIBBON.clear();
            for (int n = 0; n <= extra.segments(); n++) {
                double f = n / (double) extra.segments();
                // Both ends stay pinned while the middle shakes
                double shake = extra.jitter() * scale * Math.sin(Math.PI * f);
                Vec3 p = from.add(to.subtract(from).scale(f)).add((random.nextDouble() - 0.5) * 2 * shake,
                        (random.nextDouble() - 0.5) * 2 * shake, (random.nextDouble() - 0.5) * 2 * shake);
                RIBBON.add((float) p.x, (float) p.y, (float) p.z, width, color);
            }
            RIBBON.emit(this::vertex);
        }
    }

    private void mesh(Layer layer, Vec3 center, float age, float scale, float t, int color) {
        Extra e = layer.extra();
        float radius = (e.radius()[0] + (e.radius()[1] - e.radius()[0]) * t) * scale;
        float thickness = (e.width()[0] + (e.width()[1] - e.width()[0]) * t) * scale;
        float spin = (float) (Math.toRadians(e.spin()) * age % (Math.PI * 2));
        instances.next(PrismInstancer.MESH_STRIDE);
        instances.put((float) center.x, (float) center.y, (float) center.z, radius);
        // Textures repeat, only the fraction of the scroll matters
        instances.put(e.height() * scale, thickness, spin, e.scroll() * age % 1);
        instances.color(color);
        instances.put(e.tile());
    }

    private static final int LENS_RINGS = 12, LENS_SLICES = 40, BAND_STEPS = 10;

    /**
     * A disc standing or facing the viewer, its material draws the round shape. A lens is the same picture bulged into
     * two faces that meet around the rim, so it has body when seen from the side.
     */
    private void disc(SpritePool pool, Vec3 center, float age, float scale, float t, int color) {
        Extra e = pool.layer.extra();
        float radius = (e.radius()[0] + (e.radius()[1] - e.radius()[0]) * t) * scale;
        if (radius <= 0.001f) return;
        float spin = radians(e.spin() * age);
        float cos = (float) Math.cos(spin), sin = (float) Math.sin(spin);
        Vec3 side, top;
        if (e.facing() == PrismDefinition.Facing.FIXED) {
            side = PrismInstance.rotate(pool, 1, 0, 0);
            top = PrismInstance.rotate(pool, 0, 1, 0);
        } else {
            // The center is relative to the eye, so it is also the direction the viewer looks at the disc
            boolean upright = e.facing() == PrismDefinition.Facing.UPRIGHT;
            Vec3 view = upright ? new Vec3(center.x, 0, center.z) : center;
            side = view.cross(new Vec3(0, 1, 0));
            // Straight above or below there is no sideways direction to take from the view
            side = side.lengthSqr() < 1.0e-6 ? new Vec3(1, 0, 0) : side.normalize();
            top = upright ? new Vec3(0, 1, 0) : side.cross(view).normalize();
        }
        Vec3 right = side.scale(cos).add(top.scale(sin)), up = top.scale(cos).subtract(side.scale(sin));
        if (e.shape() == PrismDefinition.Shape.BAND) {
            float depth = e.height() * 0.5f * radius / Math.max(0.001f, e.radius()[0]);
            band(center, right.scale(radius), up.scale(radius), right.cross(up).normalize().scale(depth),
                    Math.max(0.05f, Math.min(1, e.width()[0])), color);
            return;
        }
        if (e.shape() == PrismDefinition.Shape.LENS) {
            float depth = e.height() * 0.5f * radius / Math.max(0.001f, e.radius()[0]);
            lens(center, right.scale(radius), up.scale(radius), right.cross(up).normalize().scale(depth),
                    Math.max(0.05f, Math.min(1, e.width()[0])), color);
            return;
        }
        right = right.scale(radius);
        up = up.scale(radius);
        corner(center, right, up, -1, 1, color);
        corner(center, right, up, 1, 1, color);
        corner(center, right, up, 1, -1, color);
        corner(center, right, up, -1, -1, color);
    }

    /**
     * A hoop around the forward axis, swollen in the middle, made of two shells so it looks dense. The material gets
     * {@code u} going around the hoop and {@code v} from the front to the back. The far side and the parts seen edge on
     * are dimmed, so the hoop never shows as a thin line.
     *
     * @param center relative to the eye
     * @param hoop radius of the hoop at its ends, as a part of the picture radius
     */
    private void band(Vec3 center, Vec3 right, Vec3 up, Vec3 bulge, float hoop, int color) {
        for (int shell = 0; shell < 2; shell++) {
            for (int step = 0; step < BAND_STEPS; step++) {
                for (int slice = 0; slice < LENS_SLICES; slice++) {
                    bandPoint(center, right, up, bulge, hoop, shell, step, slice, color);
                    bandPoint(center, right, up, bulge, hoop, shell, step + 1, slice, color);
                    bandPoint(center, right, up, bulge, hoop, shell, step + 1, slice + 1, color);
                    bandPoint(center, right, up, bulge, hoop, shell, step, slice + 1, color);
                }
            }
        }
    }

    private void bandPoint(Vec3 center, Vec3 right, Vec3 up, Vec3 bulge, float hoop, int shell, int step, int slice,
                           int color) {
        float deep = (float) step / BAND_STEPS * 2 - 1;
        double around = Math.PI * 2 * slice / LENS_SLICES;
        float cos = (float) Math.cos(around), sin = (float) Math.sin(around);
        float out = hoop * (1 - 0.08f * shell) * (1 + 0.14f * (1 - deep * deep));
        float nx = (float) (right.x * cos + up.x * sin), ny = (float) (right.y * cos + up.y * sin),
                nz = (float) (right.z * cos + up.z * sin);
        float x = (float) center.x + nx * out + (float) bulge.x * deep;
        float y = (float) center.y + ny * out + (float) bulge.y * deep;
        float z = (float) center.z + nz * out + (float) bulge.z * deep;
        vertex(x, y, z, (float) slice / LENS_SLICES + shell * 0.43f, (float) step / BAND_STEPS,
                fade(color, front(new Vec3(nx, ny, nz), new Vec3(x, y, z))));
    }

    /**
     * Brightness of a point of a volume seen from the eye, full when it faces it and low on the far side or edge on
     *
     * @param normal outward direction of the surface, any length
     * @param point relative to the eye
     */
    private static float front(Vec3 normal, Vec3 point) {
        double length = Math.sqrt(normal.lengthSqr() * point.lengthSqr());
        double facing = length < 1.0e-9 ? 0 : -normal.dot(point) / length;
        double open = Math.max(0, Math.min(1, (facing + 0.15) / 0.55));
        return (float) (0.15 + 0.85 * open * open * (3 - 2 * open));
    }

    /**
     * Both faces of a flattened ellipsoid, with the picture projected on them from the front
     *
     * @param rim part of the picture, from 0 to 1, where the two faces meet
     */
    private void lens(Vec3 center, Vec3 right, Vec3 up, Vec3 bulge, float rim, int color) {
        for (int face = -1; face <= 1; face += 2) {
            for (int ring = 0; ring < LENS_RINGS; ring++) {
                for (int slice = 0; slice < LENS_SLICES; slice++) {
                    lensPoint(center, right, up, bulge, rim, face, ring, slice, color);
                    lensPoint(center, right, up, bulge, rim, face, ring + 1, slice, color);
                    lensPoint(center, right, up, bulge, rim, face, ring + 1, slice + 1, color);
                    lensPoint(center, right, up, bulge, rim, face, ring, slice + 1, color);
                }
            }
        }
    }

    private void lensPoint(Vec3 center, Vec3 right, Vec3 up, Vec3 bulge, float rim, int face, int ring, int slice,
                           int color) {
        // Rings spaced by angle, closer together near the rim where the surface turns fastest
        double lean = Math.PI * 0.5 * ring / LENS_RINGS, around = Math.PI * 2 * slice / LENS_SLICES;
        float out = (float) Math.sin(lean) * rim, deep = (float) Math.cos(lean) * face;
        float x = (float) Math.cos(around) * out, y = (float) Math.sin(around) * out;
        // A lens that closes inside its picture fades towards the seam, so no hard circle shows where the faces meet
        if (rim < 1) {
            float edge = Math.max(0, ((float) ring / LENS_RINGS - 0.6f) / 0.4f);
            color = fade(color, 1 - 0.85f * edge * edge * (3 - 2 * edge));
        }
        Vec3 point = center.add(right.scale(x)).add(up.scale(y)).add(bulge.scale(deep));
        // Normal of the ellipsoid, its semi axes are the rim across and the bulge in depth
        double across = right.lengthSqr() * rim * rim, through = Math.max(1.0e-6, bulge.lengthSqr());
        Vec3 normal = right.scale(x / across).add(up.scale(y / across)).add(bulge.scale(deep / through));
        vertex((float) point.x, (float) point.y, (float) point.z, 0.5f + x * 0.5f, 0.5f - y * 0.5f,
                fade(color, front(normal, point)));
    }

    private void corner(Vec3 center, Vec3 right, Vec3 up, int side, int height, int color) {
        vertex((float) (center.x + right.x * side + up.x * height), (float) (center.y + right.y * side + up.y * height),
                (float) (center.z + right.z * side + up.z * height), 0.5f + side * 0.5f, 0.5f - height * 0.5f, color);
    }

    private void vertex(float x, float y, float z, float u, float v, int color) {
        buffer.addVertex(x, y, z).setUv(u, v).setColor(color);
    }

    private static int channel(float value) {
        return Math.round(Math.max(0, Math.min(1, value)) * 255);
    }

    private static int fade(int argb, float factor) {
        int alpha = Math.min(255, (int) ((argb >>> 24) * factor));
        return alpha << 24 | argb & 0xFFFFFF;
    }
}
