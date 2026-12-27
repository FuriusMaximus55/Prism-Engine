package com.furiusmax.prismengine.core;

import com.furiusmax.prismengine.core.PrismDefinition.Collide;
import com.furiusmax.prismengine.core.PrismDefinition.Layer;
import java.util.Random;

/**
 * Sprite simulation of a single layer, stored in fixed arrays so ticking does not allocate
 */
public final class SpritePool {
    public final Layer layer;
    public final double[] pos, prev;
    public final float[] vel, age;
    /** A fixed random number per sprite, available to shader graphs */
    public final float[] seed;
    /** Bit flags of each sprite: {@link #TOUCHED} and {@link #STUCK} */
    private final byte[] state;
    private static final byte TOUCHED = 1, STUCK = 2;
    private final double[] contact = new double[5];
    public int count;
    private float pending;
    /**
     * Set while the sprites live in camera space (first person)
     */
    public boolean viewSpace;
    /**
     * Frame rotating the vectors of the layer, see {@link Frame}. {@code null} keeps world axes
     */
    public float[] frame;
    /** Point sprites are pulled towards, in the space of their positions */
    public final double[] target = new double[3];
    private final double[] born = new double[3];

    /** Replaces the emission point of each new sprite */
    public interface Origins {
        /** @param out receives the position of one new sprite */
        void sample(Random random, double[] out);
    }

    public SpritePool(Layer layer, float duration) {
        this.layer = layer;
        int n = layer.capacity(duration);
        pos = new double[n * 3];
        prev = new double[n * 3];
        vel = new float[n * 3];
        age = new float[n];
        seed = new float[n];
        state = new byte[n];
    }

    /**
     * @param i index of a live sprite
     * @return the seconds that sprite lasts, between {@code lifeMin} and {@code life}
     */
    public float life(int i) {
        float min = layer.body().lifeMin();
        return min <= 0 ? layer.life() : min + (layer.life() - min) * unit(seed[i], 193.1f);
    }

    /**
     * @param i index of a live sprite
     * @return the size multiplier of that sprite
     */
    public float sizeFactor(int i) {
        float spread = layer.body().sizeRandom();
        return spread <= 0 ? 1 : 1 + spread * (unit(seed[i], 419.7f) * 2 - 1);
    }

