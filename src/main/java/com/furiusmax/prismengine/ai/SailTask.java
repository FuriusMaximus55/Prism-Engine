package com.furiusmax.prismengine.ai;

import com.furiusmax.prismengine.physics.HelmBlock;
import com.furiusmax.prismengine.physics.PrismStructure;
import com.furiusmax.prismengine.physics.Rigging;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * Takes a free helm close by and roams the sea: looks for open water ahead and to the sides, turns the wheel and
 * sets the sails as a player would, and backs off when it runs into something
 */
public class SailTask implements MobTask {
    /** Ticks between looks at the water */
    private static final int LOOK = 10;
    /** How far past the hull it looks */
    private static final int SIGHT = 28;
    private static final float[] OPTIONS = {0, 25, -25, 50, -50, 80, -80, 120, -120, 180};

    private PrismStructure ship;
    private BlockPos helm;
    private boolean holding;
    private int walking, retryAt, stuck, astern, courseLeft, cruise = 3, sailGoal;
    private float course, wheelGoal;
    /** Job on the ropes it is busy with, the way it is walking and how far along it is */
    private Rigging.Chore chore;
    private List<BlockPos> path;
    private int step, onFoot, trimAt;
    private boolean returning;
    /** Stations it could not get to, forgotten after a while */
    private final Set<BlockPos> unreachable = new HashSet<>();

