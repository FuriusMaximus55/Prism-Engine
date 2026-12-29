package com.furiusmax.prismengine.physics;

import com.furiusmax.prismengine.api.physics.ControlInput;
import com.furiusmax.prismengine.api.physics.PhysicsBody;
import com.furiusmax.prismengine.api.physics.VehicleController;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * Server side of a sailing structure: it floats by its weight, leans to where it is heavy and goes where its helm
 * points, as fast as its sails allow
 */
public final class ShipPhysics implements VehicleController {
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("prismengine", "ship");

    /** Farthest the wheel turns to each side, a turn and a half */
    public static final float WHEEL_LIMIT = 540;
    private static final float WHEEL_STEP = 6;
    /** Sail settings go from -1, going astern, to this */
    public static final int SAIL_STEPS = 4;
    /** Mob at the helm, when no player is */
    private Mob crew;
    private BlockPos helm = BlockPos.ZERO;
    /** Way the bow points, in cells */
    private Direction bow = Direction.SOUTH;
    private int turnInput;
    /** Whether the helm asks for the oars to back the ship */
    private boolean oars;
    /** What a mob at the helm wants of the sails: 1 set, -1 back off, 0 furled */
    private int crewSails;
    /** Players holding the ropes of a mast: which one, and the keys they hold */
    private final Map<UUID, Rope> ropes = new HashMap<>();
    /** Sails and anchors */
    final Rigging rig = new Rigging();
    private float wheel;
    private int sail;
    private double heading, speed, sink, pitch, roll;
    private int ticks;
    /** Water that got into the hull, in blocks */
    private double water;
    /** How much the sea moves it, fading in once afloat, and how far it leans out of a turn */
    private double swell, heel, leaning;
    private boolean sinking;
    private ShipShape shape;

    /** Ropes in a player's hands: at the foot of a mast to hoist, at a brace to turn the yard */
    private static final class Rope {
        private final BlockPos station;
        private ControlInput keys = new ControlInput(0, 0, 0);

        private Rope(BlockPos station) {
            this.station = station;
        }
    }

    /** The jolt the anchor chain gives the hull */
    private double dip, dipping, yank;

    ShipPhysics() {}

    ShipPhysics(double heading) {
        this.heading = heading;
    }

    @Override
    public ResourceLocation id() {
        return ID;
    }

    int sail() {
        return sail;
    }

    float wheel() {
        return wheel;
    }

    /** @return whether no mob is steering */
    boolean free() {
        return crew == null || !crew.isAlive();
    }

    Mob crew() {
        return crew;
    }

    Direction bow() {
        return bow;
    }

    double speed() {
        return speed;
    }

    /** A mob takes the helm if no other has it */
    boolean take(Mob mob, BlockPos cell, Direction facing) {
        if (crew != null && crew != mob && crew.isAlive()) return false;
        crew = mob;
        helm = cell.immutable();
        bow = facing;
        return true;
    }

    void steer(Mob mob, int turn, int sails) {
        if (mob != crew) return;
        turnInput = turn;
        crewSails = sails;
    }

    /** The crew is gone: the sails are let fall in so the ship does not run off on its own */
    void dismiss(Mob mob) {
        if (mob != crew) return;
        relieve();
        rig.masts.values().forEach(mast -> mast.setGoal = 0);
    }

    /** Somebody else takes over, the ropes stay as they are */
    private void relieve() {
        crew = null;
        turnInput = crewSails = 0;
    }

