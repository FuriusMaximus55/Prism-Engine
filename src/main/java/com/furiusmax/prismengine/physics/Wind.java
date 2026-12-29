package com.furiusmax.prismengine.physics;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * The wind over the world. It only depends on the place, the time and the weather, so it can be asked for anywhere,
 * loaded or not. Directions are compass degrees as entities use them, towards where the wind blows
 */
public final class Wind {
    private Wind() {}

    /** Set by command, negative while the wind is left to itself */
    private static float fixedYaw, fixedStrength = -1;

    /** @return where the wind at a place blows to */
    public static float yaw(Level level, double x, double z) {
        if (fixedStrength >= 0) return fixedYaw;
        double t = level.getGameTime();
        return Mth.wrapDegrees((float) (150 * Math.sin(t / 19000) + 70 * Math.sin(t / 5300 + 2)
                + 30 * Math.sin(x / 310 + z / 530 + t / 3100)));
    }

    /** @return strength at a place, from 0.15 to 1. There are windy and calm areas, which drift slowly */
    public static float strength(Level level, double x, double z) {
        if (fixedStrength >= 0) return fixedStrength;
        double t = level.getGameTime();
        double value = 0.55 + 0.3 * Math.sin(x / 170 + t / 2600) * Math.sin(z / 210 - t / 3100)
                + 0.08 * Math.sin((x + z) / 61 + t / 400);
        if (level.isThundering()) value += 0.3;
        else if (level.isRaining()) value += 0.15;
        return Mth.clamp((float) value, 0.15f, 1);
    }

    /**
     * How well a square sail catches the wind
     *
     * @param relative where the wind blows to, measured from the bow, positive to the right
     * @param angle turn of the yard from square across the ship, positive to the right
     * @return from a little below 0, backed by a wind from ahead, to 1 running straight before it
     */
    public static double catches(float relative, float angle) {
        double product = Math.cos(Math.toRadians(relative - angle)) * Math.cos(Math.toRadians(angle));
        return product > 0 ? Math.pow(product, 0.7) : product * 0.15;
    }

    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("prism").then(Commands.literal("wind")
                .requires(source -> source.hasPermission(2))
                .executes(c -> tell(c.getSource()))
                .then(Commands.literal("auto").executes(c -> {
                    fixedStrength = -1;
                    return tell(c.getSource());
                }))
                .then(Commands.argument("towards", IntegerArgumentType.integer(-180, 360))
                        .then(Commands.argument("strength", IntegerArgumentType.integer(0, 100)).executes(c -> {
                            fixedYaw = Mth.wrapDegrees((float) IntegerArgumentType.getInteger(c, "towards"));
                            fixedStrength = IntegerArgumentType.getInteger(c, "strength") / 100f;
                            return tell(c.getSource());
                        })))));
    }

    private static int tell(CommandSourceStack source) {
        var at = source.getPosition();
        int yaw = Math.round(yaw(source.getLevel(), at.x, at.z));
        int strength = Math.round(strength(source.getLevel(), at.x, at.z) * 100);
        source.sendSuccess(() -> Component.literal("Wind blows towards " + yaw + " degrees at " + strength + "%"), false);
        return 1;
    }

    static void reset() {
        fixedStrength = -1;
    }
}