    @Override
    public boolean canStart(ServerLevel level, Mob mob) {
        if (mob.tickCount < retryAt || mob.isPassenger() || mob.isNoAi()) return false;
        retryAt = mob.tickCount + 20;
        for (PrismStructure structure : PrismStructure.in(level)) {
            if (!structure.getBoundingBox().inflate(4).intersects(mob.getBoundingBox()) || !structure.helmFree()) {
                continue;
            }
            for (BlockPos cell : structure.helms()) {
                if (structure.helmSpot(cell).distanceToSqr(mob.position()) < 100) {
                    ship = structure;
                    helm = cell;
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean canContinue(ServerLevel level, Mob mob) {
        if (ship == null || ship.isRemoved() || !mob.isAlive() || !ship.helms().contains(helm)) return false;
        // Somebody took the wheel over, or it never got there
        if (holding ? !ship.crewedBy(mob) : walking > 200) return false;
        return ship.getBoundingBox().inflate(4).contains(mob.position());
    }

    @Override
    public void start(ServerLevel level, Mob mob) {
        holding = false;
        walking = stuck = astern = courseLeft = 0;
        wheelGoal = sailGoal = 0;
        chore = null;
        path = null;
        returning = false;
        trimAt = 0;
        unreachable.clear();
    }

    @Override
    public void tick(ServerLevel level, Mob mob) {
        ship.occupy(mob);
        if (chore != null) {
            workRopes(level, mob);
            return;
        }
        BlockState wheelBlock = ship.cells().get(helm);
        BlockPos stand = helm.relative(wheelBlock.getValue(HelmBlock.FACING).getOpposite());
        Vec3 spot = ship.helmSpot(helm);
        if (returning) {
            ship.crewSteer(mob, 0, 0);
            if (!walk(mob) && onFoot++ < 600) return;
            returning = false;
            stuck = 0;
        }
        double away = spot.subtract(mob.position()).horizontalDistance();
        if (!holding) {
            // Up to the helm it walks like anyone, once on board it is kept to the deck
            mob.getMoveControl().setWantedPosition(spot.x, spot.y, spot.z, 0.7);
            walking++;
            if (away < 1.6 && Math.abs(spot.y - mob.getY()) < 1.6) holding = ship.crewTake(mob, helm);
            return;
        }
        float bow = ship.bowYaw(helm);
        glide(mob, DeckPath.feet(ship, stand));
        if (away <= 0.6) {
            mob.setYRot(bow);
            mob.setYBodyRot(bow);
            mob.setYHeadRot(bow);
        }
        if (mob.tickCount % LOOK == 0) look(level, mob, bow);
        // Something to do on the ropes: it centres the wheel before leaving it, or the ship would go round in circles
        if (away <= 0.6 && mob.tickCount % 20 == 0 && sailGoal >= 0) {
            if (mob.tickCount % 1200 == 0) unreachable.clear();
            Rigging.Chore next = ship.crewChore(mob, sailGoal, mob.tickCount >= trimAt, unreachable);
            if (next != null && begin(mob, next)) return;
        }
        float turn = wheelGoal - ship.wheelTurn();
        ship.crewSteer(mob, Math.abs(turn) < 6 ? 0 : turn > 0 ? 1 : -1, Integer.signum(sailGoal));
    }

    @Override
    public void stop(ServerLevel level, Mob mob) {
        if (ship != null) {
            ship.unpost(mob);
            ship.crewLeave(mob);
        }
        ship = null;
        retryAt = mob.tickCount + 100;
    }

    /** Sets off to do a job, if there is a way there */
    private boolean begin(Mob mob, Rigging.Chore next) {
        List<BlockPos> way = DeckPath.find(ship, mob.position(), DeckPath.around(next.station()));
        if (way == null) {
            unreachable.add(next.station());
            return false;
        }
        chore = next;
        path = way;
        step = onFoot = 0;
        return true;
    }

    private void workRopes(ServerLevel level, Mob mob) {
        float wheel = ship.wheelTurn();
        if (step == 0 && Math.abs(wheel) >= 8) {
            ship.crewSteer(mob, wheel > 0 ? -1 : 1, 0);
            ship.post(mob, ship.post(mob));
            return;
        }
        ship.crewSteer(mob, 0, 0);
        if (!walk(mob)) {
            if (onFoot++ > 600) {
                unreachable.add(chore.station());
                goBack(mob);
            }
            return;
        }
        Vec3 at = ship.center(chore.station());
        mob.getLookControl().setLookAt(at.x, at.y + 0.5, at.z);
        float yaw = (float) Math.toDegrees(Math.atan2(mob.getX() - at.x, at.z - mob.getZ()));
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        if (mob.tickCount % 12 == 0) {
            level.playSound(null, mob.blockPosition(), SoundEvents.LEASH_KNOT_PLACE, SoundSource.NEUTRAL, 0.7f, 0.8f);
        }
        if (!ship.crewWork(mob, chore, sailGoal)) return;
        // The yards are not chased after every turn of the wheel
        if (chore.job() == Rigging.Job.YARD) trimAt = mob.tickCount + 300;
        Rigging.Chore next = ship.crewChore(mob, sailGoal, chore.job() != Rigging.Job.YARD, unreachable);
        if (next == null || !begin(mob, next)) goBack(mob);
    }

    private void goBack(Mob mob) {
        BlockState state = ship.cells().get(helm);
        Direction facing = state.getValue(HelmBlock.FACING);
        path = DeckPath.find(ship, mob.position(), Set.of(helm.relative(facing.getOpposite())));
        // With no way found it goes straight there
        if (path == null) path = List.of(helm.relative(facing.getOpposite()));
        chore = null;
        returning = true;
        step = onFoot = 0;
    }

    /** @return whether it got to the end of its way */
    private boolean walk(Mob mob) {
        if (path == null || step >= path.size()) {
            ship.post(mob, ship.post(mob));
            return true;
        }
        if (glide(mob, DeckPath.feet(ship, path.get(step)))) step++;
        return step >= path.size();
    }

    /**
     * Takes a step across the deck towards a place in cells. It goes in the cells of the ship, so whatever the ship
     * does it can neither fall off nor be left behind
     *
     * @return whether it is there
     */
    private boolean glide(Mob mob, Vec3 to) {
        Vec3 at = ship.post(mob), off = to.subtract(at);
        double far = off.length();
        Vec3 next = far <= 0.13 ? to : at.add(off.scale(0.13 / far));
        ship.post(mob, next);
        if (off.horizontalDistanceSqr() > 0.01) {
            Vec3 way = ship.toWorld(to).subtract(ship.toWorld(at));
            float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
            mob.setYRot(yaw);
            mob.setYBodyRot(yaw);
            mob.setYHeadRot(yaw);
        }
        return far <= 0.13;
    }

    /** Picks where to go from what is around */
    private void look(ServerLevel level, Mob mob, float bow) {
        var random = mob.getRandom();
        if (--courseLeft <= 0) {
            // A change of mind now and then, or it would only ever turn for land
            // Far enough from where it points to be seen turning the wheel
            course = bow + (random.nextBoolean() ? 1 : -1) * (40 + random.nextInt(91));
            courseLeft = 25 + random.nextInt(35);
            cruise = 2 + random.nextInt(3);
        }
        var shape = ship.shape();
        double radius = Math.max(shape.width, shape.length) / 2.0;
        double beam = Math.min(shape.width, shape.length) / 2.0 + 0.5;
        Vec3 middle = ship.frame().toWorld(ship.turningPoint());
        int sea = seaLevel(level, middle);
        if (sea == Integer.MIN_VALUE) {
            wheelGoal = sailGoal = 0;
            return;
        }
        float best = bow;
        double bestScore = -Double.MAX_VALUE, bestClear = 0, ahead = 0;
        for (float option : OPTIONS) {
            float yaw = bow + option;
            double clear = clearance(level, middle, sea, yaw, radius + 1, beam);
            if (option == 0) ahead = clear;
            // The course counts for more than holding straight on, or it would never leave the line it is on
            double score = Math.min(clear, 20) - Math.abs(Mth.wrapDegrees(yaw - course)) * 0.05
                    - Math.abs(option) * 0.01;
            if (score > bestScore) {
                bestScore = score;
                bestClear = clear;
                best = yaw;
            }
        }
        // Once it has turned away from something it keeps going that way. In open water it steers the course exactly
        if (ahead < 16) course = best;
        else if (Math.abs(Mth.wrapDegrees(best - course)) < 20) best = course;
        wheelGoal = Mth.clamp(Mth.wrapDegrees(best - bow) * 6, -450, 450);
        sailGoal = ahead < 3 ? -1 : ahead < 10 ? 1 : cruise;
        stuck = sailGoal > 0 && Math.abs(ship.speed()) < 0.01 ? stuck + 1 : 0;
        if (stuck > 8 || bestClear < 4) {
            astern = 10;
            stuck = 0;
        }
        if (astern > 0) {
            astern--;
            sailGoal = -1;
            // The rudder works the other way round going backwards
            wheelGoal = -wheelGoal;
        }
    }

    private static int seaLevel(ServerLevel level, Vec3 middle) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(middle).mutable();
        pos.setY(pos.getY() + 8);
        for (int i = 0; i < 32; i++, pos.move(0, -1, 0)) {
            if (level.getFluidState(pos).is(FluidTags.WATER)) return pos.getY();
        }
        return Integer.MIN_VALUE;
    }

    /** @return blocks of open water along a heading, as wide as the ship */
    private static double clearance(ServerLevel level, Vec3 from, int sea, float yaw, double start, double beam) {
        double rad = Math.toRadians(yaw), dx = -Math.sin(rad), dz = Math.cos(rad);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int along = 0; along < SIGHT; along += 2) {
            for (double side = -beam; side <= beam; side += beam) {
                pos.set(from.x + dx * (start + along) + dz * side, sea, from.z + dz * (start + along) - dx * side);
                if (!level.isLoaded(pos) || !level.getFluidState(pos).is(FluidTags.WATER)) return along;
                pos.setY(sea + 1);
                if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return along;
            }
        }
        return SIGHT;
    }
}