    /** @return the next job on the ropes to get to what the crew wants, or {@code null} if all is as it should */
    Rigging.Chore chore(PrismStructure structure, Mob mob, int sails, boolean trim, Set<BlockPos> skip) {
        if (sails > 0) {
            for (var entry : rig.anchors.entrySet()) {
                if (entry.getValue().down && !skip.contains(entry.getKey())) {
                    return new Rigging.Chore(Rigging.Job.ANCHOR, entry.getKey());
                }
            }
        }
        float best = best(structure);
        for (var entry : rig.masts.entrySet()) {
            Rigging.Mast mast = entry.getValue();
            if (trim && sails > 0 && Math.abs(mast.angle - best) > 20) {
                BlockPos station = null;
                for (var cell : structure.cells().entrySet()) {
                    BlockPos at = cell.getKey();
                    if (!(cell.getValue().getBlock() instanceof BraceBlock) || skip.contains(at)
                            || !entry.getKey().equals(Rigging.mastFor(at, rig.masts.keySet()))) continue;
                    if (station == null || structure.center(at).distanceToSqr(mob.position())
                            < structure.center(station).distanceToSqr(mob.position())) station = at;
                }
                if (station != null) return new Rigging.Chore(Rigging.Job.YARD, station);
            }
            if (Math.abs(mast.set - (sails > 0 ? 1 : 0)) > 0.05f && !skip.contains(entry.getKey())) {
                return new Rigging.Chore(Rigging.Job.SAIL, entry.getKey());
            }
        }
        return null;
    }

    /** A tick of the crew working at a station. @return whether the job is done */
    boolean work(PrismStructure structure, Rigging.Chore chore, int sails) {
        switch (chore.job()) {
            case ANCHOR -> {
                Rigging.Anchor anchor = rig.anchors.get(chore.station());
                if (anchor == null) return true;
                anchor.down = false;
                return anchor.out < 0.05f;
            }
            case YARD -> {
                Rigging.Mast mast = rig.masts.get(Rigging.mastFor(chore.station(), rig.masts.keySet()));
                if (mast == null) return true;
                mast.angleGoal = best(structure);
                return Math.abs(mast.angle - mast.angleGoal) < 1;
            }
            default -> {
                Rigging.Mast mast = rig.masts.get(chore.station());
                if (mast == null) return true;
                mast.setGoal = sails > 0 ? 1 : 0;
                return Math.abs(mast.set - mast.setGoal) < 0.01f;
            }
        }
    }

    /** @return angle of the yards that catches the most of the wind */
    private float best(PrismStructure structure) {
        return Mth.clamp(relativeWind(structure) / 2, -Rigging.YARD_LIMIT, Rigging.YARD_LIMIT);
    }

    /** A player takes the ropes of a mast, or lets go of them */
    void ropes(PrismStructure structure, ServerPlayer player, BlockPos foot) {
        if (ropes.remove(player.getUUID()) != null) {
            PacketDistributor.sendToPlayer(player, new StructurePayloads.Helm(structure.getId(), false, BlockPos.ZERO));
            return;
        }
        ropes.put(player.getUUID(), new Rope(foot.immutable()));
        PacketDistributor.sendToPlayer(player, new StructurePayloads.Helm(structure.getId(), true, foot));
    }

    /** Forgets the ropes a player held, as when they take a helm instead */
    void letGo(UUID player) {
        ropes.remove(player);
    }

    /** @return whether these keys were for the ropes the player holds */
    boolean pull(PrismStructure structure, ServerPlayer player, ControlInput keys, boolean leave) {
        Rope rope = ropes.get(player.getUUID());
        if (rope == null) return false;
        if (leave) ropes(structure, player, rope.station);
        else rope.keys = keys;
        return true;
    }

    /** Lets an anchor go, or winds it back in */
    boolean anchor(BlockPos cell) {
        Rigging.Anchor anchor = rig.anchors.computeIfAbsent(cell.immutable(), c -> new Rigging.Anchor());
        anchor.down = !anchor.down;
        return anchor.down;
    }

    @Override
    public void controlsTaken(PhysicsBody body, ServerPlayer player, BlockPos seat) {
        relieve();
        helm = seat.immutable();
        BlockState state = body.blocks().get(seat);
        if (state != null && state.getBlock() instanceof HelmBlock) bow = state.getValue(HelmBlock.FACING);
    }

    @Override
    public void controlsReleased(PhysicsBody body) {
        turnInput = 0;
        oars = false;
    }

    @Override
    public void input(PhysicsBody body, ControlInput input) {
        turnInput = input.turn();
        oars = input.forward() < 0;
    }

