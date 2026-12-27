package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.core.GlassDome;
import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.core.PrismDefinition.Layer;
import com.furiusmax.prismengine.core.SpritePool;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Geometry of the large set pieces: the dome of a domain, ground torn loose and creatures made of particles. All of it
 * follows from the time since the cast, nothing is simulated.
 */
final class GrandGeometry {
    private static final int RINGS = 24, SEGMENTS = 48;
    /** Part of the ending of a dome spent cracking before it bursts */
    static final float CRACKING = 0.35f;
    private static final Quaternionf SPIN = new Quaternionf();
    private static final Vector3f CORNER = new Vector3f();
    private static final List<BakedQuad> QUADS = new ArrayList<>();

    private GrandGeometry() {
    }

    /**
     * Picks the blocks a debris layer copies. The world is only read, never changed
     *
     * @param level world to look at, {@code null} in the editor, which uses sample blocks on a flat floor
     */
    static List<Summoned.Piece> gather(ClientLevel level, Vec3 origin, Layer layer, long seed) {
        Random random = new Random(seed);
        float[] radius = layer.extra().radius(), size = layer.size();
        List<Summoned.Piece> pieces = new ArrayList<>();
        java.util.Set<BlockPos> taken = new java.util.HashSet<>();
        BlockState[] samples = {Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(),
                Blocks.STONE.defaultBlockState()};
        int count = layer.grand().count();
        for (int attempt = 0; attempt < count * 3 && pieces.size() < count; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double far = radius[0] + (radius[1] - radius[0]) * Math.sqrt(random.nextDouble());
            double x = origin.x + Math.cos(angle) * far, z = origin.z + Math.sin(angle) * far;
            BlockState state;
            Vec3 home;
            float light = 1;
            if (level == null) {
                state = samples[random.nextInt(samples.length)];
                home = new Vec3(x, -0.5, z);
            } else {
                BlockPos.MutableBlockPos pos = BlockPos.containing(x, origin.y + 3, z).mutable();
                int lowest = pos.getY() - 9;
                state = null;
                for (; pos.getY() > lowest; pos.move(Direction.DOWN)) {
                    BlockState found = level.getBlockState(pos);
                    if (found.getRenderShape() == RenderShape.MODEL && found.isCollisionShapeFullBlock(level, pos)) {
                        state = found;
                        break;
                    }
                }
                if (state == null || !taken.add(pos.immutable())) continue;
                home = Vec3.atCenterOf(pos);
                light = SceneLight.at(level, pos.above(), 1);
            }
            pieces.add(new Summoned.Piece(state, home.subtract(origin),
                    size[0] + (size[1] - size[0]) * random.nextFloat() * random.nextFloat(), random.nextFloat(),
                    random.nextFloat(), light));
        }
        return pieces;
    }

