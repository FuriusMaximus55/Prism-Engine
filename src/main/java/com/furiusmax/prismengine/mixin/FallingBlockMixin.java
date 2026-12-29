package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismPlots;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Sand and gravel of a structure hold together with it instead of falling into the void
 */
@Mixin(FallingBlock.class)
public class FallingBlockMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void prismengine$hold(BlockState state, ServerLevel level, BlockPos pos, RandomSource random,
                                  CallbackInfo ci) {
        if (PrismPlots.isStorage(level)) ci.cancel();
    }
}