    /** Moves sails and anchors a tick */
    private void rigging(PrismStructure structure, ShipShape ship) {
        Level level = structure.level();
        Vec3 at = structure.position();
        rig.windYaw = Wind.yaw(level, at.x, at.z);
        rig.windStrength = Wind.strength(level, at.x, at.z);
        // Before a helm has been used the bow is where the first helm or else the sails point
        if (crew == null && structure.pilot() == null
                && !(structure.cells().get(helm) != null && structure.cells().get(helm).getBlock() instanceof HelmBlock)) {
            for (BlockState state : structure.cells().values()) {
                if (state.getBlock() instanceof HelmBlock) {
                    bow = state.getValue(HelmBlock.FACING);
                    break;
                }
                if (state.getBlock() instanceof MastBlock) bow = state.getValue(MastBlock.FACING);
            }
        }
        rig.bow = bow;
        rig.masts.keySet().retainAll(ship.masts.keySet());
        ship.masts.keySet().forEach(foot -> rig.masts.computeIfAbsent(foot, c -> new Rigging.Mast()));

        for (var entry : List.copyOf(ropes.entrySet())) {
            ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
            Rope rope = entry.getValue();
            BlockState station = structure.cells().get(rope.station);
            boolean brace = station != null && station.getBlock() instanceof BraceBlock;
            BlockPos foot = brace ? Rigging.mastFor(rope.station, rig.masts.keySet()) : rope.station;
            Rigging.Mast mast = foot == null ? null : rig.masts.get(foot);
            if (player == null || player.level() != level || mast == null
                    || player.position().distanceToSqr(structure.center(rope.station)) > 25) {
                ropes.remove(entry.getKey());
                if (player != null) {
                    PacketDistributor.sendToPlayer(player,
                            new StructurePayloads.Helm(structure.getId(), false, BlockPos.ZERO));
                }
                continue;
            }
            if (brace) {
                // Hauling (W) brings aft the end of the yard on this side, slacking (S) lets it go forward
                int turn = Mth.clamp(rope.keys.forward() * Rigging.side(rope.station, foot, bow) + rope.keys.turn(),
                        -1, 1);
                mast.angleGoal = Mth.clamp(mast.angle + turn * Rigging.BRACE, -Rigging.YARD_LIMIT, Rigging.YARD_LIMIT);
            } else {
                // Pulling down (S) lets the sail out, hauling up (W) takes it in
                mast.setGoal = Mth.clamp(mast.set - rope.keys.forward() * Rigging.HOIST, 0, 1);
            }
        }
        rig.masts.values().forEach(Rigging.Mast::tick);

        rig.anchors.keySet().removeIf(cell -> !isAnchor(structure, cell));
        StructureFrame frame = structure.frame();
        structure.cells().forEach((cell, state) -> {
            if (!(state.getBlock() instanceof AnchorBlock)) return;
            Rigging.Anchor anchor = rig.anchors.computeIfAbsent(cell, c -> new Rigging.Anchor());
            Vec3 hawse = frame.toWorld(AnchorBlock.hawse(cell, state));
            boolean held = anchor.holding;
            AnchorDynamics.tick(level, anchor, hawse, structure.velocity());
            if (anchor.holding && !held) {
                level.playSound(null, anchor.at.x, anchor.at.y, anchor.at.z, SoundEvents.ANVIL_LAND,
                        SoundSource.BLOCKS, 0.4f, 0.6f);
            } else if (Math.abs(anchor.out - anchor.lastOut) > 0.05f && ticks % 5 == 0) {
                level.playSound(null, hawse.x, hawse.y, hawse.z, SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 1, 0.8f);
            }
        });
    }

    private static boolean isAnchor(PrismStructure structure, BlockPos cell) {
        BlockState state = structure.cells().get(cell);
        return state != null && state.getBlock() instanceof AnchorBlock;
    }

    /** @return where the wind blows to measured from the bow, positive to the right */
    private float relativeWind(PrismStructure structure) {
        return Mth.wrapDegrees(rig.windYaw - structure.heading() - bow.toYRot());
    }

