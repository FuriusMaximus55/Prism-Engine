package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.PrismStructure;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.joml.Quaterniond;

/**
 * Gives the blocks of structures the life the game gives blocks in the world: smoke and flames, crackling,
 * lids that swing
 */
public final class StructureEffects {
    private StructureEffects() {}

    /** Added to particles and sounds while a structure block is being animated, zero the rest of the time */
    public static double offsetX, offsetY, offsetZ;

    private static final RandomSource RANDOM = RandomSource.create();
    /** Structure the player goes with, and its orientation the camera has followed so far */
    private static PrismStructure riding;
    private static final Quaterniond followed = new Quaterniond();

    /**
     * Turns the view along with the structure every frame. Once a tick would be seen as small jerks
     *
     * @param event before a frame is drawn
     */
    public static void frame(RenderFrameEvent.Pre event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || riding == null || riding.isRemoved() || mc.isPaused()) return;
        Quaterniond now = riding.orientation(event.getPartialTick().getGameTimeDeltaPartialTick(true));
        float yaw = PrismStructure.yawBetween(followed, now);
        followed.set(now);
        if (yaw == 0) return;
        mc.player.setYRot(mc.player.getYRot() + yaw);
        mc.player.yRotO += yaw;
        mc.player.yHeadRot += yaw;
        mc.player.yHeadRotO += yaw;
        mc.player.yBodyRot += yaw;
        mc.player.yBodyRotO += yaw;
    }

    /**
     * Animates the structures around the player
     *
     * @param event end of the client tick
     */
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused()) return;
        PrismStructure under = null;
        for (PrismStructure structure : PrismStructure.in(mc.level)) {
            structure.lateTick();
            structure.seatOthers();
            structure.placeRiders();
            if (under == null && structure.carryLocal(mc.player)) under = structure;
            if (!structure.getBoundingBox().inflate(32).contains(mc.player.position())) continue;
            BlockPos around = BlockPos.containing(structure.frame().toCells(mc.player.position()));
            // The same random sampling the game uses for the blocks of the world
            for (int i = 0; i < 667; i++) {
                BlockPos cell = around.offset(RANDOM.nextInt(16) - RANDOM.nextInt(16),
                        RANDOM.nextInt(16) - RANDOM.nextInt(16), RANDOM.nextInt(16) - RANDOM.nextInt(16));
                BlockState state = structure.cells().get(cell);
                if (state == null) continue;
                BlockPos kept = structure.kept(cell);
                moveTo(structure.center(cell).subtract(0.5, 0.5, 0.5), kept);
                state.getBlock().animateTick(state, mc.level, kept, RANDOM);
            }
            structure.visuals().forEach((cell, entity) -> {
                BlockState state = structure.cells().get(cell);
                if (state == null) return;
                moveTo(structure.center(cell).subtract(0.5, 0.5, 0.5), entity.getBlockPos());
                animate(mc, state, entity, entity.getType());
            });
            offsetX = offsetY = offsetZ = 0;
        }
        if (under != null && under != riding) followed.set(under.orientation(0));
        riding = under;
    }

    private static void moveTo(Vec3 seen, BlockPos kept) {
        offsetX = seen.x - kept.getX();
        offsetY = seen.y - kept.getY();
        offsetZ = seen.z - kept.getZ();
    }

    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> void animate(Minecraft mc, BlockState state, BlockEntity entity,
                                                        BlockEntityType<T> type) {
        BlockEntityTicker<T> ticker = state.getTicker(mc.level, type);
        if (ticker != null) ticker.tick(mc.level, entity.getBlockPos(), state, (T) entity);
    }
}
