package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.StructureMechanics;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Lying on a bed of a structure by day is only resting, it must not skip to the next morning
 */
@Mixin(Player.class)
public class PlayerSleepMixin {
    @ModifyReturnValue(method = "isSleepingLongEnough", at = @At("RETURN"))
    private boolean prismengine$rest(boolean original) {
        Player self = (Player) (Object) this;
        return original && !(self.level().isDay() && StructureMechanics.sleepingOn(self) != null);
    }
}