    /** Carried out of the sea it drains, put back under it takes water again */
    @Override
    public void held(PhysicsBody body) {
        PrismStructure structure = (PrismStructure) body;
        ShipShape ship = shape = structure.shape();
        ticks++;
        flooding(structure, ship, surface(structure, ship));
        heading = structure.heading();
    }

    /** It falls or floats from where it was left */
    @Override
    public void released(PhysicsBody body) {
        speed = sink = pitch = roll = heel = swell = dip = dipping = yank = 0;
        rig.anchors.values().forEach(anchor -> {
            anchor.down = false;
            AnchorDynamics.stow(anchor);
        });
        rig.masts.values().forEach(mast -> mast.setGoal = 0);
    }

    /** Moves the ship one tick */
    @Override
    public void tick(PhysicsBody body) {
        PrismStructure structure = (PrismStructure) body;
        Level level = structure.level();
        ShipShape ship = shape = structure.shape();
        ticks++;
        ServerPlayer player = structure.pilot();
        if (crew != null && (crew.isRemoved() || !crew.isAlive() || !structure.cells().containsKey(helm)
                || !structure.getBoundingBox().inflate(4).contains(crew.position()))) {
            dismiss(crew);
        }
        rigging(structure, ship);
        if (player != null || crew != null) {
            wheel = Mth.clamp(wheel + turnInput * WHEEL_STEP, -WHEEL_LIMIT, WHEEL_LIMIT);
        }
        boolean rowing = player != null && oars || crew != null && crewSails < 0;
        boolean anchored = rig.anchors.values().stream().anyMatch(anchor -> anchor.holding);

        Vec3 position = structure.position();
        double surface = surface(structure, ship);
        Vec3 heavy = flooding(structure, ship, surface);
        HullMemory hull = structure.hull();
        // Water adds its weight, and takes away what kept the hull itself up, so a ship full of it goes down
        double fill = hull.room.isEmpty() ? 0 : water / hull.room.size();
        double draft = ship.draft(water + fill * fill * Math.max(0, ship.hullBlocks * 1.1 - ship.mass));
        sinking = Double.isNaN(draft);
        boolean afloat = !Double.isNaN(surface) && surface > position.y - 0.5;

        // Up and down: towards the height where it pushes aside its own weight
        double targetPitch = 0, targetRoll = 0;
        if (afloat && !Double.isNaN(draft)) {
            double goal = surface - draft + Math.sin(ticks * 0.07) * 0.05 + Math.sin(ticks * 0.113) * 0.025;
            sink += (goal - position.y) * 0.02;
            sink *= 0.88;
            sink = Mth.clamp(sink, -0.25, 0.2);
            Vec3 lift = ship.buoyancyCenter(draft);
            targetPitch = Mth.clamp(Math.atan2(heavy.z - lift.z, 1 + ship.length * 0.5) * 0.6, -0.3, 0.3);
            targetRoll = Mth.clamp(-Math.atan2(heavy.x - lift.x, 1 + ship.width * 0.5) * 0.6, -0.3, 0.3);
        } else {
            // Falling through air, or going down slowly under water
            sink = afloat ? Math.max(sink - 0.004, -0.06) : Math.max(sink - 0.04, -0.8);
        }

        // Forward: each sail pushes by how much it is out and how well it catches the wind, against the weight
        float wind = relativeWind(structure);
        double power = 0, out = 0;
        for (var entry : rig.masts.entrySet()) {
            int height = ship.masts.get(entry.getKey());
            double area = MastBlock.sailWidth(height) * MastBlock.sailDrop(height);
            Rigging.Mast mast = entry.getValue();
            power += area * mast.set * Wind.catches(wind, mast.angle);
            out += mast.set;
        }
        // The gaff sail lies along the ship, so it goes on drawing when the wind is too far ahead for the yards
        BlockPos aft = Rigging.aftMost(rig.masts.keySet(), bow);
        ShipShape.Gaff gaff = aft == null ? null : ship.gaff(aft, bow);
        if (gaff != null && Math.abs(wind) < 160) {
            power += gaff.length() * (gaff.peak() - gaff.low()) * 0.75 * rig.masts.get(aft).set
                    * (0.2 + 0.6 * Math.sin(Math.toRadians(Math.abs(wind))));
        }
        double share = rig.masts.isEmpty() ? 0 : out / rig.masts.size();
        double push = power > 0 ? 0.02 + Math.min(0.36, 0.42 * Math.sqrt(power / Math.max(1, ship.mass)))
                : 0.015 * Math.min(1, share * 3);
        double wanted = share > 0 ? push * (0.45 + 0.9 * rig.windStrength) : 0;
        if (rowing) wanted = -0.045;
        if (!afloat || Double.isNaN(draft) || anchored) wanted = 0;
        speed += (wanted - speed) * (afloat ? 0.015 : 0.1);
        // The jolt rings out
        dipping += -0.035 * dip - 0.1 * dipping;
        dip += dipping;
        yank *= 0.85;
        sail = rowing ? -1 : (int) Math.ceil(share * SAIL_STEPS);

        // A rudder needs water going past it, a little is allowed standing still so it can be manoeuvred
        double flow = afloat ? 0.3 + Math.min(1, Math.abs(speed) / 0.2) * 0.7 : 0;
        double rate = wheel / WHEEL_LIMIT * 1.8 * flow / (1 + ship.length / 30.0);
        if (speed < -0.005) rate = -rate;
        if (anchored) rate = yank;

        double lastHeading = heading, lastPitch = pitch, lastRoll = roll;
        double nextHeading = heading + rate;
        double nextPitch = pitch + (targetPitch - pitch) * 0.03;
        double nextRoll = roll + (targetRoll - roll) * 0.03;
        Quaterniond turn = orientation(nextHeading, nextPitch, nextRoll);
        // Rolling and pitching on the waves, more for short ships and under way, on top of the lean of the weight
        swell += ((afloat && !Double.isNaN(draft) ? 1 : 0) - swell) * 0.02;
        double size = swell * Mth.clamp(14.0 / Math.max(ship.length, ship.width), 0.35, 1.3);
        double rough = 1 + Math.abs(speed) * 2;
        double wavePitch = (Math.sin(ticks * 0.061 + 1.3) * 0.018 + Math.sin(ticks * 0.097) * 0.007) * size * rough;
        double waveRoll = (Math.sin(ticks * 0.047) * 0.032 + Math.sin(ticks * 0.083 + 0.7) * 0.012) * size * rough;
        heel += (Mth.clamp(rate * speed * 0.25, -0.12, 0.12) - heel) * 0.04;
        // The wind from the side leans it away
        double lean = Math.sin(Math.toRadians(wind)) * rig.windStrength * share * 0.07;
        leaning += ((afloat ? lean : 0) - leaning) * 0.03;
        Direction port = bow.getCounterClockWise();
        turn.rotateX(wavePitch).rotateZ(waveRoll).rotateAxis(leaning - heel, bow.getStepX(), 0, bow.getStepZ())
                .rotateAxis(dip, port.getStepX(), 0, port.getStepZ());
        Vector3d ahead = orientation(nextHeading, 0, 0)
                .transform(new Vector3d(bow.getStepX(), 0, bow.getStepZ()));

        tug(structure, ship, ahead);

        // Each movement is tried on its own, so running aground sideways does not also stop it sinking
        StructureFrame now = structure.frame();
        Vec3 zero = now.zero();
        int touching = hits(level, ship, now);
        StructureFrame turned = new StructureFrame(zero, now.pivot(), turn);
        if (hits(level, ship, turned) <= touching) {
            heading = nextHeading;
            pitch = nextPitch;
            roll = nextRoll;
        } else {
            turn = now.turn();
            heading = lastHeading;
            pitch = lastPitch;
            roll = lastRoll;
        }
        touching = hits(level, ship, new StructureFrame(zero, now.pivot(), turn));
        Vec3 moved = zero.add(ahead.x * speed, 0, ahead.z * speed);
        if (hits(level, ship, new StructureFrame(moved, now.pivot(), turn)) <= touching) zero = moved;
        else {
            if (Math.abs(speed) > 0.02) structure.collided(Math.abs(speed));
            speed = 0;
        }
        touching = hits(level, ship, new StructureFrame(zero, now.pivot(), turn));
        Vec3 dropped = zero.add(0, sink, 0);
        if (hits(level, ship, new StructureFrame(dropped, now.pivot(), turn)) <= touching) zero = dropped;
        else sink = 0;

        rig.speed = (float) speed;
        rig.wheel = wheel;
        rig.water = hull.room.isEmpty() ? 0 : (float) (water / hull.room.size());
        structure.sail(zero.add(0.5, 0, 0.5), turn, wheel, sail);
    }

