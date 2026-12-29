package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.StructureMechanics;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Quaterniond;
import org.joml.Quaternionf;

/**
 * The game only lies someone down towards north, south, east or west. On a structure they lie along the bed,
 * whichever way it points and leans
 */
public final class ClientSleep {
    private ClientSleep() {}

    /** Whether the pose was pushed for the entity being drawn */
    private static boolean turned;

    public static void before(RenderLivingEvent.Pre<?, ?> event) {
        var sleeper = event.getEntity();
        var bed = StructureMechanics.sleepingOn(sleeper);
        Direction drawn = sleeper.getBedOrientation();
        if (bed == null || drawn == null) return;
        // Undo the four-way turn the game is about to apply and put the real one of the bed in its place
        float facing = bed.state().getValue(BedBlock.FACING).toYRot();
        Quaterniond extra = bed.structure().orientation(event.getPartialTick())
                .rotateY(-Math.toRadians(facing))
                .rotateY(Math.toRadians(drawn.toYRot()));
        event.getPoseStack().pushPose();
        event.getPoseStack().mulPose(new Quaternionf(extra));
        turned = true;
    }

    public static void after(RenderLivingEvent.Post<?, ?> event) {
        if (!turned) return;
        event.getPoseStack().popPose();
        turned = false;
    }

    /** Looks along the bed in first person too */
    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        var client = Minecraft.getInstance();
        if (client.player == null || !client.options.getCameraType().isFirstPerson()) return;
        var bed = StructureMechanics.sleepingOn(client.player);
        if (bed == null) return;
        event.setYaw(bed.state().getValue(BedBlock.FACING).toYRot() + bed.structure().heading() - 180);
    }
}
