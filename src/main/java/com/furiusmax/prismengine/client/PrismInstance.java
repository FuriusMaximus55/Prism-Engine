package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.client.shader.ScreenEffects;
import com.furiusmax.prismengine.core.TimeZones;
import com.furiusmax.prismengine.core.Gust;
import com.furiusmax.prismengine.core.ConeBurn;
import java.util.Map;
import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;
import com.furiusmax.prismengine.client.anim.PlayerAnimations;
import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.core.Frame;
import com.furiusmax.prismengine.core.Quality;
import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.core.PrismDefinition.*;
import com.furiusmax.prismengine.core.SpritePool;
import java.util.Random;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import com.furiusmax.prismengine.core.DummyRig;
import com.furiusmax.prismengine.core.PrismCast;
import net.minecraft.world.level.ClipContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A running effect. Simulated at tick rate and interpolated while drawing
 */
public final class PrismInstance {
    static final float DT = 1f / 20;
    private static final double[] ZERO = new double[3];

    public final ResourceLocation id;
    final Entity entity;
    private final AnchorType mode;
    private final Vec3 start;
    private final Random random = new Random();

    PrismDefinition definition;
    /** The file as loaded, {@code definition} is this with the cast applied */
    private PrismDefinition base;
    PrismCast cast = PrismCast.NONE;
    /** How many events led to this effect, to stop effects starting each other forever */
    int depth;
    /** Set on effects started by events, which never loop */
    boolean once;
    /** Set on previews that show the mannequin, hand effects then start at its hand */
    private boolean dummy;
    /** Set while the editor catches up its preview, so sounds are not replayed */
    private boolean muted;
    private int events;
    private final double[] from = new double[3], to = new double[3];
    /** Entities already reached by the {@code hit} block */
    final java.util.Set<Integer> reached = new java.util.HashSet<>();
    /** Set for editor previews, which run outside of the library and of any world */
    private PrismDefinition fixed;
    private boolean swinging;
    private float startTime;
    SpritePool[] pools = new SpritePool[0];
    AABB bounds;
    boolean firstPerson;
    /**
     * Emission points of the previous and current tick, indexed by {@link At}
     */
    private final Vec3[] previous = new Vec3[At.values().length],
            current = new Vec3[At.values().length];
    float time, age;
    /**
     * Point history of each trail layer, {@code null} for other layer types
     */
    Trail[] trails = new Trail[0];
    final long seed = random.nextLong();
    /** Heading of the caster when a world effect was started */
    private float castYaw, castPitch;
    /** Hand position in the world, kept in first person for layers that leave the camera */
    private Vec3 previousHand, currentHand;
    /** Where each emission point was when a locked cast left the caster, {@code null} until then */
    private Vec3[] released;
    private boolean releasedInFirstPerson;
    /** Reactions of the surroundings still waiting for the front of the effect to reach them */
    private final List<PrismReactions.Spot> reactions = new ArrayList<>();
    private boolean reacted;
    private boolean aimTaken;
    /** Eyes of the caster when the effect started, where a locked cast comes from even if they move away */
    private Vec3 castOrigin;
    /** Center of each scan layer, fixed while its wave travels */
    private Vec3[] waves;
    /** Recent positions of the blade of each blade layer */
    Blade[] blades = new Blade[0];
    /** Decals of each mark layer, oldest first. They keep the effect alive until they are gone */
    List<GroundMark>[] marks;
    /** Latest cast of each domain, debris or creature layer, {@code null} until it starts */
    Summoned[] summoned = new Summoned[0];
    /** Ground burned by the latest fan shaped mark, {@code null} until there is one */
    private Burn burn;

    /**
     * @param apex feet of the caster when it was thrown
     * @param heading radians of the fan around the vertical axis
     * @param near closest burned distance
     * @param far farthest burned distance
     * @param half half angle of the fan in radians
     * @param born age of the effect when it appeared
     * @param life seconds the mark stays
     */
    private record Burn(Vec3 apex, double heading, double near, double far, double half, float born, float life) {}
    /** Afterimages of each ghost layer, oldest first */
    Ghosts[] ghosts = new Ghosts[0];
    private final double[] emitFrom = new double[3];
    /** Position given by a projectile, replaces the one of the file and keeps the effect looping */
    private Vec3 flight;
    private float stoppedAt = -1;
    /** Position within the timeline when it stopped */
    private float stoppedCycle;
    private boolean stopped;

    PrismInstance(ResourceLocation id, AnchorType mode, Vec3 start, Entity entity) {
        this.id = id;
        this.mode = mode;
        this.start = start;
        this.entity = entity;
        Vec3 origin = entity != null ? entity.position() : start;
        this.bounds = new AABB(origin, origin).inflate(2);
        var player = entity == null && id != null ? Minecraft.getInstance().player : null;
        if (player != null) {
            castYaw = player.getYRot();
            castPitch = player.getXRot();
        }
    }

    /** Network id of the entity this effect is aimed at, {@code -1} for none */
    private int targetId = -1;
    /** Last place the target was seen, so the effect stays there if it goes away */
    private Vec3 targetPos;

    /** @param id network id of the entity to aim at, {@code -1} for none */
    void targetId(int id) {
        targetId = id;
    }

    /**
     * Aims the effect at an entity, see {@code PrismEffects.link} for what that changes
     *
     * @param target entity to aim at, {@code null} for none
     * @return this effect
     */
    public PrismInstance target(Entity target) {
        targetId = target == null ? -1 : target.getId();
        targetPos = null;
        return this;
    }

    /** @return the middle of the target, {@code null} if the effect is not aimed at anything */
    /** @return the entity the effect is aimed at, {@code null} if none */
    Entity targetEntity() {
        var level = Minecraft.getInstance().level;
        return targetId >= 0 && level != null ? level.getEntity(targetId) : null;
    }

    private Vec3 targetPoint(float partial) {
        if (targetId >= 0) {
            var level = Minecraft.getInstance().level;
            Entity target = level == null ? null : level.getEntity(targetId);
            if (target != null && !target.isRemoved()) {
                targetPos = target.getPosition(partial).add(0, target.getBbHeight() * 0.5, 0);
            }
        }
        return targetPos;
    }

    /** @return the point of a layer {@code at: "target"} of an effect that is aimed at nothing */
    private Vec3 ahead() {
        if (entity == null) return start;
        // Looking it up costs a ray, only worth it if something is drawn there
        boolean used = false;
        for (var layer : definition.layers()) used |= layer.at() == At.TARGET;
        if (!used) return entity.position();
        return entity.pick(16, 1, false).getLocation();
    }

    /** Places the anchors of a preview in the scene of an editor */
    public interface PreviewAnchor {
        /**
         * @param seconds time within the cycle
         * @return the point before the offset of the effect is added
         */
        Vec3 point(At at, Anchor anchor, double seconds);
    }

    private PreviewAnchor previewAnchor;

    public void previewAnchor(PreviewAnchor anchor) {
        previewAnchor = anchor;
    }

