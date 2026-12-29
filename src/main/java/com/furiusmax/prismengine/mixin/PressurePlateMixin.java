package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismPlots;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A pressure plate of a structure weighs what stands where it is seen
 */
@Mixin(BasePressurePlateBlock.class)
public class PressurePlateMixin {
    @Inject(method = "getEntityCount", at = @At("HEAD"), cancellable = true)
    private static void prismengine$count(Level level, AABB box, Class<? extends Entity> type,
                                          CallbackInfoReturnable<Integer> cir) {
        Integer count = PrismPlots.entitiesOn(level, box, type);
        if (count != null) cir.setReturnValue(count);
    }
}