    /** Sends the faces of every block of a debris layer to the vertex sink, colored per corner */
    static void debris(Summoned cast, Layer layer, float time, Vec3 eye, ColorVertex out) {
        var grand = layer.grand();
        float life = layer.life(), height = layer.extra().height(), drop = Math.min(grand.end(), life);
        ClientLevel level = Minecraft.getInstance().level;
        for (Summoned.Piece piece : cast.pieces()) {
            float delay = piece.delay() * grand.gather() * 0.6f;
            if (time <= delay) continue;
            float held = Math.min(time, drop);
            float rise = smooth((held - delay) / grand.gather());
            float turn = (float) Math.toRadians(layer.extra().spin()) * Math.max(0, held - grand.gather() * 0.5f)
                    * (0.7f + 0.6f * piece.seed());
            double cos = Math.cos(turn), sin = Math.sin(turn);
            Vec3 home = piece.home();
            double x = home.x * cos - home.z * sin, z = home.x * sin + home.z * cos;
            double y = home.y + rise * height * (0.45 + piece.seed()) + Math.sin(held * 2.2 + piece.seed() * 9) * 0.12 * rise;
            // Lifted blocks break into smaller lumps
            float size = 1 + (piece.size() - 1) * rise;
            float since = time - drop;
            if (since > 0) {
                float[] f = cast.frame();
                switch (grand.release()) {
                    case FALL, SLAM -> y -= (grand.release() == PrismDefinition.Release.SLAM ? 45 : 12) * since * since;
                    case BURST -> {
                        double out2 = Math.max(0.3, Math.hypot(x, z));
                        double push = grand.speed() * 0.6 * since * (0.6 + piece.seed() * 0.8);
                        x += x / out2 * push;
                        z += z / out2 * push;
                        y += 5 * since - 12 * since * since;
                    }
                    case THROW -> {
                        float wait = Math.max(0, since - piece.delay() * 0.6f);
                        double push = grand.speed() * wait;
                        x += f[6] * push;
                        y += f[7] * push - 2 * wait * wait;
                        z += f[8] * push;
                    }
                }
                // Back in its hole it sinks away
                if (grand.release() != PrismDefinition.Release.THROW && y < home.y) {
                    size *= Math.max(0, 1 - (float) (home.y - y) * 1.5f);
                    y = home.y;
                }
            }
            size *= Math.min(1, (life - time) / 0.35f);
            if (size <= 0.02f) continue;
            float tumble = rise * (held - delay) + Math.max(0, since) * 3;
            SPIN.identity().rotateAxis(tumble * (0.4f + piece.seed() * 0.9f),
                    piece.seed() - 0.5f, piece.delay(), 0.5f - piece.delay() * piece.seed());
            cube(piece, level, cast.origin(), (float) (cast.origin().x + x - eye.x), (float) (cast.origin().y + y - eye.y),
                    (float) (cast.origin().z + z - eye.z), size, out);
        }
    }

    private static void cube(Summoned.Piece piece, ClientLevel level, Vec3 origin, float cx, float cy, float cz, float size,
                             ColorVertex out) {
        BlockState state = piece.state();
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        RandomSource random = RandomSource.create(42);
        QUADS.clear();
        for (Direction side : Direction.values()) {
            random.setSeed(42);
            QUADS.addAll(model.getQuads(state, side, random, ModelData.EMPTY, null));
        }
        random.setSeed(42);
        QUADS.addAll(model.getQuads(state, null, random, ModelData.EMPTY, null));
        BlockPos at = level == null ? null : BlockPos.containing(origin.add(piece.home()));
        for (BakedQuad quad : QUADS) {
            int tint = quad.isTinted()
                    ? Minecraft.getInstance().getBlockColors().getColor(state, level, at, quad.getTintIndex()) : -1;
            float shade = switch (quad.getDirection()) {
                case UP -> 1;
                case DOWN -> 0.55f;
                case NORTH, SOUTH -> 0.8f;
                case EAST, WEST -> 0.65f;
            } * piece.light();
            int color = 0xFF000000 | (int) ((tint >> 16 & 255) * shade) << 16 | (int) ((tint >> 8 & 255) * shade) << 8
                    | (int) ((tint & 255) * shade);
            int[] data = quad.getVertices();
            int stride = data.length / 4;
            for (int i = 0; i < 4; i++) {
                int o = i * stride;
                CORNER.set(Float.intBitsToFloat(data[o]) - 0.5f, Float.intBitsToFloat(data[o + 1]) - 0.5f,
                        Float.intBitsToFloat(data[o + 2]) - 0.5f).mul(size).rotate(SPIN);
                out.put(cx + CORNER.x, cy + CORNER.y, cz + CORNER.z, Float.intBitsToFloat(data[o + 4]),
                        Float.intBitsToFloat(data[o + 5]), color);
            }
        }
    }

