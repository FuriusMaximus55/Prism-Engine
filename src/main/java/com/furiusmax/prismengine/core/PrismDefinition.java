package com.furiusmax.prismengine.core;

import java.util.List;
import java.util.Map;

/**
 * Immutable, validated contents of a single {@code .prism} file
 *
 * @param duration Length of one cycle, in seconds
 * @param loop Whether the timeline restarts after {@code duration}
 * @param anchor Where the effect is placed
 * @param layers The layers making up the effect, simulated and drawn independently
 * @param bind Optional rule tying the effect to the held item, {@code null} when the file declares none
 * @param hit Optional reaction of the entities in front of the caster, {@code null} when the file declares none
 */
public record PrismDefinition(float duration, boolean loop, Anchor anchor, List<Layer> layers, Bind bind, Hit hit,
                              React react) {

    /**
     * What the surroundings do where the effect passes over them. Only visual, no block changes
     *
     * @param at seconds after the cast when the effect is released
     * @param range reach in blocks
     * @param angle half angle of the cone, in degrees
     * @param speed blocks per second of the front, delaying far reactions
     * @param max most reactions of one cast
     * @param rules what reacts to what, the first matching rule wins
     */
    public record React(float at, float range, float angle, float speed, int max, List<Rule> rules) {}

    /**
     * @param on {@code water}, {@code lava}, a block id or a block tag starting with {@code #}
     * @param prism effect played on the surface
     * @param sound sound played once per cast when something matches, {@code null} for none
     * @param burn seconds the block itself looks set alight and charred, {@code 0} not to
     * @param gap least blocks between two reactions of this rule, so large decals do not pile up
     */
    public record Rule(List<String> on, String prism, String sound, float volume, float pitch, float burn,
                       float gap) {}

    /**
     * Visual reaction of living entities reached by the effect. It does no damage
     *
     * @param prism effect attached to each entity reached
     * @param shader material put on the entity while it lasts, {@code null} for none
     * @param range reach in blocks
     * @param angle half angle of the cone, in degrees
     * @param speed blocks per second the front advances
     * @param time seconds the material stays on the entity
     */
    public record Hit(String prism, String shader, float range, float angle, float speed, float time) {}


    public enum AnchorType { WORLD, ENTITY, HAND }
    public enum Side { MAIN, OFF }
    public enum Space { LOCAL, WORLD }
    /** Axes used by the vectors of a layer: the world, the full look direction or only its heading */
    public enum Orient { NONE, LOOK, FLAT }
    public enum At { ANCHOR, FEET, BODY, TARGET }
    public enum Type {
        SPRITES, TRAIL, BEAM, MESH, SCAN, SOUND, SHAKE, FLASH, LIGHT, DISTORT, BLADE, GHOST, FOG, MARK, CAMERA, FORCE, DOMAIN, DEBRIS, CREATURE, SCREEN, SHATTER, TIME;

        /** @return whether layers of this type are drawn as geometry */
        public boolean drawn() {
            return this == SPRITES || this == TRAIL || this == BEAM || this == MESH
                    || this == BLADE || this == GHOST || this == MARK || summoned();
        }

        /** @return whether the layer is a large set piece that stays where it was cast for its whole life */
        public boolean summoned() {
            return this == DOMAIN || this == DEBRIS || this == CREATURE || this == SHATTER;
        }

        /** @return whether layers of this type always stay in the world, even in first person */
        public boolean inWorld() {
            return this == SCAN || this == SOUND || this == SHAKE || this == FLASH || this == LIGHT || this == DISTORT
                    || this == FOG || this == MARK || this == CAMERA || this == FORCE || summoned();
        }
    }
    /** What a sprite does when it touches a block */
    public enum Collide { NONE, BOUNCE, STOP, DIE }
    public enum Aim { OFFSET, LOOK }
    /** How a distort layer bends the image */
    public enum Warp { WAVE, HEAT, LENS }
    /**
     * {@code DISC}, {@code LENS} (its bulged version) and {@code BAND} (a hoop that wraps their edge) stand facing the
     * forward axis, the others lie flat
     */
    public enum Shape { RING, SPHERE, CYLINDER, DISC, LENS, BAND }
    public enum GlowRadius { TIGHT, NORMAL, WIDE }
    public enum Hold { ALWAYS, EMPTY, ITEM, BLOCK, ANY }

    /** Animatable properties. {@code X}, {@code Y} and {@code Z} are offsets, the rest multipliers */
    public enum Channel {
        RATE, SPEED, SIZE, ALPHA, X, Y, Z;

        /** @return the value of a channel without a curve */
        public float neutral() {
            return this == X || this == Y || this == Z ? 0 : 1;
        }
    }

    /**
     * Held item requirement for hand effects
     *
     * @param hold Category the held stack has to belong to. {@code ITEM} excludes block items, {@code ANY} accepts both
     * @param items Item ids or {@code #tags} to narrow the match, empty to accept the whole category
     * @param auto Whether the effect is attached to players automatically while the rule matches
     */
    public record Bind(Hold hold, List<String> items, boolean auto) {}

    /**
     * Placement of an effect
     *
     * @param type What the effect is attached to
     * @param side Which hand, only relevant for {@link AnchorType#HAND}
     * @param offset Offset in blocks, applied in world and third person
     * @param motion Velocity in blocks per second, only used by {@link AnchorType#WORLD}
     * @param firstPersonOffset Camera space fallback for when the hand is not rendered
     * @param firstPersonScale Scale applied to sizes and velocities in first person
     * @param lock Whether oriented layers keep the direction the caster was facing when the effect started
     */
    public record Anchor(AnchorType type, Side side, float[] offset, float[] motion,
                         float[] firstPersonOffset, float firstPersonScale,
                         boolean lock) {}

    /**
     * Settings only used by trail, beam and mesh layers
     */
    public record Extra(float[] width, float[] to, Aim aim, float length, int segments, float jitter,
                        float flicker, int strands, Shape shape, float[] radius, float height,
                        float spin, float scroll, float tile, float grid, Facing facing) {}

    /**
     * How a disc turns: {@code FIXED} keeps the forward axis of the layer, {@code UPRIGHT} turns around the vertical
     * axis towards the viewer, {@code CAMERA} faces the viewer from any angle, above and below included
     */
    public enum Facing { FIXED, UPRIGHT, CAMERA }

    /**
     * Settings only used by mark and camera layers
     *
     * @param fov degrees added to the field of view, negative to zoom in
     * @param roll degrees the camera leans
     * @param hitstop seconds the picture of the caster stays still
     * @param near whether everyone close feels the camera, not only the caster
     * @param grow seconds a mark takes to reach its full size
     * @param fade seconds a mark takes to disappear at the end of its life
     * @param additive whether a mark adds light instead of covering the ground
     * @param cone length and half angle in degrees of a fan shaped mark that only appears where a cone thrown from the
     *             hand meets the ground, {@code null} for an ordinary mark
     * @param on block ids or {@code #tags} a mark keeps to, those it avoids starting with {@code !}; empty for any
     */
    public record Impact(float fov, float roll, float hitstop, boolean near, float grow, float fade,
                         boolean additive, float[] cone, List<String> on, float depth, Inside inside) {}

    /** What is seen at the bottom of a mark with depth */
    public enum Inside { VOID, LAVA, WATER }

    /**
     * Settings only used by sound, shake, flash and light layers
     *
     * @param sound sound event identifier
     * @param volume playback volume next to the source
     * @param pitch playback pitch
     * @param range distance in blocks at which the sound, shake or flash fades out completely
     * @param strength degrees of camera shake
     * @param frequency oscillations per second of the shake
     * @param intensity brightness of a light
     * @param follow index of the sprite layer whose first particle carries a light, {@code -1} for none
     * @param warp kind of distortion, {@code strength} being its force
     */
    public record Fx(String sound, float volume, float pitch, float range, float strength, float frequency,
                     float intensity, int follow, Warp warp, float pitchRandom,
                     float angle, float speed, float lift,
                     float hold, float recover) {}

    /**
     * Collision and events of sprite layers
     *
     * @param bounce fraction of speed kept by a bouncing sprite
     * @param onHit effect started where a sprite first touches a block, {@code null} for none
     * @param onDeath effect started where a sprite disappears, {@code null} for none
     */
    public record Physics(Collide collide, float bounce, String onHit, String onDeath) {
        /** @return whether the sprites have to be simulated against the world */
        public boolean active() {
            return collide != Collide.NONE || onDeath != null;
        }
    }

    /**
     * Interaction with the entity carrying the effect, and forces on sprites
     *
     * @param fromBody whether sprites are born on the model of the entity
     * @param fromBurn whether sprites rise from the ground a fan shaped mark of the effect burned, while it is hot
     * @param turbulence strength of the swirling noise pushing sprites, in blocks per second squared
     * @param turbulenceScale size of the swirls in blocks
     * @param attract pull of sprites towards the emitter, negative to push them away
     * @param interval seconds between afterimages
     * @param minSpeed blocks per second the entity needs to leave afterimages
     * @param rim how much the faces of an afterimage turned to the camera fade out, from 0 to 1
     * @param base start of the blade, in pixels of the item texture
     * @param tip end of the blade, in pixels of the item texture
     * @param swing whether the blade only leaves a trail while the arm is swinging
     */
    public record Body(boolean fromBody, float turbulence, float turbulenceScale, float attract,
                       float interval, float minSpeed, float rim, float[] base, float[] tip, boolean swing, boolean fromBurn,
                       float lifeMin, float sizeRandom, int[] colorRandom, boolean pushable, Silhouette shape) {}

    /** Shape of the space a fog layer fills */
    public enum Volume { SPHERE, BOX, CYLINDER }

    /**
     * A volume of fog
     *
     * @param density how much the fog hides per block
     * @param softness part of the volume, from the surface inwards, over which it thins out
     * @param noise how broken up it is, from 0 to 1
     * @param noiseScale size of its wisps in blocks
     * @param drift blocks per second the wisps move
     * @param emission how much it shines on its own, {@code 0} being as dark as its surroundings
     * @param fade seconds it takes to appear and to clear
     */
    public record Fog(Volume volume, float density, float softness, float noise, float noiseScale, float[] drift,
                      float emission, float fade) {}

    /** How a creature moves once it has gathered */
    public enum Path { FORWARD, CIRCLE, STAY }

    /** How lifted ground is let go */
    public enum Release { FALL, SLAM, THROW, BURST }

    /**
     * Settings of creature and debris layers
     *
     * @param count points of a creature or blocks of debris
     * @param source creature: entity id, {@code self}, {@code target} or the id of an OBJ model
     * @param obj whether the source is a model rather than an entity
     * @param skin whether points take the colors of the texture of the entity
     * @param gather seconds to assemble or to rise
     * @param end debris: second it is let go; creature: seconds it takes to come apart
     * @param speed blocks per second of a moving creature or of thrown blocks
     * @param scale size of a creature
     * @param onHit effect started where a creature strikes or debris lands, may be {@code null}
     * @param onEnd effect started when the piece is over, may be {@code null}
     */
    public record Grand(int count, String source, boolean obj, boolean skin, Path path, Release release, float gather,
                        float end, float speed, float scale, String onHit, String onEnd, Style style, boolean hide) {}

    /** What the pieces of a shatter layer look like */
    public enum Style { ICE, SKIN, ASH }

    /**
     * Points a sprite layer is born from instead of its emitter
     *
     * @param text words written in the font of the game, {@code null} when it is an image
     * @param image picture whose opaque pixels are the shape
     * @param width blocks it spans
     * @param write seconds it takes to appear from left to right, {@code 0} all at once
     */
    public record Silhouette(String text, String image, float width, float write) {}

    /** Where the up axis of a model particle points */
    public enum Face { NONE, VELOCITY, LOOK }

    /**
     * Sprite sheets and 3D models of sprite layers
     *
     * @param columns frames per row of the sheet, {@code 1} for a still image
     * @param rows rows of the sheet
     * @param fps frames per second, {@code 0} to play the sheet once over the life of the particle
     * @param randomFrame whether each particle starts on its own frame
     * @param model 3D model drawn instead of a flat sprite, {@code null} for none
     * @param face what the up axis of the model follows
     * @param rotation initial pitch, yaw and roll of the model, in degrees
     * @param spin degrees per second around the axes of the model
     * @param randomRotation largest random angle added to each axis, in degrees
     * @param solid whether the particles cover what is behind instead of adding light
     * @param soft blocks over which flat particles fade where they meet a surface, {@code 0} for a hard edge
     */
    public record Art(int columns, int rows, float fps, boolean randomFrame, String model, Face face,
                      float[] rotation, float[] spin, float randomRotation, boolean solid, float soft) {
        public static final Art NONE = new Art(1, 1, 0, false, null, Face.NONE, new float[3], new float[3], 0, false, 0);

        /**
         * @param age seconds the particle has lived
         * @param life seconds it will live
         * @param seed random number of the particle, from 0 to 1
         * @return the frame of the sheet to show
         */
        public int frame(float age, float life, float seed) {
            int count = columns * rows;
            if (count <= 1) return 0;
            int start = randomFrame ? Math.min(count - 1, (int) (seed * count)) : 0;
            // A random frame without speed stays put, for variety between particles
            if (fps <= 0 && randomFrame) return start;
            int step = fps > 0 ? (int) (age * fps) : Math.min(count - 1, (int) (age / life * count));
            return (start + step) % count;
        }
    }

    /**
     * A single layer of an effect
     *
     * @param shader Shader graph material replacing the texture, {@code null} to use {@code material}
     * @param clips Emission windows as {@code [start, stop]} seconds within the cycle
     * @param bursts Extra bursts as {@code [time, count]}
     * @param curves Animated properties over the cycle
     * @param glow Bloom strength of this layer, {@code 0} disables it
     * @param glowRadius How far the bloom of this layer spreads
     * @param orient Whether {@code z} points where the caster looks
     * @param drag Fraction of speed lost per second, as an exponential rate
     * @param ground Whether the emission point is dropped onto the surface below
     */
    public record Layer(String material, String shader, Space space, float rate, int burst, float life,
                        float[] position, float spread, float[] velocity, float velocityRandom,
                        float[] acceleration, float[] size, int[] colors,
                        At at, float[][] clips, float[][] bursts, Map<Channel, Curve> curves, float ring, float radial, float orbit,
                        Type type, float glow, GlowRadius glowRadius, Extra extra,
                        Orient orient, float drag, boolean ground, Fx fx, Physics physics, Art art,
                        Body body, Fog fog, Impact impact, Grand grand) {

        /** @return whether a clip begins on the given simulation tick of the cycle */
        public boolean startsAt(int tick) {
            for (float[] clip : clips) if (tickOf(clip[0]) == tick) return true;
            return false;
        }

        /**
         * @return The maximum amount of sprites alive at once, used to allocate the pool up front
         */
        public int capacity(float duration) {
            double perCycle = (double) burst * clips.length;
            for (float[] marker : bursts) perCycle += marker[1];
            Curve rates = curves.get(Channel.RATE);
            double peak = rate * (rates == null ? 1 : rates.max());
            return (int) Math.min(4096, Math.ceil(peak * life) + perCycle * Math.ceil(life / duration) + 4);
        }

        /** @return index of the clip containing the time, {@code -1} if none does */
        public int clipAt(float time) {
            for (int i = 0; i < clips.length; i++) {
                if (time >= clips[i][0] - 1e-4f && time < clips[i][1]) return i;
            }
            return -1;
        }

        /** @return sprites to spawn at once on the given simulation tick of the cycle */
        public int burstsAt(int tick) {
            int count = 0;
            for (float[] clip : clips) if (tickOf(clip[0]) == tick) count += burst;
            for (float[] marker : bursts) if (tickOf(marker[0]) == tick) count += (int) marker[1];
            return count;
        }

        private static int tickOf(float time) {
            return (int) Math.floor(time * 20 + 1e-3f);
        }

        /** @return the value of a channel at the given time of the cycle */
        public float value(Channel channel, float time) {
            Curve curve = curves.get(channel);
            return curve == null ? channel.neutral() : curve.sample(time);
        }
    }
}
