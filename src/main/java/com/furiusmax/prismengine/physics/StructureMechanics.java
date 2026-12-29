package com.furiusmax.prismengine.physics;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;

/**
 * What blocks do to those around them. The game asks the blocks of the world, where a structure has none, so the
 * questions are answered here with the blocks of the structure
 */
public final class StructureMechanics {
    private StructureMechanics() {}

    /** Height of the sleeper above the floor of the bed cell, as in the game */
    private static final double BED_HEIGHT = 0.6875;

    /** A block of a structure, by cell */
    public record Floor(PrismStructure structure, BlockPos cell, BlockState state) {
        /** @return level the block is told it is in, which is where its changes have to be made */
        public Level level(Entity entity) {
            Level level = entity.level();
            return level instanceof ServerLevel server ? PrismPlots.storage(server.getServer()) : level;
        }

        public BlockPos pos() {
            return structure.kept(cell);
        }
    }

    private static boolean near(PrismStructure structure, Entity entity) {
        return structure.getBoundingBox().inflate(1.5).intersects(entity.getBoundingBox());
    }

    /** @return the block of a structure right under an entity, or {@code null} */
    @Nullable
    public static Floor floor(Entity entity) {
        for (PrismStructure structure : PrismStructure.in(entity.level())) {
            if (entity == structure || !near(structure, entity)) continue;
            BlockPos cell = BlockPos.containing(structure.frame().toCells(entity.position().add(0, -0.2, 0)));
            BlockState state = structure.cells().get(cell);
            if (state != null) return new Floor(structure, cell, state);
        }
        return null;
    }

    /** Cobweb, cactus, fire, campfire, tripwire, pressure plates and the rest: whatever the entity is touching */
    public static void touch(Entity entity) {
        if (entity instanceof PrismStructure || entity.isSpectator()) return;
        for (PrismStructure structure : PrismStructure.in(entity.level())) {
            if (!near(structure, entity)) continue;
            Vec3 middle = structure.frame().toCells(entity.getBoundingBox().getCenter());
            AABB box = AABB.ofSize(middle, entity.getBbWidth(), entity.getBbHeight(), entity.getBbWidth())
                    .deflate(1.0E-5);
            for (BlockPos cell : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                    BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
                BlockState state = structure.cells().get(cell);
                if (state == null) continue;
                // A portal takes the entity from where it is seen, not from where the block is kept
                if (state.getBlock() instanceof Portal portal) {
                    if (entity.canUsePortal(false)) entity.setAsInsidePortal(portal, entity.blockPosition());
                    continue;
                }
                if (state.getBlock() instanceof HoneyBlock) slide(structure, cell, entity);
                Floor touched = new Floor(structure, cell.immutable(), state);
                state.entityInside(touched.level(entity), touched.pos(), entity);
            }
        }
        if (!entity.onGround()) return;
        Floor floor = floor(entity);
        if (floor != null) floor.state().getBlock().stepOn(floor.level(entity), floor.pos(), floor.state(), entity);
    }

    /** Sticking to the side of a honey block slows the fall, as the game does for those in the world */
    private static void slide(PrismStructure structure, BlockPos cell, Entity entity) {
        Vec3 motion = entity.getDeltaMovement();
        if (entity.onGround() || motion.y > -0.08) return;
        Vec3 at = structure.frame().toCells(entity.position());
        double reach = 0.4375 + entity.getBbWidth() / 2;
        if (at.y > cell.getY() + 0.9375 || Math.abs(cell.getX() + 0.5 - at.x) + 1.0E-7 < reach
                && Math.abs(cell.getZ() + 0.5 - at.z) + 1.0E-7 < reach) return;
        double keep = motion.y < -0.13 ? -0.05 / motion.y : 1;
        entity.setDeltaMovement(motion.x * keep, -0.05, motion.z * keep);
        entity.resetFallDistance();
    }

    /**
     * @return the block of a structure an entity is in, or {@code null}. Powder snow and scaffolding ask for it
     */
    @Nullable
    public static BlockState inside(Entity entity) {
        for (PrismStructure structure : PrismStructure.in(entity.level())) {
            if (entity == structure || !near(structure, entity)) continue;
            BlockState state = structure.cells().get(BlockPos.containing(
                    structure.frame().toCells(entity.position().add(0, 0.05, 0))));
            if (state != null) return state;
        }
        return null;
    }

    /** @return whether an entity is on a ladder, vine or scaffolding of a structure */
    public static boolean climbing(LivingEntity entity) {
        if (entity.isSpectator()) return false;
        for (PrismStructure structure : PrismStructure.in(entity.level())) {
            if (near(structure, entity) && climbing(structure, structure.frame(), entity)) return true;
        }
        return false;
    }