    /** @return the second of the cycle a preview is showing */
    public double previewSeconds(float partial) {
        return definition == null ? 0 : cycleTime(partial);
    }

    public void dummy(boolean dummy) {
        this.dummy = dummy;
    }

    /** @return angle of the arm of the mannequin at this point of the timeline */
    public float dummyArm(float partial) {
        return definition == null ? 0 : DummyRig.armAngle(cycleTime(partial), definition.duration());
    }

    /** @return how far the preview has moved from the origin, when it swings in a circle */
    public Vec3 swing(float partial) {
        if (!swinging) return Vec3.ZERO;
        float at = age - DT + partial * DT;
        return new Vec3(Math.cos(at * 5) * 1.2, 0, Math.sin(at * 5) * 1.2);
    }

    /** @return whether the effect comes out of the left hand */
    public boolean leftHanded() {
        return definition != null && definition.anchor().side() != Side.MAIN;
    }

    /** @param muted whether sound layers stay silent */
    public void mute(boolean muted) {
        this.muted = muted;
    }

    /**
     * Stops emitting. Live sprites and trails still play out
     */
    public void stop() {
        stopped = true;
    }

    /**
     * @param definition effect to preview, placed around the origin
     * @param swinging whether the anchor moves in a circle, so trails become visible
     * @param startTime seconds into the timeline at which the simulation begins
     * @return an instance ticked by its caller instead of {@link PrismManager}
     */
    public static PrismInstance preview(PrismDefinition definition, boolean swinging, float startTime) {
        PrismInstance instance = new PrismInstance(null, AnchorType.WORLD, Vec3.ZERO, null);
        instance.fixed = definition;
        instance.swinging = swinging;
        instance.startTime = instance.age = startTime;
        return instance;
    }

    /** @return whether this is an editor preview, which has no world around it */
    boolean preview() {
        return fixed != null;
    }

    /** @return the direction models facing {@code look} point to, in the space of the pool */
    Vec3 facing(SpritePool pool) {
        if (pool.viewSpace) return new Vec3(0, 0, -1);
        if (fixed != null) return new Vec3(0, 0, 1);
        if (entity != null) return aim();
        float[] f = Frame.look(castYaw, castPitch, new float[9]);
        return new Vec3(f[6], f[7], f[8]);
    }

    /** @return fraction of the particles to emit, editor previews always show them all */
    /** Looks for what the cast passes over once it is released, and sets each reaction off as the front gets there */
    private void react() {
        PrismDefinition.React react = definition.react();
        // Effects spawned by reactions or events never react themselves, which would chain forever
        if (react != null && !reacted && !stopped && fixed == null && depth == 0 && entity != null
                && time >= react.at()) {
            reacted = true;
            PrismReactions.plan(entity, reachOrigin(), castYaw, castPitch, react, age, reactions);
        }
        for (int i = reactions.size() - 1; i >= 0; i--) {
            PrismReactions.Spot spot = reactions.get(i);
            if (age < spot.due()) continue;
            reactions.remove(i);
            // They keep the size of the cast but not its color, steam stays white whatever the fire looks like
            PrismReactions.play(spot, castYaw, PrismCast.scaled(cast.scale()), depth + 1, muted);
        }
    }

    private float density() {
        if (fixed != null) return 1;
        float quality = PrismConfig.QUALITY.get().density;
        Entity viewer = Minecraft.getInstance().player;
        if (firstPerson || viewer == null) return quality;
        return quality * Quality.falloff(Math.sqrt(viewer.position().distanceToSqr(current[0])));
    }

    /** Starts the wave of a force layer, aimed where the effect looks */
    private void gust(SpritePool pool) {
        Vec3 apex = emitter(pool, 1, 1), aim = facing(pool);
        var fx = pool.layer.fx();
        PrismWind.blow(new Gust(apex.x, apex.y, apex.z, aim.x, aim.y, aim.z, fx.range(), fx.angle(), fx.speed(),
                fx.strength(), fx.lift(), fx.hold(), fx.recover()), this);
    }

    /** @return the entity carrying the effect, {@code null} for one placed in the world */
    Entity entity() {
        return entity;
    }

