package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.KineticGunItem;
import com.furiusmax.prismengine.physics.PrismStructure;
import com.furiusmax.prismengine.physics.StructureFrame;
import com.furiusmax.prismengine.physics.StructurePayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaterniond;

/**
 * Looking at and mining the blocks of a moving structure. The game only knows about blocks in the world, so the
 * aim and the progress are tracked here.
 */
public final class StructureMining {
    private StructureMining() {}

    private static PrismStructure target;
    private static BlockPos cell;
    private static float progress;
    private static int cooldown;
    /** Face of the aimed block and the point hit, relative to its corner */
    private static Direction face;
    private static Vec3 point;

    /** @return structure under the crosshair, or {@code null} */
    static PrismStructure target() {
        return target;
    }

    /** @return block under the crosshair */
    static BlockPos cell() {
        return cell;
    }

    /** @return crack stage from 0 to 9, or -1 while intact */
    static int stage() {
        return progress <= 0 ? -1 : Math.min(9, (int) (progress * 10));
    }

    /**
     * Finds what is aimed at and advances the mining
     *
     * @param event end of the client tick
     */
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused()) return;
        aim(mc);
        if (cooldown > 0) cooldown--;
        if (target == null || mc.screen != null || cooldown > 0 || !mc.options.keyAttack.isDown()) {
            progress = 0;
            return;
        }
        BlockState state = target.cells().get(cell);
        BlockPos at = BlockPos.containing(target.center(cell));
        progress += mc.player.isCreative() ? 1 : state.getDestroyProgress(mc.player, mc.level, at);
        mc.player.swing(InteractionHand.MAIN_HAND);
        if (progress >= 1) {
            PacketDistributor.sendToServer(new StructurePayloads.Mine(target.getId(), cell));
            progress = 0;
            cooldown = 5;
        }
    }

    /** Nearest structure block in reach that is closer than what the game itself is aiming at */
    private static void aim(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition();
        Vec3 end = eye.add(mc.player.getViewVector(1).scale(mc.player.blockInteractionRange()));
        double best = mc.hitResult == null || mc.hitResult.getType() == HitResult.Type.MISS
                ? Double.MAX_VALUE : mc.hitResult.getLocation().distanceToSqr(eye);
        PrismStructure found = null;
        BlockPos at = null;
        for (PrismStructure structure : PrismStructure.in(mc.level)) {
            if (!structure.getBoundingBox().inflate(mc.player.blockInteractionRange()).contains(eye)) continue;
            // Walks only the cells the look goes through, however big the structure is
            // In the space of its cells, where it is upright whatever its rotation
            StructureFrame frame = structure.frame();
            Vec3 from = frame.toCells(eye), to = frame.toCells(end);
            BlockHitResult hit = BlockGetter.traverseBlocks(from, to, structure,
                    (s, pos) -> {
                        BlockState state = s.cells().get(pos);
                        if (state == null) return null;
                        Vec3 corner = Vec3.atLowerCornerOf(pos);
                        var found1 = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                                .clip(from.subtract(corner), to.subtract(corner), BlockPos.ZERO);
                        // In the space of the block, keeping which block it was
                        return found1 == null ? null : new BlockHitResult(found1.getLocation(),
                                found1.getDirection(), pos.immutable(), false);
                    }, s -> null);
            if (hit == null) continue;
            double distance = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getBlockPos())).distanceToSqr(from);
            if (distance >= best) continue;
            best = distance;
            face = hit.getDirection();
            point = hit.getLocation();
            found = structure;
            at = hit.getBlockPos();
        }
        if (found != target || (at != null && !at.equals(cell))) progress = 0;
        target = found;
        cell = at;
    }

    /**
     * Uses blocks of a structure, and keeps a click on it from also reaching the terrain behind
     *
     * @param event attack, use or pick
     */
    public static void input(InputEvent.InteractionKeyMappingTriggered event) {
        var mc = Minecraft.getInstance();
        if (target == null || mc.player == null) return;
        // The gun acts on the whole structure, not on the block
        if (event.isUseItem() && mc.player.getItemInHand(event.getHand()).getItem() instanceof KineticGunItem) return;
        boolean behind = mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK;
        if (event.isUseItem()) {
            var stack = mc.player.getItemInHand(event.getHand());
            BlockState state = target.cells().get(cell);
            // Food and bows are left to the game unless the block has something to open
            if (!behind && stack.getUseDuration(mc.player) > 0 && !(state.getBlock() instanceof EntityBlock)) return;
            PacketDistributor.sendToServer(new StructurePayloads.Use(target.getId(), cell, face, point));
            mc.player.swing(event.getHand());
        } else if (!event.isAttack()) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    /**
     * The server changed blocks of a structure
     *
     * @param message what changed
     */
    public static void changed(StructurePayloads.Changed message) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(message.entity()) instanceof PrismStructure structure) {
            message.changes().forEach(structure::apply);
            if (structure == target && !structure.cells().containsKey(cell)) {
                target = null;
                progress = 0;
            }
        }
    }

    /**
     * A block of a structure had a block event
     *
     * @param message which one
     */
    public static void event(StructurePayloads.Event message) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(message.entity()) instanceof PrismStructure structure) {
            structure.event(message.cell(), message.id(), message.param());
        }
    }

    /**
     * A structure starts turning
     *
     * @param message from where to where
     */
    public static void turn(StructurePayloads.Turn message) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(message.entity()) instanceof PrismStructure structure) {
            structure.turn(new Quaterniond(message.from()), new Quaterniond(message.to()), message.ticks());
        }
    }

    /**
     * A flying structure moved
     *
     * @param message where it is and where it is going
     */
    public static void motion(StructurePayloads.Motion message) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(message.entity()) instanceof PrismStructure structure) {
            structure.motion(message.position(), message.velocity());
        }
    }
}
