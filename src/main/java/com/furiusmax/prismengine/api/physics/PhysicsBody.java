package com.furiusmax.prismengine.api.physics;

import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;

/**
 * Blocks moving as one piece. A "cell" is a position inside the body, which does not change while it moves
 */
public interface PhysicsBody {
    /** @return the entity standing for this body in the world */
    Entity entity();

    /** @return read only view of its blocks by cell */
    Map<BlockPos, BlockState> blocks();

    /**
     * @param cell position inside the body, fractions allowed
     * @return where that is in the world right now
     */
    Vec3 toWorld(Vec3 cell);

    /**
     * @param world position in the world
     * @return the same point in cells
     */
    Vec3 toCells(Vec3 world);

    /** @return copy of its orientation */
    Quaterniond rotation();

    /** @return compass angle its south side faces, in the degrees entities use */
    float heading();

    /** @return weight, by the block weights of the config */
    double mass();

    /** @return center of mass, in the world */
    Vec3 centerOfMass();

    /** @return blocks it moved during the last tick */
    Vec3 velocity();

    /** @return everyone standing on it right now */
    List<Entity> passengers();

    /**
     * Moves it, unless that would push more of it into the terrain
     *
     * @param offset blocks to move
     * @return whether it moved
     */
    boolean tryMove(Vec3 offset);

    /**
     * Turns it around its pivot, unless that would push more of it into the terrain
     *
     * @param rotation new orientation
     * @return whether it turned
     */
    boolean tryRotate(Quaterniond rotation);

    /**
     * Moves and turns it through anything
     *
     * @param offset blocks to move
     * @param rotation new orientation
     */
    void place(Vec3 offset, Quaterniond rotation);

    /** @return what drives it, or {@code null} if it stays still */
    @Nullable
    VehicleController controller();

    /**
     * Sets what drives it from now on. A body with a controller is loose: it no longer counts as anchored
     *
     * @param controller new controller, or {@code null} to leave the body where it is
     */
    void setController(@Nullable VehicleController controller);

    /** @return player at the controls, or {@code null} */
    @Nullable
    ServerPlayer pilot();

    /**
     * Gives a player the controls. They keep them while within five blocks of the seat
     *
     * @param player the pilot
     * @param seat cell the pilot has to stay close to
     * @return whether they have them now, false without a controller
     */
    boolean takeControls(ServerPlayer player, BlockPos seat);

    /** Takes the controls away from the pilot */
    void releaseControls();

    /** Turns it back into blocks of the world */
    void disassemble();
}
