package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.PrismStructure;
import com.furiusmax.prismengine.physics.StructurePayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client side of the helm: while holding it the movement keys steer instead of walking
 */
public final class ClientHelm {
    private ClientHelm() {}

    private static int steering = -1;
    private static BlockPos seat = BlockPos.ZERO;
    private static int turn, sail, lift;
    /** Whether a kinetic gun holds something */
    private static boolean holding;

    public static void kinetic(StructurePayloads.Kinetic message) {
        holding = message.holding();
    }

    /**
     * While holding a structure the wheel of the mouse moves it instead of changing items
     *
     * @param event scroll in the game
     */
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        if (!holding || Minecraft.getInstance().player == null || event.getScrollDeltaY() == 0) return;
        PacketDistributor.sendToServer(new StructurePayloads.Reach((int) Math.signum(event.getScrollDeltaY())));
        event.setCanceled(true);
    }

    public static void sail(StructurePayloads.Sail message) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(message.entity()) instanceof PrismStructure structure) {
            structure.sailed(message.position(), message.turn(), message.wheel(), message.sails(), message.flood(),
                    message.riders(), message.places(), message.rig());
        }
    }

    /** @return the ship the player is steering or working, or {@code null} */
    static PrismStructure controlled() {
        var level = Minecraft.getInstance().level;
        return steering >= 0 && level != null && level.getEntity(steering) instanceof PrismStructure ship ? ship : null;
    }

    /** @return cell of the helm or of the foot of the mast held */
    static BlockPos seat() {
        return seat;
    }

    public static void helm(StructurePayloads.Helm message) {
        steering = message.piloting() ? message.entity() : -1;
        seat = message.seat();
        turn = sail = lift = 0;
    }

    /**
     * Takes the movement keys for the ship
     *
     * @param event movement input of the player
     */
    public static void input(MovementInputUpdateEvent event) {
        if (steering < 0) return;
        var input = event.getInput();
        var options = Minecraft.getInstance().options;
        int nextTurn = (options.keyRight.isDown() ? 1 : 0) - (options.keyLeft.isDown() ? 1 : 0);
        int nextSail = (options.keyUp.isDown() ? 1 : 0) - (options.keyDown.isDown() ? 1 : 0);
        int nextLift = (options.keyJump.isDown() ? 1 : 0) - (options.keySprint.isDown() ? 1 : 0);
        boolean leave = options.keyShift.isDown();
        if (nextTurn != turn || nextSail != sail || nextLift != lift || leave) {
            turn = nextTurn;
            sail = nextSail;
            lift = nextLift;
            PacketDistributor.sendToServer(new StructurePayloads.Steer(steering, turn, sail, lift, leave));
        }
        if (leave) steering = -1;
        input.forwardImpulse = 0;
        input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = false;
        input.jumping = false;
        input.shiftKeyDown = false;
    }

    public static void tick(ClientTickEvent.Post event) {
        var level = Minecraft.getInstance().level;
        if (steering >= 0 && (level == null || level.getEntity(steering) == null)) steering = -1;
        if (level == null) holding = false;
    }
}
