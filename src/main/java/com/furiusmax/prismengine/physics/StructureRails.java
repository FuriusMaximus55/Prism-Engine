package com.furiusmax.prismengine.physics;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;

/**
 * Minecarts on the rails of a structure. The game looks for rails among the blocks of the world, so the ride is
 * worked out here, in cells, and then placed wherever the structure is
 */
public final class StructureRails {
    private StructureRails() {}

    private static final double FASTEST = 0.4, ABOVE = 0.0625, SLOPE = 0.0078125;

    /** A rail by cell, with the two ends of the track inside it */
    private record Track(BlockPos cell, BlockState state, Vec3 from, Vec3 to) {}

    @Nullable
    private static Track track(PrismStructure structure, BlockPos cell) {
        BlockState state = structure.cells().get(cell);
        if (state == null || !(state.getBlock() instanceof BaseRailBlock rail)) return null;
        RailShape shape = state.getValue(rail.getShapeProperty());
        // Ends in the block, x and z from the middle of it, y from its floor
        double[] e = switch (shape) {
            case NORTH_SOUTH -> new double[]{0, 0, -0.5, 0, 0, 0.5};
            case EAST_WEST -> new double[]{-0.5, 0, 0, 0.5, 0, 0};
            case ASCENDING_EAST -> new double[]{-0.5, 0, 0, 0.5, 1, 0};
            case ASCENDING_WEST -> new double[]{-0.5, 1, 0, 0.5, 0, 0};
            case ASCENDING_NORTH -> new double[]{0, 1, -0.5, 0, 0, 0.5};
            case ASCENDING_SOUTH -> new double[]{0, 0, -0.5, 0, 1, 0.5};
            case SOUTH_EAST -> new double[]{0, 0, 0.5, 0.5, 0, 0};
            case SOUTH_WEST -> new double[]{0, 0, 0.5, -0.5, 0, 0};
            case NORTH_WEST -> new double[]{0, 0, -0.5, -0.5, 0, 0};
            case NORTH_EAST -> new double[]{0, 0, -0.5, 0.5, 0, 0};
        };
        Vec3 middle = new Vec3(cell.getX() + 0.5, cell.getY() + ABOVE, cell.getZ() + 0.5);
        return new Track(cell, state, middle.add(e[0], e[1], e[2]), middle.add(e[3], e[4], e[5]));
    }

    /** The rail at a point in cells, or right under it as at the top of a slope */
    @Nullable
    private static Track at(PrismStructure structure, Vec3 point) {
        BlockPos cell = BlockPos.containing(point.x, point.y + 0.1, point.z);
        Track found = track(structure, cell);
        return found != null ? found : track(structure, cell.below());
    }

    static boolean onRail(PrismStructure structure, StructureFrame frame, AbstractMinecart cart) {
        return at(structure, frame.toCells(cart.position())) != null;
    }

    /** @return direction in cells of the rail under a point, or {@code null} */
    @Nullable
    static Vec3 direction(PrismStructure structure, Vec3 point) {
        Track track = at(structure, point);
        return track == null ? null : track.to.subtract(track.from);
    }

    /**
     * Server: moves a minecart one tick along the rails of a structure
     *
     * @return whether it was on one
     */
    public static boolean ride(AbstractMinecart cart) {
        for (PrismStructure structure : PrismStructure.in(cart.level())) {
            if (!structure.getBoundingBox().inflate(1.5).intersects(cart.getBoundingBox())) continue;
            StructureFrame frame = structure.frame();
            Track track = at(structure, frame.toCells(cart.position()));
            if (track != null) {
                ride(cart, structure, frame, track);
                return true;
            }
        }
        return false;
    }

    private static void ride(AbstractMinecart cart, PrismStructure structure, StructureFrame frame, Track track) {
        // The game has just pulled it down in the world, which on a leaning deck would push it along
        Vec3 motion = frame.unturn(cart.getDeltaMovement().add(0, cart.getGravity(), 0));
        Vec3 point = frame.toCells(cart.position());
        Vec3 line = track.to.subtract(track.from);
        Vec3 flat = new Vec3(line.x, 0, line.z);
        double length = flat.length();
        Vec3 along = flat.scale(1 / length);
        double t = Math.clamp(point.subtract(track.from).dot(along) / length, 0, 1);
        double speed = motion.x * along.x + motion.z * along.z;

        if (line.y > 0) speed -= SLOPE;
        else if (line.y < 0) speed += SLOPE;
        if (cart.getFirstPassenger() instanceof Player rider && rider.zza > 0 && Math.abs(speed) < 0.1) {
            Vec3 look = frame.unturn(rider.getLookAngle());
            speed += look.x * along.x + look.z * along.z >= 0 ? 0.01 : -0.01;
        }
        if (track.state.is(Blocks.POWERED_RAIL)) {
            if (!track.state.getValue(PoweredRailBlock.POWERED)) {
                speed = Math.abs(speed) < 0.03 ? 0 : speed * 0.5;
            } else if (Math.abs(speed) > 0.01) {
                speed += Math.signum(speed) * 0.06;
            } else if (solid(structure, track.from.subtract(along.scale(0.5)))) {
                speed = 0.02;
            } else if (solid(structure, track.to.add(along.scale(0.5)))) {
                speed = -0.02;
            }
        } else if (track.state.is(Blocks.ACTIVATOR_RAIL)) {
            BlockPos at = BlockPos.containing(cart.position());
            cart.activateMinecart(at.getX(), at.getY(), at.getZ(), track.state.getValue(PoweredRailBlock.POWERED));
        }
        speed = Math.clamp(speed * (cart.isVehicle() ? 0.997 : 0.98), -FASTEST, FASTEST);

        t += speed / length;
        Vec3 next = track.from.add(line.scale(Math.clamp(t, 0, 1)));
        Vec3 heading = along;
        if (t > 1 || t < 0) {
            // Over an end: on to the rail that starts there
            boolean forward = t > 1;
            Vec3 end = forward ? track.to : track.from;
            Vec3 out = along.scale(forward ? 1 : -1);
            double over = (forward ? t - 1 : -t) * length;
            Track beyond = at(structure, end.add(out.scale(0.01)));
            if (beyond != null && !beyond.cell.equals(track.cell)) {
                boolean atFrom = beyond.from.distanceToSqr(end) < beyond.to.distanceToSqr(end);
                Vec3 first = atFrom ? beyond.from : beyond.to, last = atFrom ? beyond.to : beyond.from;
                Vec3 course = last.subtract(first);
                double run = Math.hypot(course.x, course.z);
                next = first.add(course.scale(Math.min(1, over / run)));
                heading = new Vec3(course.x / run, 0, course.z / run);
                speed = Math.abs(speed);
            } else if (solid(structure, end.add(out.scale(0.3)))) {
                speed *= -0.5;
                next = end;
            } else {
                // Off the end of the track
                next = end.add(out.scale(Math.max(over, 0.05)));
            }
        }
        Vec3 world = frame.toWorld(next);
        cart.setPos(world.x, world.y, world.z);
        cart.setDeltaMovement(frame.turn(heading.scale(speed)));
        cart.resetFallDistance();
    }

    private static boolean solid(PrismStructure structure, Vec3 point) {
        BlockState state = structure.cells().get(BlockPos.containing(point.x, point.y + 0.1, point.z));
        return state != null && !(state.getBlock() instanceof BaseRailBlock) && state.blocksMotion();
    }
}