    /**
     * A chain that comes taut pulls the ship towards its anchor: it checks the way on, swings the hull round and, if
     * she was moving fast, throws the bow down. Pulled far too hard, the anchor drags along the bottom
     */
    private void tug(PrismStructure structure, ShipShape ship, Vector3d ahead) {
        StructureFrame frame = structure.frame();
        Vec3 middle = frame.toWorld(ship.weightCenter);
        for (var entry : rig.anchors.entrySet()) {
            Rigging.Anchor anchor = entry.getValue();
            if (anchor.jolted > 0) anchor.jolted--;
            if (!anchor.holding) continue;
            Vec3 hawse = frame.toWorld(AnchorBlock.hawse(entry.getKey(), structure.cells().get(entry.getKey())));
            double dx = anchor.at.x - hawse.x, dz = anchor.at.z - hawse.z, dy = hawse.y - anchor.at.y;
            double far = Math.sqrt(dx * dx + dz * dz);
            // How far out the chain lets it get with that much water under it
            double excess = far - Math.sqrt(Math.max(0, anchor.out * anchor.out - dy * dy));
            if (excess <= 0.05 || far < 0.01) continue;
            dx /= far;
            dz /= far;
            if (anchor.jolted == 0 && Math.abs(speed) > 0.08) {
                dipping = speed * 0.09;
                structure.level().playSound(null, hawse.x, hawse.y, hawse.z, SoundEvents.CHAIN_BREAK,
                        SoundSource.BLOCKS, 2, 0.5f);
                structure.level().playSound(null, hawse.x, hawse.y, hawse.z, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR,
                        SoundSource.BLOCKS, 0.6f, 0.6f);
            }
            anchor.jolted = 60;
            speed = speed * 0.92 + (dx * ahead.x + dz * ahead.z) * Math.min(excess, 3) * 0.02;
            double lx = hawse.x - middle.x, lz = hawse.z - middle.z;
            double torque = (lx * dz - lz * dx) / Math.max(1, Math.sqrt(lx * lx + lz * lz));
            yank = Mth.clamp(yank + torque * Math.min(excess, 3) * 0.12, -1.5, 1.5);
            if (excess > 3) anchor.at = anchor.at.add(-dx * (excess - 3), 0, -dz * (excess - 3));
        }
    }

