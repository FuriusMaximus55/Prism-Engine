package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismPlots;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A container checks now and then who still has it open by looking around it. In storage there is nobody, so
 * that check would miscount and leave lids inverted. Opening and closing keep the count on their own.
 */
@Mixin(ContainerOpenersCounter.class)
public class OpenersCounterMixin {
    @Inject(method = "recheckOpeners", at = @At("HEAD"), cancellable = true)
    private void prismengine$keep(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (PrismPlots.isStorage(level)) ci.cancel();
    }
}
