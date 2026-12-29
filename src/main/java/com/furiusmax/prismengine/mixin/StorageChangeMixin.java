package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismPlots;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tells a structure that one of its blocks changed, whatever changed it
 */
@Mixin(LevelChunk.class)
public class StorageChangeMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void prismengine$changed(BlockPos pos, BlockState state, boolean moving,
                                     CallbackInfoReturnable<BlockState> cir) {
        if (cir.getReturnValue() != null) PrismPlots.changed(((LevelChunk) (Object) this).getLevel(), pos);
    }
}