    static boolean climbing(PrismStructure structure, StructureFrame frame, LivingEntity entity) {
        BlockPos cell = BlockPos.containing(frame.toCells(entity.position().add(0, 0.05, 0)));
        BlockState state = structure.cells().get(cell);
        if (state == null) return false;
        if (state.is(BlockTags.CLIMBABLE) || state.isLadder(entity.level(), structure.kept(cell), entity)) return true;
        // An open trapdoor on top of a ladder is one more rung
        if (!(state.getBlock() instanceof TrapDoorBlock) || !state.getValue(TrapDoorBlock.OPEN)) return false;
        BlockState below = structure.cells().get(cell.below());
        return below != null && below.is(Blocks.LADDER)
                && below.getValue(LadderBlock.FACING) == state.getValue(TrapDoorBlock.FACING);
    }

    /** @return where in cells a sleeper lies on a bed, given the cell of its head */
    private static Vec3 lying(BlockPos head) {
        return new Vec3(head.getX() + 0.5, head.getY() + BED_HEIGHT, head.getZ() + 0.5);
    }

    /** @return head cell of the bed an entity lies on, or {@code null} */
    @Nullable
    static BlockPos bedUnder(PrismStructure structure, StructureFrame frame, Entity entity) {
        Vec3 at = frame.toCells(entity.position());
        BlockPos middle = BlockPos.containing(at);
        BlockPos best = null;
        // Some leeway, a client is a little behind the server
        double closest = 1.5 * 1.5;
        for (BlockPos cell : BlockPos.betweenClosed(middle.offset(-1, -1, -1), middle.offset(1, 1, 1))) {
            BlockState state = structure.cells().get(cell);
            if (state == null || !(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != BedPart.HEAD) {
                continue;
            }
            double distance = lying(cell).distanceToSqr(at);
            if (distance < closest) {
                closest = distance;
                best = cell.immutable();
            }
        }
        return best;
    }

    /** @return the bed of a structure an entity is sleeping on, or {@code null} */
    @Nullable
    public static Floor sleepingOn(LivingEntity entity) {
        if (!entity.isSleeping()) return null;
        for (PrismStructure structure : PrismStructure.in(entity.level())) {
            if (!near(structure, entity)) continue;
            BlockPos head = bedUnder(structure, structure.frame(), entity);
            if (head != null) return new Floor(structure, head, structure.cells().get(head));
        }
        return null;
    }

    /** @return compass direction a sleeper faces, the closest of four to where the bed points now */
    public static Direction bedFacing(Floor bed) {
        return Direction.fromYRot(bed.state().getValue(BedBlock.FACING).toYRot() + bed.structure().heading());
    }

    /** Keeps the sleepers on their beds while the structure moves */
    static void holdSleepers(PrismStructure structure, StructureFrame before, StructureFrame now) {
        for (Player player : structure.level().players()) {
            if (!player.isSleeping() || !near(structure, player)) continue;
            BlockPos head = bedUnder(structure, before, player);
            if (head == null) continue;
            Vec3 from = before.toWorld(lying(head)), to = now.toWorld(lying(head));
            player.setPos(to.x, to.y, to.z);
            if (structure.level().isClientSide) {
                player.xo = player.xOld = from.x;
                player.yo = player.yOld = from.y;
                player.zo = player.zOld = from.z;
            }
        }
    }

    /** Server: a player used a bed of a structure */
    static void lieDown(ServerPlayer player, PrismStructure structure, BlockPos cell, BlockState state) {
        BlockPos head = state.getValue(BedBlock.PART) == BedPart.HEAD ? cell
                : cell.relative(state.getValue(BedBlock.FACING));
        BlockState top = structure.cells().get(head);
        if (top == null || !(top.getBlock() instanceof BedBlock) || player.isSleeping() || player.isPassenger()) return;
        ServerLevel level = player.serverLevel();
        if (!level.dimensionType().bedWorks()) {
            player.displayClientMessage(Component.literal("You cannot sleep in this dimension"), true);
            return;
        }
        Vec3 spot = structure.frame().toWorld(lying(head));
        for (Player other : level.players()) {
            if (other.isSleeping() && other.position().distanceToSqr(spot) < 0.25) {
                player.displayClientMessage(Component.literal("This bed is occupied"), true);
                return;
            }
        }
        player.startSleeping(BlockPos.containing(spot));
        player.setPos(spot.x, spot.y, spot.z);
        player.connection.teleport(spot.x, spot.y, spot.z, player.getYRot(), player.getXRot());
        level.updateSleepingPlayerList();
    }

    /** The game would throw them out for having no bed in the world, or for lying down by day */
    static void keepSleeping(CanContinueSleepingEvent event) {
        if (sleepingOn(event.getEntity()) != null) event.setContinueSleeping(true);
    }
}