    /**
     * @param i index of a live sprite
     * @param argb color of the sprite before its own tint
     * @return the color multiplied by the tint picked for that sprite
     */
    public int tint(int i, int argb) {
        int[] tints = layer.body().colorRandom();
        if (tints == null) return argb;
        int tint = colorAt(tints, unit(seed[i], 283.3f));
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            out |= (argb >>> shift & 255) * (tint >>> shift & 255) / 255 << shift;
        }
        return out;
    }

    /** A number from 0 to 1 derived from the seed of a sprite, independent for each salt */
    private static float unit(float seed, float salt) {
        float v = seed * salt;
        return v - (float) Math.floor(v);
    }

    /** Blocks the sprites can run into */
    public interface World {
        /**
         * @param from start of the movement, three coordinates from index {@code index}
         * @param to end of the movement
         * @param out receives the contact point, the axis of the surface hit (0 to 2) and the side of it
         *            the sprite came from ({@code 1} or {@code -1})
         * @return whether something is in the way
         */
        boolean trace(double[] from, double[] to, int index, double[] out);
    }

    /** Receives the effects started by sprites */
    public interface Events {
        void start(String prism, double x, double y, double z);
    }

    public void clear() {
        count = 0;
        pending = 0;
    }

    /**
     * Advances every live sprite and drops the expired ones
     */
    public void step(float dt) {
        step(dt, null, null);
    }

    /**
     * Like {@link #step(float)} with collisions and events
     *
     * @param world blocks to collide with, {@code null} to pass through everything
     * @param events receives the effects started by the sprites, {@code null} to ignore them
     */
    public void step(float dt, World world, Events events) {
        var physics = layer.physics();
        float keep = layer.drag() == 0 ? 1 : (float) Math.exp(-layer.drag() * dt);
        // Only sprites placed in the world can be inside a zone of slowed time
        boolean zones = layer.space() == PrismDefinition.Space.WORLD && TimeZones.active();
        float full = dt, drag = keep;
        for (int i = count - 1; i >= 0; i--) {
            float rate = zones ? TimeZones.factor(pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2]) : 1;
            float dt2 = full * rate;
            if (rate < 1) keep = layer.drag() == 0 ? 1 : (float) Math.exp(-layer.drag() * dt2);
            else keep = drag;
            age[i] += dt2;
            if (age[i] >= life(i)) {
                die(i, events);
                continue;
            }
            if ((state[i] & STUCK) != 0 || rate <= 0) {
                System.arraycopy(pos, i * 3, prev, i * 3, 3);
                continue;
            }
            for (int k = 0; k < 3; k++) {
                int j = i * 3 + k;
                prev[j] = pos[j];
                vel[j] = vel[j] * keep + layer.acceleration()[k] * dt2;
            }
            force(i, dt2);
            for (int k = 0; k < 3; k++) pos[i * 3 + k] += vel[i * 3 + k] * dt2;
            if (world != null && physics.collide() != Collide.NONE && world.trace(prev, pos, i * 3, contact)) {
                collide(i, events);
                continue;
            }
            if (layer.orbit() != 0) {
                double a = Math.toRadians(layer.orbit()) * dt2, cos = Math.cos(a), sin = Math.sin(a);
                int j = i * 3;
                double x = pos[j], z = pos[j + 2];
                pos[j] = x * cos - z * sin;
                pos[j + 2] = x * sin + z * cos;
                float vx = vel[j], vz = vel[j + 2];
                vel[j] = (float) (vx * cos - vz * sin);
                vel[j + 2] = (float) (vx * sin + vz * cos);
            }
        }
    }

    /** Turbulence and attraction of one sprite */
    private void force(int i, float dt) {
        var body = layer.body();
        int j = i * 3;
        if (body.turbulence() > 0) {
            // Each axis only depends on the other two, so the noise swirls instead of gathering sprites
            double f = 2 / body.turbulenceScale(), x = pos[j] * f, y = pos[j + 1] * f, z = pos[j + 2] * f;
            double t = age[i] + seed[i] * 2, push = body.turbulence() * dt * 0.5;
            vel[j] += (float) ((Math.sin(y * 1.1 + t * 1.7) + Math.sin(z * 0.7 - t * 2.3)) * push);
            vel[j + 1] += (float) ((Math.sin(z * 1.3 + t * 2.1) + Math.sin(x * 0.9 - t * 1.3)) * push);
            vel[j + 2] += (float) ((Math.sin(x * 1.2 + t * 1.9) + Math.sin(y * 0.8 - t * 1.1)) * push);
        }
        if (body.attract() != 0) {
            double dx = target[0] - pos[j], dy = target[1] - pos[j + 1], dz = target[2] - pos[j + 2];
            double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (length < 0.05) return;
            double pull = body.attract() * dt / length;
            vel[j] += (float) (dx * pull);
            vel[j + 1] += (float) (dy * pull);
            vel[j + 2] += (float) (dz * pull);
        }
    }

    /**
     * Spawns this tick's continuous emission plus the burst, if requested
     * <p>
     * Origins are spread between {@code from} and {@code to} so a moving anchor leaves no gaps
     *
     * @param dt seconds elapsed
     * @param burst sprites to spawn at once on top of the continuous emission
     * @param rateScale multiplier for the emission rate, {@code 0} outside of a clip
     * @param speed multiplier for the launch velocity
     * @param from emission origin on the previous tick
     * @param to emission origin on this tick
     * @param scale multiplier for positions and velocities
     * @param random randomness source
     * @param budget sprites still available under the global limit
     * @return the amount of sprites spawned
     */
    public int emit(float dt, int burst, float rateScale, float speed, double[] from, double[] to, float scale, Random random, int budget) {
        return emit(dt, burst, rateScale, speed, from, to, scale, random, budget, null);
    }

    /**
     * Like {@link #emit(float, int, float, float, double[], double[], float, Random, int)}
     *
     * @param origins picks where each sprite is born instead of {@code from} and {@code to}, may be {@code null}
     */
    public int emit(float dt, int burst, float rateScale, float speed, double[] from, double[] to, float scale,
                    Random random, int budget, Origins origins) {
        pending += layer.rate() * rateScale * dt;
        int wanted = (int) pending;
        pending -= wanted;
        wanted += burst;
        int n = Math.max(0, Math.min(wanted, Math.min(age.length - count, budget)));
        for (int s = 0; s < n; s++) {
            int i = count++;
            age[i] = 0;
            state[i] = 0;
            seed[i] = random.nextFloat();
            float along = random.nextFloat();
            double angle = random.nextFloat() * Math.PI * 2;
            float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
            float ox = layer.position()[0] + cos * layer.ring() + signed(random) * layer.spread();
            float oy = layer.position()[1] + signed(random) * layer.spread();
            float oz = layer.position()[2] + sin * layer.ring() + signed(random) * layer.spread();
            float vx = layer.velocity()[0] + cos * layer.radial() + signed(random) * layer.velocityRandom();
            float vy = layer.velocity()[1] + signed(random) * layer.velocityRandom();
            float vz = layer.velocity()[2] + sin * layer.radial() + signed(random) * layer.velocityRandom();
            if (origins != null) origins.sample(random, born);
            for (int k = 0; k < 3; k++) {
                int j = i * 3 + k;
                double origin = origins != null ? born[k] : from[k] + (to[k] - from[k]) * along;
                float offset = frame == null ? (k == 0 ? ox : k == 1 ? oy : oz) : Frame.apply(frame, k, ox, oy, oz);
                float speedAlong = frame == null ? (k == 0 ? vx : k == 1 ? vy : vz) : Frame.apply(frame, k, vx, vy, vz);
                pos[j] = origin + offset * scale;
                prev[j] = pos[j];
                vel[j] = speedAlong * scale * speed;
            }
        }
        return n;
    }

    private static float signed(Random random) {
        return random.nextFloat() * 2 - 1;
    }

    private void collide(int i, Events events) {
        var physics = layer.physics();
        int axis = (int) contact[3];
        for (int k = 0; k < 3; k++) pos[i * 3 + k] = contact[k];
        pos[i * 3 + axis] += contact[4] * 0.02;
        if ((state[i] & TOUCHED) == 0) {
            state[i] |= TOUCHED;
            if (events != null && physics.onHit() != null) {
                events.start(physics.onHit(), pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2]);
            }
        }
        switch (physics.collide()) {
            case DIE -> die(i, events);
            case STOP -> stick(i);
            case BOUNCE -> {
                for (int k = 0; k < 3; k++) vel[i * 3 + k] *= k == axis ? -physics.bounce() : 0.85f;
                // Too slow to leave the floor, let it rest instead of jittering
                if (axis == 1 && contact[4] > 0 && Math.abs(vel[i * 3 + 1]) < 1) stick(i);
            }
            case NONE -> {}
        }
    }

    private void stick(int i) {
        // The velocity is kept: stuck sprites are no longer moved, and models keep pointing the way they hit
        state[i] |= STUCK;
    }

    private void die(int i, Events events) {
        String prism = layer.physics().onDeath();
        if (events != null && prism != null) events.start(prism, pos[i * 3], pos[i * 3 + 1], pos[i * 3 + 2]);
        remove(i);
    }

    private void remove(int i) {
        int last = --count;
        if (i == last) return;
        age[i] = age[last];
        state[i] = state[last];
        seed[i] = seed[last];
        System.arraycopy(pos, last * 3, pos, i * 3, 3);
        System.arraycopy(prev, last * 3, prev, i * 3, 3);
        System.arraycopy(vel, last * 3, vel, i * 3, 3);
    }

    /**
     * Samples a color gradient
     *
     * @param c ARGB color stops, evenly spaced
     * @param t position within the gradient, from 0 to 1
     * @return the interpolated ARGB color
     */
    public static int colorAt(int[] c, float t) {
        if (c.length == 1) return c[0];
        float f = Math.max(0, Math.min(1, t)) * (c.length - 1);
        int i = Math.min((int) f, c.length - 2);
        float m = f - i;
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int a = c[i] >>> shift & 255, b = c[i + 1] >>> shift & 255;
            out |= (int) (a + (b - a) * m) << shift;
        }
        return out;
    }
}