    /**
     * The dome of a domain. Its material reads the place on the sphere from the texture coordinates, {@code u} being
     * offset by two while the camera is inside. At the end of its life it cracks and bursts like glass
     */
    static void dome(Summoned cast, Layer layer, float time, Vec3 eye, ColorVertex out) {
        var impact = layer.impact();
        float grow = Math.min(1, time / impact.grow());
        // Overshoots a little, then settles
        float eased = grow - 1;
        float radius = layer.extra().radius()[0] * (1 + eased * eased * (2.7f * eased + 1.7f));
        float ending = Math.max(0, (time - (layer.life() - impact.fade())) / impact.fade());
        if (radius <= 0.05f || ending >= 1) return;
        double ox = cast.origin().x - eye.x, oy = cast.origin().y - eye.y, oz = cast.origin().z - eye.z;
        boolean inside = ox * ox + oy * oy + oz * oz < radius * radius;
        int color = layer.colors()[0];
        // The first part of the ending only cracks it
        float broken = (ending - CRACKING) / (1 - CRACKING);
        GlassDome.Sink glass = (x, y, z, u, alpha) -> out.put((float) ox + x, (float) oy + y, (float) oz + z, u, 0,
                color & 0xFFFFFF | (int) ((color >>> 24) * alpha) << 24);
        if (broken > 0) {
            GlassDome.shards(broken, radius, glass);
            return;
        }
        float within = inside ? 2 : 0;
        for (int ring = 0; ring < RINGS; ring++) {
            for (int segment = 0; segment < SEGMENTS; segment++) {
                for (int corner = 0; corner < 4; corner++) {
                    float cu = (segment + (corner == 1 || corner == 2 ? 1 : 0)) / (float) SEGMENTS;
                    float cv = (ring + (corner >= 2 ? 1 : 0)) / (float) RINGS;
                    double lat = (cv - 0.5) * Math.PI, lon = cu * Math.PI * 2;
                    out.put((float) (ox + Math.cos(lat) * Math.cos(lon) * radius),
                            (float) (oy + Math.sin(lat) * radius),
                            (float) (oz + Math.cos(lat) * Math.sin(lon) * radius), cu + within, cv, color);
                }
            }
        }
        if (ending > 0) GlassDome.cracks(Math.min(1, ending / CRACKING * 1.1f), radius, inside, glass);
    }

    /**
     * Adds the sprites of a creature: scattered points gathering over the surface of a model, moving with it, then
     * drifting apart. Each one leaves a fainter echo slightly behind while the creature travels
     */
    static void creature(PrismInstance instance, Summoned cast, Layer layer, float time, Vec3 eye,
                         InstanceData out) {
        var grand = layer.grand();
        float life = layer.life();
        if (time >= life) return;
        CreatureModel.Points shape = CreatureModel.points(instance, grand, time);
        if (shape == null) return;
        float apart = Math.max(0, (time - (life - grand.end())) / grand.end());
        // Having struck something it stops there and bursts apart quickly
        float until = time;
        if (cast.hit >= 0) {
            apart = Math.max(apart, (time - cast.hit) / 0.5f);
            until = Math.min(time, cast.hit);
        }
        if (apart >= 1) return;
        boolean moving = time > grand.gather() && grand.path() != PrismDefinition.Path.STAY;
        float[] root = new float[6], echo = new float[6];
        root(instance, cast, layer, until, root);
        root(instance, cast, layer, until - 0.09f, echo);
        float half = layer.size()[0] * 0.5f;
        float grow = Math.min(1, (life - time) / 0.3f);
        for (int copy = moving ? 1 : 0; copy >= 0; copy--) {
            float[] at = copy == 0 ? root : echo;
            float when = time - copy * 0.09f;
            for (int i = 0; i < shape.count; i++) {
                if (copy == 1 && i % 2 != 0) continue;
                float chance = hash(i), other = hash(i + 7919), third = hash(i + 104729);
                float x = shape.xyz[i * 3] * grand.scale(), y = shape.xyz[i * 3 + 1] * grand.scale(),
                        z = shape.xyz[i * 3 + 2] * grand.scale();
                double px = at[0] + at[3] * z + at[5] * x, py = at[1] + y, pz = at[2] + at[5] * z - at[3] * x;
                float joined = smooth((when - chance * grand.gather() * 0.45f) / (grand.gather() * 0.55f));
                if (joined < 1) {
                    float far = 1 - joined;
                    double swirl = other * 6.2832 + when * 5;
                    double reach = 1.5 + third * 3;
                    px = px * joined + (cast.origin().x + Math.cos(swirl) * reach) * far;
                    py = py * joined + (cast.origin().y + chance * 2.5) * far + Math.sin(joined * Math.PI) * other;
                    pz = pz * joined + (cast.origin().z + Math.sin(swirl) * reach) * far;
                }
                float alpha = Math.min(1, when / 0.2f) * grow;
                if (apart > 0) {
                    px += (chance - 0.5) * apart * 4;
                    py += (other * 2 - 0.4) * apart * 2;
                    pz += (third - 0.5) * apart * 4;
                    alpha *= 1 - apart * apart;
                }
                // Real colors of the skin, or the gradient from top to bottom shaded by it
                int color;
                if (grand.skin() && shape.color[i] != 0) {
                    color = shape.color[i];
                } else {
                    color = SpritePool.colorAt(layer.colors(), Math.min(1, shape.height[i] + apart * 0.5f));
                    color = shade(color, 0.45f + 0.85f * shape.light[i]);
                }
                float flicker = 0.8f + 0.2f * (float) Math.sin(when * 14 + chance * 40);
                int a = (int) ((color >>> 24) * alpha * (copy == 0 ? flicker : 0.3f));
                out.next(PrismInstancer.SPRITE_STRIDE);
                out.put((float) (px - eye.x), (float) (py - eye.y), (float) (pz - eye.z),
                        half * (0.7f + 0.6f * third) * (copy == 0 ? 1 : 0.8f));
                out.color(color & 0xFFFFFF | a << 24);
                out.particle(Math.min(1, time / life), chance, 0);
            }
        }
    }

