package com.furiusmax.prismengine.ai;

import java.util.EnumSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * A {@link MobTask} as a goal
 */
public class TaskGoal extends Goal {
    private final Mob mob;
    private final MobTask task;

    public TaskGoal(Mob mob, MobTask task) {
        this.mob = mob;
        this.task = task;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return mob.level() instanceof ServerLevel level && task.canStart(level, mob);
    }

    @Override
    public boolean canContinueToUse() {
        return mob.level() instanceof ServerLevel level && task.canContinue(level, mob);
    }

    @Override
    public void start() {
        task.start((ServerLevel) mob.level(), mob);
    }

    @Override
    public void tick() {
        task.tick((ServerLevel) mob.level(), mob);
    }

    @Override
    public void stop() {
        task.stop((ServerLevel) mob.level(), mob);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }
}
