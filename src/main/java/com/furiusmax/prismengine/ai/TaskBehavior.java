package com.furiusmax.prismengine.ai;

import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.Behavior;

/**
 * A {@link MobTask} as a brain behavior. It is an ordinary {@link Behavior}, so it goes into a vanilla brain and
 * into a SmartBrainLib activity alike
 *
 * @param <E> kind of mob
 */
public class TaskBehavior<E extends Mob> extends Behavior<E> {
    /** Long enough never to be cut short, the task says when it is done */
    private static final int DURATION = 1_000_000;
    private final MobTask task;

    public TaskBehavior(MobTask task) {
        super(Map.of(), DURATION, DURATION);
        this.task = task;
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, E mob) {
        return task.canStart(level, mob);
    }

    @Override
    protected boolean canStillUse(ServerLevel level, E mob, long gameTime) {
        return task.canContinue(level, mob);
    }

    @Override
    protected void start(ServerLevel level, E mob, long gameTime) {
        task.start(level, mob);
    }

    @Override
    protected void tick(ServerLevel level, E mob, long gameTime) {
        task.tick(level, mob);
    }

    @Override
    protected void stop(ServerLevel level, E mob, long gameTime) {
        task.stop(level, mob);
    }
}
