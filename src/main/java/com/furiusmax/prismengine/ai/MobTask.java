package com.furiusmax.prismengine.ai;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;

/**
 * Something a mob can do, written once and run by either of the game's two AI systems: {@link TaskGoal} for goals
 * and {@link TaskBehavior} for brains. An instance belongs to one mob
 */
public interface MobTask {
    /** @return whether there is work for the mob right now. Asked every tick, so it should be cheap */
    boolean canStart(ServerLevel level, Mob mob);

    /** @return whether to carry on */
    boolean canContinue(ServerLevel level, Mob mob);

    default void start(ServerLevel level, Mob mob) {}

    /** One tick of work */
    void tick(ServerLevel level, Mob mob);

    /** Lets go of everything, however the work ended */
    default void stop(ServerLevel level, Mob mob) {}
}