    /**
     * Lets water in through the holes under the water line, faster the deeper they are
     *
     * @return center of the weight, which the water pulls towards the holes
     */
    private Vec3 flooding(PrismStructure structure, ShipShape ship, double surface) {
        HullMemory hull = structure.hull();
        List<BlockPos> breaches = hull.breaches(ship, structure.cells());
        Level level = structure.level();
        StructureFrame frame = structure.frame();
        double in = 0, x = 0, z = 0;
        int wet = 0;
        for (BlockPos breach : breaches) {
            Vec3 at = frame.toWorld(Vec3.atCenterOf(breach));
            if (Double.isNaN(surface) || at.y > surface
                    || !level.getFluidState(BlockPos.containing(at)).is(FluidTags.WATER)) continue;
            in += 0.012 * Math.sqrt(surface - at.y + 0.3);
            x += breach.getX() + 0.5;
            z += breach.getZ() + 0.5;
            wet++;
            if (ticks % 5 == 0 && level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, 6, 0.3, 0.3, 0.3, 0.1);
            }
        }
        // Over the side it pours in all at once
        boolean overflowing = false;
        for (BlockPos opening : ship.openings) {
            Vec3 rim = frame.toWorld(Vec3.atLowerCornerOf(opening).add(0.5, 1, 0.5));
            if (!Double.isNaN(surface) && surface > rim.y + 0.25) {
                overflowing = true;
                break;
            }
        }
        double much = Math.max(0.2, hull.room.size() / 60.0);
        if (Double.isNaN(surface) || surface < structure.getY() - 0.5) {
            // Out of the sea it all runs out
            water -= much;
        } else if (overflowing) {
            water += much;
        } else {
            // With no hole under water the crew slowly bails it out
            water += wet > 0 ? in : -0.003;
        }
        water = Mth.clamp(water, 0, hull.room.size());
        structure.flooded(hull.level(water));
        if (wet == 0 || water <= 0) return ship.weightCenter;
        Vec3 holes = new Vec3(x / wet, ship.weightCenter.y, z / wet);
        return ship.weightCenter.lerp(holes, water / (ship.mass + water));
    }

    private static Quaterniond orientation(double heading, double pitch, double roll) {
        return new Quaterniond().rotateY(-Math.toRadians(heading)).rotateX(pitch).rotateZ(roll);
    }

    /** @return how many of its blocks are inside solid blocks of the world */
    static int hits(Level level, ShipShape ship, StructureFrame frame) {
        int count = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (BlockPos cell : ship.surface) {
            Vec3 at = frame.toWorld(new Vec3(cell.getX() + 0.5, cell.getY() + 0.05, cell.getZ() + 0.5));
            pos.set(at.x, at.y, at.z);
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) count++;
        }
        return count;
    }

    /** @return height of the water around it, or {@link Double#NaN} if there is none */
    private static double surface(PrismStructure structure, ShipShape ship) {
        AABBHolder box = new AABBHolder(structure);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double best = Double.NaN;
        for (double[] point : box.points) {
            for (int y = box.top; y >= box.bottom; y--) {
                pos.set(point[0], y, point[1]);
                FluidState fluid = structure.level().getFluidState(pos);
                if (!fluid.is(FluidTags.WATER)) continue;
                // Under water already: the surface is further up
                int level = y;
                while (level < y + 64 && structure.level().getFluidState(pos.setY(level + 1)).is(FluidTags.WATER)) {
                    level++;
                }
                pos.setY(level);
                fluid = structure.level().getFluidState(pos);
                double height = level + fluid.getHeight(structure.level(), pos);
                if (Double.isNaN(best) || height > best) best = height;
                break;
            }
        }
        return best;
    }

    /** Places around a ship where the water is looked for */
    private static final class AABBHolder {
        private final List<double[]> points;
        private final int top, bottom;

        private AABBHolder(PrismStructure structure) {
            var box = structure.getBoundingBox();
            Vec3 c = box.getCenter();
            points = List.of(new double[]{c.x, c.z}, new double[]{box.minX - 0.5, box.minZ - 0.5},
                    new double[]{box.maxX + 0.5, box.minZ - 0.5}, new double[]{box.minX - 0.5, box.maxZ + 0.5},
                    new double[]{box.maxX + 0.5, box.maxZ + 0.5});
            // From a bit over its keel, so water above a sunk ship counts but a pond overhead does not
            top = Mth.floor(box.maxY) + 2;
            bottom = Mth.floor(box.minY) - 24;
        }
    }

    @Override
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putFloat("Wheel", wheel);
        tag.putDouble("Water", water);
        rig.save(tag);
        tag.putDouble("Heading", heading);
        tag.putDouble("Speed", speed);
        tag.putDouble("Pitch", pitch);
        tag.putDouble("Roll", roll);
        tag.putLong("Helm", helm.asLong());
        tag.putInt("Bow", bow.get2DDataValue());
        return tag;
    }

    @Override
    public void load(CompoundTag tag) {
        heading = tag.getDouble("Heading");
        wheel = tag.getFloat("Wheel");
        water = tag.getDouble("Water");
        rig.load(tag);
        speed = tag.getDouble("Speed");
        pitch = tag.getDouble("Pitch");
        roll = tag.getDouble("Roll");
        helm = BlockPos.of(tag.getLong("Helm"));
        bow = Direction.from2DDataValue(tag.getInt("Bow"));
    }
}