    /** Moves the effect along with a projectile */
    void fly(Vec3 position, Vec3 velocity) {
        flight = position;
        if (velocity.lengthSqr() > 1e-6) {
            Vec3 heading = velocity.normalize();
            castYaw = (float) Math.toDegrees(Math.atan2(-heading.x, heading.z));
            castPitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(heading.y, -1, 1)));
            aimTaken = true;
        }
    }

    boolean stopped() {
        return stopped;
    }

    /** @return the direction the effect is heading */
    Vec3 aim() {
        if (!definition.anchor().lock()) return entity.getViewVector(1);
        float[] f = Frame.look(castYaw, castPitch, new float[9]);
        return new Vec3(f[6], f[7], f[8]);
    }

    /**
     * Resumes an effect started earlier on the server
     *
     * @param yaw heading when it was cast
     * @param pitch elevation when it was cast
     * @param seconds time it has been running
     * @param cycle position within the timeline
     */
    void resume(float yaw, float pitch, float seconds, float cycle) {
        castYaw = yaw;
        castPitch = pitch;
        aimTaken = true;
        age = seconds;
        startTime = cycle;
    }

    /** @return seconds since it stopped, negative while it is running */
    float sinceStopped(float partial) {
        return stopped && stoppedAt >= 0 ? age - stoppedAt + partial * DT : -1;
    }

    float stoppedCycle() {
        return stoppedCycle;
    }

    /** @return center of the wave of a distort layer, also while it travels after the effect stopped */
    Vec3 center(int layer) {
        return waves[layer];
    }

    /** @return center of the wave of a scan layer, {@code null} while it is not travelling */
    Vec3 wave(int layer) {
        return stopped ? null : waves[layer];
    }

    /** @return particles alive right now */
    public int sprites() {
        int n = 0;
        for (SpritePool pool : pools) n += pool.count;
        return n;
    }

    /**
     * @return {@code false} once the instance can be discarded
     */
    public boolean tick(int budget) {
        PrismDefinition next = fixed != null ? fixed : PrismLibrary.INSTANCE.get(id);
        if (next == null) return false;
        if (next != base) {
            base = next;
            rebuild(cast.apply(next));
        }
        events = 0;
        if (entity != null && entity.isRemoved()) stopped = true;
        if (mode == AnchorType.HAND && entity instanceof LivingEntity living
                && !HeldItems.matches(living, definition)) stopped = true;

        if (castOrigin == null && entity != null) castOrigin = entity.getEyePosition();
        if (!aimTaken && entity != null) {
            aimTaken = true;
            castYaw = entity.getViewYRot(1);
            castPitch = entity.getViewXRot(1);
        }

        Minecraft mc = Minecraft.getInstance();
        boolean nowFirstPerson = mode == AnchorType.HAND && entity == mc.player
                && mc.options.getCameraType().isFirstPerson()
                // While the arms are animated the hand is the one of the player model, out in the world
                && (mc.player == null || !PlayerAnimations.drawsFirstPerson(mc.player, arm(mc.player)));
        boolean switched = nowFirstPerson != firstPerson || current[0] == null;
        firstPerson = nowFirstPerson;
        for (At at : At.values()) {
            int k = at.ordinal();
            Vec3 point = computePoint(at);
            previous[k] = switched ? point : current[k];
            current[k] = point;
        }
        if (firstPerson) {
            Vec3 point = handInWorld();
            previousHand = switched || currentHand == null ? point : currentHand;
            currentHand = point;
        }
        if (released == null && definition.anchor().lock() && entity != null && fixed == null && flight == null) {
            releasedInFirstPerson = firstPerson;
            released = current.clone();
            if (firstPerson) released[At.ANCHOR.ordinal()] = currentHand;
        }
        if (switched) {
            // What already flies in the world stays there, only what lived on the screen is dropped
            for (SpritePool pool : pools) {
                if (pool.viewSpace || firstPerson && !leavesCamera(pool.layer) && !detached(pool.layer)) pool.clear();
            }
            for (Trail trail : trails) if (trail != null) trail.clear();
            for (Blade blade : blades) if (blade != null) blade.clear();
        }
        react();
        age += DT;

        double minX = current[0].x, minY = current[0].y, minZ = current[0].z;
        if (firstPerson) {
            minX = current[1].x;
            minY = current[1].y;
            minZ = current[1].z;
        }
        double maxX = minX, maxY = minY, maxZ = minZ, pad = 1;
        int alive = 0;
        for (SpritePool pool : pools) {
            Layer layer = pool.layer;
            pool.viewSpace = firstPerson && layer.at() == At.ANCHOR && !leavesCamera(layer) && !detached(layer)
                    && !layer.type().inWorld() && !layer.body().fromBody() && !layer.body().fromBurn()
                    && layer.type() != Type.GHOST
                    // A beam to an enemy has its far end out in the world
                    && !(layer.type() == Type.BEAM && targetId >= 0);
            pool.frame = frame(layer, pool.viewSpace);
            if (layer.body().attract() != 0) attractor(pool);
            if (!stopped && entity != null) {
                if (layer.body().fromBody() || layer.type() == Type.GHOST) BodyCapture.wantBody(entity);
                if (layer.type() == Type.BLADE) BodyCapture.wantItem(entity);
            }
            if (layer.physics().active()) pool.step(DT, this::trace, this::event);
            else pool.step(DT);
            if (layer.type() == Type.FORCE && !stopped && fixed == null && layer.startsAt(Math.round(time * 20))) gust(pool);

            int k = layer.at().ordinal();
            boolean world = layer.space() == Space.WORLD;
            float scale = scale(pool);
            if (!stopped && layer.type() == Type.SPRITES) {
                boolean inClip = layer.clipAt(time) >= 0;
                int burst = layer.burstsAt(Math.round(time * 20));
                if ((inClip || burst > 0) && fastEnough(layer) && !layer.body().fromBurn()) {
                    boolean hand = firstPerson && !pool.viewSpace && layer.at() == At.ANCHOR;
                    Vec3 left = leftAt(pool);
                    Vec3 was = left != null ? left : hand ? previousHand : previous[k];
                    Vec3 is = left != null ? left : hand ? currentHand : current[k];
                    double[] from = world ? moved(pool, was, Math.max(0, time - DT), scale) : ZERO;
                    double[] to = world ? moved(pool, is, time, scale) : ZERO;
                    if (!world || !layer.ground() || touchesGround(layer, to)) {
                        if (world && Double.isNaN(from[1])) from[1] = to[1];
                        float density = density();
                        budget -= pool.emit(DT, Quality.thin(burst, density),
                                inClip ? layer.value(Channel.RATE, time) * density : 0,
                                layer.value(Channel.SPEED, time), from, to, scale, random, budget,
                                layer.body().shape() != null ? shapeOrigins(pool, to)
                                        : layer.body().fromBody() ? this::onBody : null);
                    }
                }
            }
            if (layer.body().fromBurn() && burn != null) {
                // Fewer as the ground cools
                float heat = 1 - (age - burn.born()) / (burn.life() * 0.8f);
                if (heat > 0 && age - burn.born() >= layer.clips()[0][0]) {
                    float density = density();
                    budget -= pool.emit(DT, 0, heat * density, 1, ZERO, ZERO, 1, random,
                            budget, this::onBurn);
                }
            }
            alive += pool.count;
            if (pool.viewSpace) continue;

            pad = Math.max(pad, Math.max(layer.size()[0], layer.size()[1]));
            for (int i = 0; i < pool.count; i++) {
                double x = pool.pos[i * 3], y = pool.pos[i * 3 + 1], z = pool.pos[i * 3 + 2];
                if (!world) {
                    Vec3 origin = point(pool).add(shift(pool, time, 1));
                    x += origin.x;
                    y += origin.y;
                    z += origin.z;
                }
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
            }
        }
        // Sprites parted by a gust are drawn away from where they are
        if (!PrismWind.BLOWING.isEmpty()) pad += 4;
        bounds = new AABB(minX, minY, minZ, maxX, maxY, maxZ).inflate(pad);
        // Beams reach all the way to the target, the effect must not be culled while that end is in view
        Vec3 aimed = targetPoint(1);
        if (aimed != null) bounds = bounds.minmax(new AABB(aimed, aimed).inflate(1));
        for (int i = 0; i < pools.length; i++) {
            Layer layer = pools[i].layer;
            boolean wave = layer.type() == Type.DISTORT && layer.fx().warp() == Warp.WAVE;
            if (layer.type() != Type.SCAN && !wave) continue;
            float since = time - layer.clips()[0][0];
            if (since < -1e-4f || since >= layer.life()) waves[i] = null;
            else if (!stopped && (waves[i] == null || since < DT)) waves[i] = emitter(pools[i], 1, 1);
        }

        if (!stopped) {
            int now = Math.round(time * 20);
            for (int i = 0; i < pools.length; i++) {
                SpritePool pool = pools[i];
                Type type = pool.layer.type();
                if (type.summoned()) {
                    if (pool.layer.startsAt(now)) summon(i);
                } else if (type == Type.MARK) {
                    if (pool.layer.startsAt(now)) mark(i);
                } else if (type == Type.TIME) {
                    Layer layer = pool.layer;
                    float since = time - layer.clips()[0][0];
                    if (since >= 0 && since < layer.life()) {
                        Vec3 middle = emitter(pool, 1, 1);
                        TimeZones.keep(pool, middle.x, middle.y, middle.z, layer.extra().radius()[0],
                                layer.grand().speed());
                    }
                } else if (type == Type.SCREEN) {
                    Layer layer = pool.layer;
                    float since = time - layer.clips()[0][0];
                    boolean on = layer.clipAt(time) >= 0 || since >= 0 && since < layer.life();
                    Entity viewer = mc.cameraEntity;
                    if (on && !muted && fixed == null && viewer != null
                            && emitter(pool, 1, 1).distanceTo(viewer.position()) <= layer.fx().range()) {
                        ScreenEffects.pulse(ResourceLocation.parse(layer.shader()));
                    }
                } else if (!muted && (type == Type.SOUND || type == Type.SHAKE || type == Type.FLASH
                        || type == Type.CAMERA) && pool.layer.startsAt(now)) {
                    PrismFeedback.trigger(pool.layer, time, fixed != null ? null : emitter(pool, 1, 1),
                            fixed == null && entity != null && entity == mc.player);
                }
            }
        }
        for (int i = 0; i < pools.length; i++) {
            if (marks[i] == null) continue;
            float life = pools[i].layer.life(), reach = reach(pools[i].layer);
            marks[i].removeIf(m -> age - m.born >= life);
            for (GroundMark m : marks[i]) {
                bounds = bounds.minmax(new AABB(m.x, m.y - 8, m.z, m.x, m.y + 2, m.z).inflate(reach, 0, reach));
            }
        }

        float trailLife = 0;
        for (int i = 0; i < summoned.length; i++) {
            Summoned cast = summoned[i];
            if (cast == null) continue;
            Layer layer = pools[i].layer;
            if (!stopped) announce(cast, layer);
            if (cast.shatter != null && layer.grand().hide() && cast.shatter.entity() >= 0) {
                HiddenEntities.hide(cast.shatter.entity());
            }
            boolean struck = cast.hit >= 0 && age - cast.born() > cast.hit + 0.5f;
            if (struck || age - cast.born() >= layer.life()) {
                if (layer.type() != Type.DOMAIN && !struck) start(layer.grand().onEnd(), cast.last);
                summoned[i] = null;
                continue;
            }
            // Outlives the timeline of the effect
            alive++;
            double reach = Math.max(layer.extra().radius()[0], layer.extra().radius()[1]) * 1.6;
            if (layer.type() == Type.SHATTER) reach += layer.grand().speed() + layer.grand().end()
                    + 6 * layer.grand().scale();
            if (layer.type() == Type.CREATURE) reach += layer.grand().speed() * layer.life() + 6 * layer.grand().scale();
            if (layer.type() == Type.DEBRIS) reach += layer.grand().speed() * Math.max(0, layer.life() - layer.grand().end());
            bounds = bounds.minmax(new AABB(cast.origin(), cast.origin()).inflate(reach + 2));
        }
        for (SpritePool pool : pools) {
            Layer layer = pool.layer;
            Extra extra = layer.extra();
            // Fog needs a moment to clear
            if (layer.type() == Type.FOG) trailLife = Math.max(trailLife, layer.fog().fade());
            if (layer.type() == Type.TRAIL || layer.type() == Type.BLADE || layer.type() == Type.GHOST
                    || layer.type() == Type.MARK
                    || layer.type() == Type.DISTORT && layer.fx().warp() == Warp.WAVE) {
                trailLife = Math.max(trailLife, layer.life());
            }
            if (pool.viewSpace) continue;
            Vec3 point = point(pool).add(shift(pool, time, 1));
            if (layer.type() == Type.MESH) {
                double reach = Math.max(extra.radius()[0], extra.radius()[1]);
                bounds = bounds.minmax(new AABB(point, point).inflate(reach, Math.max(reach, extra.height()), reach));
            } else if (layer.type() == Type.BEAM) {
                double reach = extra.aim() == Aim.LOOK ? extra.length()
                        : new Vec3(extra.to()[0], extra.to()[1], extra.to()[2]).length();
                bounds = bounds.minmax(new AABB(point, point).inflate(reach + extra.jitter()));
            } else if (layer.type() == Type.TRAIL || layer.type() == Type.BLADE) {
                bounds = bounds.inflate(3);
            }
        }
        for (Ghosts images : ghosts) {
            if (images == null) continue;
            for (Ghosts.Image image : images.list) {
                bounds = bounds.minmax(new AABB(image.origin(), image.origin()).inflate(3));
            }
        }
        time += DT;
        if (!stopped && time >= definition.duration() - 1e-4f) {
            if ((definition.loop() || flight != null) && !once) {
                time = 0;
            } else {
                stopped = true;
            }
        }
        if (stopped && stoppedAt < 0) {
            stoppedAt = age;
            stoppedCycle = Math.max(0, time - DT);
        }
        return !stopped || alive > 0 || !reactions.isEmpty() || age - stoppedAt < trailLife;
    }

    @SuppressWarnings("unchecked")
    private static List<GroundMark>[] marks(int layers) {
        return new List[layers];
    }

    private static float reach(Layer layer) {
        float[] radius = layer.extra().radius();
        return Math.max(radius[0], radius[1]) * layer.value(Channel.SIZE, layer.clips()[0][0]);
    }

    /** Starts a domain, debris or creature where the emitter is now, facing where the caster looked */
    private void summon(int index) {
        SpritePool pool = pools[index];
        Layer layer = pool.layer;
        Vec3 origin = emitter(pool, 1, 1);
        float[] frame = Frame.look(fixed != null ? 0 : castYaw,
                fixed == null && layer.orient() == Orient.LOOK ? castPitch : 0, new float[9]);
        List<Summoned.Piece> pieces = layer.type() == Type.DEBRIS
                ? GrandGeometry.gather(fixed != null ? null : Minecraft.getInstance().level, origin, layer,
                        seed + index) : List.of();
        Summoned cast = new Summoned(age, origin, frame, pieces);
        if (layer.type() == Type.SHATTER) {
            // In front of the caster when it is not a real entity
            Vec3 ahead = origin.add(new Vec3(frame[6], 0, frame[8]).normalize().scale(layer.grand().end()));
            if (fixed == null) ahead = new Vec3(ahead.x, origin.y, ahead.z);
            cast.shatter = CreatureModel.shatter(this, layer.grand(), ahead, fixed != null ? 0 : castYaw);
            if (cast.shatter == null) return;
            cast.last = cast.shatter.at();
        }
        summoned[index] = cast;
    }

    /** Starts the effects a set piece calls for as it goes: striking, landing and breaking */
    private void announce(Summoned cast, Layer layer) {
        var grand = layer.grand();
        float time = age - cast.born();
        if (layer.type() == Type.DOMAIN) {
            // The moment it bursts
            float burst = layer.life() - layer.impact().fade() * (1 - GrandGeometry.CRACKING);
            if (!cast.landed && time >= burst) {
                cast.landed = true;
                start(grand.onEnd(), cast.origin());
            }
        } else if (layer.type() == Type.CREATURE) {
            float[] now = new float[6], before = new float[6];
            GrandGeometry.root(this, cast, layer, time, now);
            cast.last = new Vec3(now[0], now[1], now[2]);
            if (cast.hit >= 0 || grand.path() == PrismDefinition.Path.STAY || time <= grand.gather() + DT
                    || grand.onHit() == null || fixed != null) return;
            GrandGeometry.root(this, cast, layer, time - DT, before);
            Vec3 struck = strike(new Vec3(before[0], before[1], before[2]), cast.last, grand.scale());
            if (struck != null) {
                cast.hit = time;
                start(grand.onHit(), struck);
            }
        } else if (layer.type() == Type.DEBRIS && !cast.landed) {
            float drop = Math.min(grand.end(), layer.life());
            if (time < drop) return;
            if (cast.lands < 0) land(cast, layer, drop);
            if (time >= cast.lands) {
                cast.landed = true;
                start(grand.onHit(), cast.last);
            }
        }
    }

    /** Works out when and where released blocks arrive */
    private void land(Summoned cast, Layer layer, float drop) {
        var grand = layer.grand();
        float height = layer.extra().height();
        if (grand.release() == PrismDefinition.Release.THROW) {
            float[] f = cast.frame();
            Vec3 from = cast.origin().add(0, height, 0);
            Vec3 to = from.add(new Vec3(f[6], f[7], f[8]).scale(40));
            Vec3 struck = strike(from, to, 0);
            cast.last = struck != null ? struck : to;
            cast.lands = drop + 0.3f + (float) (cast.last.distanceTo(from) / Math.max(1, grand.speed()));
        } else {
            float pull = grand.release() == PrismDefinition.Release.SLAM ? 45 : 12;
            cast.lands = drop + (float) Math.sqrt(height * 0.95f / pull);
            cast.last = cast.origin();
        }
    }

    /**
     * @param size how wide the thing moving is, {@code 0} to only look at blocks
     * @return where something going from one point to another first touches a block or a creature, {@code null}
     * if it gets through
     */
    private Vec3 strike(Vec3 from, Vec3 to, float size) {
        Minecraft mc = Minecraft.getInstance();
        Entity context = entity != null ? entity : mc.player;
        if (fixed != null || mc.level == null || context == null) return null;
        // Creatures are measured from their feet
        Vec3 lift = new Vec3(0, size * 0.6, 0);
        HitResult hit = mc.level.clip(new ClipContext(from.add(lift), to.add(lift), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, context));
        if (hit.getType() != HitResult.Type.MISS) return hit.getLocation();
        if (size <= 0) return null;
        Vec3 middle = to.add(lift);
        var near = mc.level.getEntitiesOfClass(LivingEntity.class,
                new AABB(middle, middle).inflate(Math.max(0.6, size * 0.45)), other -> other != entity && other.isAlive());
        return near.isEmpty() ? null : near.get(0).position().add(0, near.get(0).getBbHeight() / 2, 0);
    }

    private void start(String prism, Vec3 at) {
        if (prism != null) event(prism, at.x, at.y, at.z);
    }

    /** @return height of the ground under a point, for creatures that run along it */
    double floor(Vec3 point) {
        return fixed != null ? point.y - 1 : ground(point);
    }

    /** Leaves a new decal under the emitter of a mark layer */
    private void mark(int index) {
        SpritePool pool = pools[index];
        Layer layer = pool.layer;
        Vec3 origin = emitter(pool, 1, 1);
        List<GroundMark> list = marks[index];
        // A looping effect standing still renews its mark instead of stacking copies of it
        list.removeIf(m -> m.born < age && origin.distanceToSqr(m.x, m.y, m.z) < 0.09);
        if (list.size() >= 24) list.remove(0);
        // Taken from the place, so layers marking the same spot turn alike
        float chance = (Double.hashCode(origin.x * 73.13 + origin.z * 179.71) & 0xFFFF) / 65535f;
        float turn = (float) Math.toRadians((chance * 2 - 1) * layer.art().randomRotation());
        if (fixed == null) {
            float[] f = Frame.look(castYaw, castPitch, new float[9]);
            if (layer.orient() != Orient.NONE) turn += (float) Math.atan2(-f[6], f[8]);
        }
        float[] cone = layer.impact().cone();
        float radius = reach(layer), strength = Math.min(1, layer.value(Channel.ALPHA, time));
        float[] stretch = null;
        Vec3 at = origin;
        if (cone != null) {
            float[] f = Frame.look(castYaw, castPitch, new float[9]);
            double flat = Math.max(1.0e-4, Math.hypot(f[6], f[8]));
            double ahead = f[6] / flat, side = f[8] / flat, range = cone[0];
            stretch = stretch(origin, ahead, side, Math.atan2(f[7], flat), range);
            // Fire that never reaches the ground leaves nothing behind
            if (stretch == null) return;
            // Marks kept to some blocks, such as a wet one, are not what smoulders
            if (layer.impact().on().stream().allMatch(surface -> surface.startsWith("!"))) {
                burn = new Burn(origin, Math.atan2(side, ahead), stretch[0], stretch[1], Math.toRadians(cone[1]), age,
                        layer.life());
            }
            turn = (float) Math.atan2(-ahead, side);
            at = origin.add(ahead * range * 0.5, 0, side * range * 0.5);
            radius = (float) (range * CONE_HALF);
        }
        GroundMark mark = new GroundMark(fixed != null ? null : Minecraft.getInstance().level, at.x, at.y, at.z,
                radius, age, turn, strength, layer.impact().on());
        if (stretch != null) mark.stretch = new float[] {stretch[0] / cone[0], stretch[1] / cone[0]};
        list.add(mark);
    }

    /** Half side of the square that holds a fan shaped mark, as a part of its length */
    static final float CONE_HALF = 0.55f;

    private float[] stretch(Vec3 feet, double ahead, double side, double pitch, double range) {
        // Editor previews have no world, their floor is flat
        if (fixed != null) return ConeBurn.stretch(1.3, pitch, range, x -> 0);
        double height = entity == null ? 1.3 : entity.getEyeHeight() - 0.3;
        return ConeBurn.stretch(height, pitch, range,
                x -> ground(feet.add(ahead * x, 0, side * x)) - feet.y);
    }

    /**
     * @return Whether the layer is within its emission window
     */
    boolean active(Layer layer, float at) {
        return !stopped && layer.clipAt(at) >= 0;
    }

    /**
     * @return Time within the current cycle, interpolated for rendering
     */
    float cycleTime(float partial) {
        return Math.max(0, time - DT + partial * DT);
    }

    /**
     * Records one trail point per frame, keeping fast swings smooth
     */
    public void sampleTrails(boolean viewSpace, float partial) {
        float now = age + partial * DT;
        for (int i = 0; i < pools.length; i++) {
            if (blades[i] != null && pools[i].viewSpace == viewSpace) sampleBlade(i, now, partial);
            if (ghosts[i] != null && !viewSpace) sampleGhost(i, now, partial);
            Trail trail = trails[i];
            if (trail == null || pools[i].viewSpace != viewSpace) continue;
            Layer layer = pools[i].layer;
            trail.expire(now - layer.life());
            if (active(layer, cycleTime(partial))) {
                float scale = scale(pools[i]);
                Vec3 p = emitter(pools[i], partial, scale);
                trail.add(p.x, p.y, p.z, now);
            }
        }
    }

    private void sampleBlade(int i, float now, float partial) {
        Layer layer = pools[i].layer;
        Blade blade = blades[i];
        blade.expire(now - layer.life());
        if (!active(layer, cycleTime(partial)) || !(entity instanceof LivingEntity living)) return;
        if (layer.body().swing() && !living.swinging) return;
        HumanoidArm arm = arm(living);
        Vec3 base = BodyCapture.item(entity, arm, layer.body().base(), pools[i].viewSpace);
        Vec3 tip = BodyCapture.item(entity, arm, layer.body().tip(), pools[i].viewSpace);
        if (base != null && tip != null) blade.add(base, tip, now);
    }

    private void sampleGhost(int i, float now, float partial) {
        Layer layer = pools[i].layer;
        Ghosts images = ghosts[i];
        images.expire(now - layer.life());
        if (!active(layer, cycleTime(partial)) || entity == null || now - images.last < layer.body().interval()) return;
        if (!fastEnough(layer)) return;
        BodyCapture.Mesh mesh = BodyCapture.mesh(entity);
        if (mesh != null) images.add(entity.getPosition(partial), mesh, now);
    }

    /** @return whether the entity moves fast enough for the layer, effects without one always do */
    private boolean fastEnough(Layer layer) {
        float wanted = layer.body().minSpeed();
        if (wanted <= 0 || entity == null) return true;
        return Math.sqrt(entity.position().distanceToSqr(new Vec3(entity.xo, entity.yo, entity.zo))) * 20 >= wanted;
    }

    /** Where attracted sprites of the layer are pulled to */
    private void attractor(SpritePool pool) {
        Layer layer = pool.layer;
        float[] o = layer.position();
        Vec3 p = rotate(pool, o[0], o[1], o[2]);
        if (layer.space() == Space.WORLD) p = p.add(point(pool)).add(shift(pool, time, 1));
        pool.target[0] = p.x;
        pool.target[1] = p.y;
        pool.target[2] = p.z;
    }

    /** @return whether the ground at the point can be scorched: not water, snow or ice */
    private static boolean burns(Level level, double[] point) {
        // The height found lies just over the surface, a little lower is what it stands on
        BlockPos below = BlockPos.containing(point[0], point[1] - 0.1, point[2]);
        if (!level.getFluidState(below).isEmpty()) return false;
        for (BlockPos pos : new BlockPos[] {below, below.above()}) {
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.SNOW) || state.is(BlockTags.ICE)) return false;
        }
        return true;
    }

    /** A random point of the burned ground, spread evenly over its area */
    private void onBurn(Random random, double[] out) {
        double near = burn.near() * burn.near(), far = burn.far() * burn.far();
        Level level = Minecraft.getInstance().level;
        for (int attempt = 0; attempt < 6; attempt++) {
            double distance = Math.sqrt(near + (far - near) * random.nextDouble());
            double heading = burn.heading() + (random.nextDouble() * 2 - 1) * burn.half() * 0.75;
            Vec3 point = burn.apex().add(Math.cos(heading) * distance, 0, Math.sin(heading) * distance);
            double y = ground(point);
            out[0] = point.x;
            out[1] = Double.isNaN(y) ? point.y : y;
            out[2] = point.z;
            if (fixed != null || level == null || burns(level, out)) return;
        }
        // Nothing here can burn: below the surface it stays out of sight
        out[1] -= 1.5;
    }

    /** Births on the points of a text or a picture, standing upright and facing the caster */
    private SpritePool.Origins shapeOrigins(SpritePool pool, double[] base) {
        Layer layer = pool.layer;
        var shape = layer.body().shape();
        float[] points = ShapeLibrary.points(shape);
        if (points.length == 0) return null;
        // Written from left to right
        float since = time - layer.clips()[0][0];
        float written = shape.write() <= 0 ? 1 : Math.max(0.02f, Math.min(1, since / shape.write()));
        int usable = points.length / 2;
        if (written < 1) {
            usable = 0;
            while (usable < points.length / 2 && points[usable * 2] <= written - 0.5f) usable++;
            usable = Math.max(1, usable);
        }
        int count = usable;
        double yaw = fixed != null ? 0 : Math.toRadians(castYaw);
        double rightX = -Math.cos(yaw), rightZ = -Math.sin(yaw);
        double[] from = base.clone();
        return (random, out) -> {
            int i = random.nextInt(count);
            double x = points[i * 2] * shape.width(), y = points[i * 2 + 1] * shape.width();
            out[0] = from[0] + rightX * x;
            out[1] = from[1] + y;
            out[2] = from[2] + rightZ * x;
        };
    }

    /** A random point on the model of the entity, or inside its box while the model is not known */
    private void onBody(Random random, double[] out) {
        Vec3 feet = entity != null ? entity.position() : current[At.FEET.ordinal()];
        BodyCapture.Mesh mesh = entity != null ? BodyCapture.mesh(entity) : null;
        // In first person the upper half of the own body would cover the view
        float below = firstPerson ? entity.getBbHeight() * 0.6f : Float.MAX_VALUE;
        if (mesh != null) {
            for (int attempt = 0; attempt < 4; attempt++) {
                int quad = random.nextInt(mesh.count / 4) * 4;
                float u = random.nextFloat(), v = random.nextFloat();
                for (int k = 0; k < 3; k++) {
                    float a = mesh.data[quad * BodyCapture.STRIDE + k], b = mesh.data[(quad + 1) * BodyCapture.STRIDE + k];
                    float c = mesh.data[(quad + 2) * BodyCapture.STRIDE + k], d = mesh.data[(quad + 3) * BodyCapture.STRIDE + k];
                    float top = a + (b - a) * u, bottom = d + (c - d) * u;
                    emitFrom[k] = top + (bottom - top) * v;
                }
                if (emitFrom[1] <= below) break;
            }
        } else {
            double width = entity != null ? entity.getBbWidth() : 0.6;
            double height = entity != null ? entity.getBbHeight() : 1.8;
            emitFrom[0] = (random.nextDouble() - 0.5) * width;
            emitFrom[1] = random.nextDouble() * Math.min(height, below);
            emitFrom[2] = (random.nextDouble() - 0.5) * width;
        }
        out[0] = feet.x + emitFrom[0];
        out[1] = feet.y + Math.min(emitFrom[1], below);
        out[2] = feet.z + emitFrom[2];
    }

    private void rebuild(PrismDefinition next) {
        definition = next;
        pools = new SpritePool[next.layers().size()];
        trails = new Trail[pools.length];
        waves = new Vec3[pools.length];
        blades = new Blade[pools.length];
        marks = marks(pools.length);
        ghosts = new Ghosts[pools.length];
        summoned = new Summoned[pools.length];
        for (int i = 0; i < pools.length; i++) {
            pools[i] = new SpritePool(next.layers().get(i), next.duration());
            if (next.layers().get(i).type() == Type.TRAIL) trails[i] = new Trail();
            if (next.layers().get(i).type() == Type.BLADE) blades[i] = new Blade();
            if (next.layers().get(i).type() == Type.MARK) marks[i] = new ArrayList<>();
            if (next.layers().get(i).type() == Type.GHOST) ghosts[i] = new Ghosts();
        }
        time = startTime;
    }

    /** Sprite collisions, only asking the level about the sprites near something solid */
    private boolean trace(double[] start, double[] end, int i, double[] out) {
        // The editor preview only has its floor
        if (fixed != null) {
            if (start[i + 1] < 0 || end[i + 1] >= 0) return false;
            out[0] = end[i];
            out[1] = 0;
            out[2] = end[i + 2];
            out[3] = 1;
            out[4] = 1;
            return true;
        }
        Minecraft mc = Minecraft.getInstance();
        Entity context = entity != null ? entity : mc.player;
        if (mc.level == null || context == null) return false;
        boolean close = true;
        for (int k = 0; k < 3; k++) {
            from[k] = start[i + k];
            to[k] = end[i + k];
            close &= Math.abs(to[k] - from[k]) < 1;
        }
        if (close && mc.level.getBlockState(BlockPos.containing(to[0], to[1], to[2])).isAir()
                && mc.level.getBlockState(BlockPos.containing(from[0], from[1], from[2])).isAir()) return false;
        if (PrismManager.traces <= 0) return false;
        PrismManager.traces--;
        BlockHitResult hit = mc.level.clip(new ClipContext(new Vec3(from[0], from[1], from[2]),
                new Vec3(to[0], to[1], to[2]), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, context));
        if (hit.getType() == HitResult.Type.MISS) return false;
        Vec3 point = hit.getLocation();
        out[0] = point.x;
        out[1] = point.y;
        out[2] = point.z;
        out[3] = hit.getDirection().getAxis().ordinal();
        out[4] = hit.getDirection().getAxisDirection().getStep();
        return true;
    }

    /** An {@code onHit} or {@code onDeath} of a sprite, limited per tick so a whole burst cannot flood */
    private void event(String prism, double x, double y, double z) {
        ResourceLocation target = ResourceLocation.tryParse(prism);
        if (fixed != null || target == null || depth >= 3 || events >= 4) return;
        events++;
        PrismManager.queue(target, new Vec3(x, y, z), castYaw, castPitch, cast, depth + 1);
    }

    /**
     * @return where the effect reaches out from: fixed for a locked cast, the eyes of the caster for one
     * that follows them
     */
    Vec3 reachOrigin() {
        return definition.anchor().lock() && castOrigin != null ? castOrigin : entity.getEyePosition();
    }

    /** Places an event effect facing like the effect that caused it */
    void inherit(float yaw, float pitch, PrismCast cast, int depth) {
        castYaw = yaw;
        castPitch = pitch;
        aimTaken = true;
        this.cast = cast;
        this.depth = depth;
        once = true;
    }

    /** Emission origin displaced by the position curves of the layer */
    private double[] moved(SpritePool pool, Vec3 v, float time, float scale) {
        Vec3 p = v.add(shift(pool, time, scale));
        return new double[] {p.x, pool.layer.ground() ? ground(p) : p.y, p.z};
    }

    /** Offset of the position curves, rotated along with the layer */
    Vec3 shift(SpritePool pool, float time, float scale) {
        Layer layer = pool.layer;
        return rotate(pool, layer.value(Channel.X, time) * scale, layer.value(Channel.Y, time) * scale,
                layer.value(Channel.Z, time) * scale);
    }

    static Vec3 rotate(SpritePool pool, float x, float y, float z) {
        float[] f = pool.frame;
        if (f == null) return new Vec3(x, y, z);
        return new Vec3(Frame.apply(f, 0, x, y, z), Frame.apply(f, 1, x, y, z), Frame.apply(f, 2, x, y, z));
    }

    /** Position of a beam, mesh or trail layer for this frame */
    Vec3 emitter(SpritePool pool, float partial, float scale) {
        Layer layer = pool.layer;
        float t = cycleTime(partial);
        float[] o = layer.position();
        Vec3 p = renderPoint(pool, partial)
                .add(rotate(pool, o[0] * scale, o[1] * scale, o[2] * scale))
                .add(shift(pool, t, scale));
        if (!layer.ground()) return p;
        double y = ground(p);
        return Double.isNaN(y) ? p : new Vec3(p.x, y, p.z);
    }

    /** Render position of the layer, without its own offsets */
    Vec3 renderPoint(SpritePool pool, float partial) {
        Vec3 left = leftAt(pool);
        if (left != null) return left;
        if (firstPerson && !pool.viewSpace && pool.layer.at() == At.ANCHOR) {
            return previousHand.add(currentHand.subtract(previousHand).scale(partial));
        }
        return renderPoint(pool.layer.at(), partial);
    }

    private Vec3 point(SpritePool pool) {
        Vec3 left = leftAt(pool);
        if (left != null) return left;
        if (firstPerson && !pool.viewSpace && pool.layer.at() == At.ANCHOR) return currentHand;
        return current[pool.layer.at().ordinal()];
    }

    /** @return whether the layer was thrown: a locked cast leaves its aimed layers where it was made */
    private boolean detached(Layer layer) {
        return released != null && layer.orient() != Orient.NONE;
    }

    /** @return where a thrown layer stays, {@code null} for one that follows the caster */
    private Vec3 leftAt(SpritePool pool) {
        return detached(pool.layer) ? released[pool.layer.at().ordinal()] : null;
    }

    /**
     * @return size factor of the layer. One thrown in first person keeps the scale it would have had on the screen, so
     * it looks the same at the moment of the cast
     */
    float scale(SpritePool pool) {
        boolean small = pool.viewSpace || releasedInFirstPerson && pool.layer.at() == At.ANCHOR
                && detached(pool.layer) && !pool.layer.type().inWorld() && !leavesCamera(pool.layer);
        return small ? definition.anchor().firstPersonScale() : 1;
    }

    /** Oriented world space particles stay in the world instead of following the camera */
    private static boolean leavesCamera(Layer layer) {
        return layer.orient() != Orient.NONE && layer.space() == Space.WORLD || layer.physics().active();
    }

    private float[] frame(Layer layer, boolean viewSpace) {
        // The editor preview keeps world axes, so gizmos match what is drawn
        if (layer.orient() == Orient.NONE || fixed != null) return null;
        if (viewSpace) return Frame.VIEW;
        float yaw = castYaw, pitch = castPitch;
        Vec3 target = entity == null ? null : targetPoint(1);
        if (target != null) {
            // Aimed effects point at their target rather than where the caster looks
            Vec3 to = target.subtract(entity.getEyePosition());
            yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            pitch = (float) Math.toDegrees(-Math.atan2(to.y, to.horizontalDistance()));
        } else if (entity != null && !definition.anchor().lock()) {
            yaw = entity.getViewYRot(1);
            pitch = entity.getViewXRot(1);
        }
        return Frame.look(yaw, layer.orient() == Orient.LOOK ? pitch : 0, new float[9]);
    }

    /** The first person hand, converted from camera space */
    private Vec3 handInWorld() {
        Vec3 view = firstPersonPoint();
        float[] f = Frame.look(entity.getViewYRot(1), entity.getViewXRot(1), new float[9]);
        float x = (float) view.x, y = (float) view.y, z = (float) -view.z;
        return entity.getEyePosition().add(Frame.apply(f, 0, x, y, z), Frame.apply(f, 1, x, y, z),
                Frame.apply(f, 2, x, y, z));
    }

    /**
     * Ground fire only starts where there is a surface and, for heading-only layers,
     * where the caster is aiming close enough to it
     */
    private boolean touchesGround(Layer layer, double[] point) {
        if (Double.isNaN(point[1])) return false;
        if (layer.orient() != Orient.FLAT || entity == null || fixed != null) return true;
        Vec3 eye = entity.getEyePosition(), look = entity.getViewVector(1);
        double distance = Math.hypot(point[0] - eye.x, point[2] - eye.z);
        double aim = eye.y + distance * look.y / Math.max(0.1, Math.hypot(look.x, look.z));
        return aim - point[1] <= 2.5;
    }

    /** @return height of the first surface around the point, {@code NaN} if there is none */
    private double ground(Vec3 p) {
        Minecraft mc = Minecraft.getInstance();
        Entity context = entity != null ? entity : mc.player;
        if (fixed != null || mc.level == null || context == null) return p.y;
        HitResult hit = mc.level.clip(new ClipContext(p.add(0, 1.5, 0), p.add(0, -6, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, context));
        return hit.getType() == HitResult.Type.MISS ? Double.NaN : hit.getLocation().y + 0.05;
    }

    private HumanoidArm arm(LivingEntity living) {
        HumanoidArm main = living.getMainArm();
        return definition.anchor().side() == Side.MAIN ? main : main.getOpposite();
    }

    /**
     * Emission point for this tick. In first person {@link At#ANCHOR} is expressed in camera space
     */
    private Vec3 computePoint(At at) {
        Anchor a = definition.anchor();
        if (firstPerson && at == At.ANCHOR) return firstPersonPoint();
        if (fixed != null) return previewPoint(at);
        if (at == At.TARGET) {
            Vec3 target = targetPoint(1);
            return target != null ? target : ahead();
        }
        if (flight != null) return flight.add(a.offset()[0], a.offset()[1], a.offset()[2]);
        if (entity == null) {
            return start.add(a.offset()[0] + a.motion()[0] * age, a.offset()[1] + a.motion()[1] * age,
                    a.offset()[2] + a.motion()[2] * age);
        }
        Vec3 feet = entity.position();
        if (at == At.FEET) return feet.add(0, 0.05, 0);
        if (at == At.BODY) return feet.add(0, entity.getBbHeight() * 0.5, 0);
        Vec3 offset = new Vec3(a.offset()[0], a.offset()[1], a.offset()[2]);
        if (mode != AnchorType.HAND || !(entity instanceof LivingEntity living)) {
            return feet.add(0, entity.getBbHeight() * 0.5, 0).add(offset);
        }
        Vec3 real = HandTracker.world(entity, arm(living));
        if (real != null) return real.add(offset);
        // No player model was drawn, estimate the hand from the body rotation
        float yaw = living.yBodyRot * Mth.DEG_TO_RAD;
        double side = arm(living) == HumanoidArm.RIGHT ? 1 : -1;
        return feet.add(offset).add(-Mth.cos(yaw) * 0.38 * side - Mth.sin(yaw) * 0.1,
                entity.getBbHeight() * 0.42,
                -Mth.sin(yaw) * 0.38 * side + Mth.cos(yaw) * 0.1);
    }

    /** Stands in for a player: hand and body above the ground, feet on it */
    private Vec3 previewPoint(At at) {
        Anchor a = definition.anchor();
        // Stands in for the enemy
        if (at == At.TARGET) return new Vec3(0, 1, 5);
        double height = a.type() == AnchorType.WORLD ? 0 : at == At.FEET ? 0.05 : 1;
        Vec3 point = new Vec3(a.offset()[0], a.offset()[1] + height, a.offset()[2]);
        if (previewAnchor != null) {
            point = previewAnchor.point(at, a, time).add(a.offset()[0], a.offset()[1], a.offset()[2]);
        } else if (dummy && a.type() == AnchorType.HAND && at == At.ANCHOR) {
            float[] hand = DummyRig.hand(time, definition.duration(), a.side() != Side.MAIN);
            point = new Vec3(a.offset()[0] + hand[0], a.offset()[1] + hand[1], a.offset()[2] + hand[2]);
        }
        if (swinging) point = point.add(Math.cos(age * 5) * 1.2, 0, Math.sin(age * 5) * 1.2);
        return point;
    }

    private Vec3 firstPersonPoint() {
        HumanoidArm arm = arm((LivingEntity) entity);
        Vec3 real = HandTracker.view(arm);
        if (real != null) return real;
        float[] o = definition.anchor().firstPersonOffset();
        return new Vec3(arm == HumanoidArm.RIGHT ? o[0] : -o[0], o[1], o[2]);
    }

    /**
     * @return The end of a beam, in the same space as {@code from}
     */
    Vec3 beamEnd(SpritePool pool, Vec3 from, boolean viewSpace, float partial) {
        Layer layer = pool.layer;
        Extra extra = layer.extra();
        if (extra.aim() == Aim.LOOK && !viewSpace) {
            Vec3 target = targetPoint(partial);
            if (target != null) return target;
        }
        if (extra.aim() == Aim.LOOK && fixed != null) return from.add(0, 0, extra.length());
        if (extra.aim() == Aim.LOOK && entity != null) {
            // Stops at the first block in the line of sight
            HitResult hit = entity.pick(extra.length(), partial, false);
            if (viewSpace) return new Vec3(0, 0, -hit.getLocation().distanceTo(entity.getEyePosition(partial)));
            return hit.getLocation();
        }
        return from.add(rotate(pool, extra.to()[0], extra.to()[1], extra.to()[2]));
    }

    /**
     * Render position, preferring the hand captured during this very frame
     */
    public Vec3 renderPoint(At at, float partial) {
        if (at == At.ANCHOR && mode == AnchorType.HAND && entity instanceof LivingEntity living) {
            Vec3 real = firstPerson ? HandTracker.view(arm(living)) : HandTracker.world(entity, arm(living));
            if (real != null) {
                float[] o = definition.anchor().offset();
                return firstPerson ? real : real.add(o[0], o[1], o[2]);
            }
        }
        Vec3 from = previous[at.ordinal()];
        return from.add(current[at.ordinal()].subtract(from).scale(partial));
    }
}