    private static int shade(int argb, float factor) {
        int r = Math.min(255, (int) ((argb >> 16 & 255) * factor)), g = Math.min(255, (int) ((argb >> 8 & 255) * factor)),
                b = Math.min(255, (int) ((argb & 255) * factor));
        return argb & 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** Position of the creature and, in the last three places, its flat heading */
    static void root(PrismInstance instance, Summoned cast, Layer layer, float time, float[] out) {
        var grand = layer.grand();
        float travel = Math.max(0, time - grand.gather());
        float[] f = cast.frame();
        double flat = Math.max(1e-4, Math.hypot(f[6], f[8]));
        double fx = f[6] / flat, fz = f[8] / flat;
        double x = cast.origin().x, y = cast.origin().y, z = cast.origin().z;
        float height = layer.extra().height();
        if (grand.path() == PrismDefinition.Path.CIRCLE) {
            double radius = Math.max(1, layer.extra().radius()[0]);
            double angle = Math.atan2(fz, fx) + travel * grand.speed() / radius;
            x += Math.cos(angle) * radius;
            z += Math.sin(angle) * radius;
            fx = -Math.sin(angle);
            fz = Math.cos(angle);
            y += height + Math.sin(time * 1.7) * 0.4;
        } else {
            // Starts ahead of the caster, so it does not gather inside their head
            double ahead = 2.5 + (grand.path() == PrismDefinition.Path.FORWARD ? travel * grand.speed() : 0);
            x += fx * ahead;
            z += fz * ahead;
            y += height + f[7] / flat * travel * grand.speed();
            // Without a height they run along the ground
            if (height <= 0.01f) {
                double floor = instance.floor(new Vec3(x, cast.origin().y + 1, z));
                y = Double.isNaN(floor) ? cast.origin().y : floor;
            }
        }
        out[0] = (float) x;
        out[1] = (float) y;
        out[2] = (float) z;
        out[3] = (float) fx;
        out[4] = 0;
        out[5] = (float) fz;
    }

    /** Receives one vertex, already relative to the camera */
    interface ColorVertex {
        void put(float x, float y, float z, float u, float v, int argb);
    }

    private static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    private static float hash(int i) {
        int h = i * 0x9E3779B1;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return (h >>> 8) / (float) (1 << 24);
    }
}
