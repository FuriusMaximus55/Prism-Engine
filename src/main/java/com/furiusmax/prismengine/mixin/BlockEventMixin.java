package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismPlots;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Lids, bells and the like are block events, which have to reach whoever sees the structure
 */
@Mixin(ServerLevel.class)
public class BlockEventMixin {
    @Inject(method = "blockEvent", at = @At("HEAD"))
    private void prismengine$forward(BlockPos pos, Block block, int id, int param, CallbackInfo ci) {
        PrismPlots.blockEvent((ServerLevel) (Object) this, pos, id, param);
    }
}
