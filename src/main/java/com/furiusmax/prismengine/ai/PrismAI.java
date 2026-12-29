package com.furiusmax.prismengine.ai;

import com.furiusmax.prismengine.PrismConfig;
import com.google.common.collect.ImmutableList;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Teaching mobs what the engine knows. Any mob can learn it:
 * <pre>
 * PrismAI.teach(mob, new SailTask());                  // goals
 * new TaskBehavior&lt;&gt;(new SailTask())                   // for a brain or a SmartBrainLib activity
 * </pre>
 */
public final class PrismAI {
    private PrismAI() {}

    /** Brain each villager has already learned in. They are given new ones when their job changes */
    private static final Map<Villager, Brain<?>> TAUGHT = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Gives a mob a task through its goals
     *
     * @param mob who learns it
     * @param task one instance for this mob only
     */
    public static void teach(Mob mob, MobTask task) {
        mob.goalSelector.addGoal(1, new TaskGoal(mob, task));
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((EntityTickEvent.Pre e) -> {
            if (e.getEntity() instanceof Villager villager && !villager.level().isClientSide
                    && PrismConfig.VILLAGERS_SAIL.get() && TAUGHT.get(villager) != villager.getBrain()) {
                villager.getBrain().addActivity(Activity.CORE, 0,
                        ImmutableList.of(new TaskBehavior<Villager>(new SailTask())));
                TAUGHT.put(villager, villager.getBrain());
            }
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(
                Commands.literal("prism").then(Commands.literal("ai")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("sail")
                                .then(Commands.argument("targets", EntityArgument.entities()).executes(c -> {
                                    int taught = 0;
                                    for (Entity entity : EntityArgument.getEntities(c, "targets")) {
                                        if (entity instanceof Mob mob) {
                                            teach(mob, new SailTask());
                                            taught++;
                                        }
                                    }
                                    int count = taught;
                                    c.getSource().sendSuccess(
                                            () -> Component.literal(count + " mobs learned to sail"), false);
                                    return count;
                                }))))));
    }
}
