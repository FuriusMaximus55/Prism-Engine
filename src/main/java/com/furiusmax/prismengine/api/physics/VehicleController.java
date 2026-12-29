package com.furiusmax.prismengine.api.physics;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Decides how a body moves. One instance drives one body. Register its type with
 * {@link PrismPhysics#registerController} so it survives a world reload.
 */
public interface VehicleController {
    /** @return id the type was registered with */
    ResourceLocation id();

    /**
     * Called once a tick while nothing else holds the body. Move it with {@link PhysicsBody#tryMove} and
     * {@link PhysicsBody#tryRotate}
     *
     * @param body the body being driven
     */
    void tick(PhysicsBody body);

    /**
     * A player took the controls, their movement keys now arrive through {@link #input}
     *
     * @param body the body being driven
     * @param player the new pilot
     * @param seat block the pilot has to stay close to
     */
    default void controlsTaken(PhysicsBody body, ServerPlayer player, BlockPos seat) {}

    /**
     * The pilot let go, walked away or left
     *
     * @param body the body being driven
     */
    default void controlsReleased(PhysicsBody body) {}

    /**
     * The keys of the pilot changed. They stay as told until the next call
     *
     * @param body the body being driven
     * @param input keys held now
     */
    default void input(PhysicsBody body, ControlInput input) {}

    /**
     * Called instead of {@link #tick} while a kinetic gun carries the body
     *
     * @param body the body being carried
     */
    default void held(PhysicsBody body) {}

    /**
     * A kinetic gun let go, a good moment to forget any speed
     *
     * @param body the body let go of
     */
    default void released(PhysicsBody body) {}

    /** @return what has to be remembered when the world is saved */
    default CompoundTag save() {
        return new CompoundTag();
    }

    /** @param tag what {@link #save} returned */
    default void load(CompoundTag tag) {}
}
