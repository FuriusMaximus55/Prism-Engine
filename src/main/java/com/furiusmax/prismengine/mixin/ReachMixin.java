package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismPlots;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The reach to a block of a structure is measured to where it is seen, not to where it is kept
 */
@Mixin(Player.class)
public class ReachMixin {
    @Inject(method = "canInteractWithBlock", at = @At("HEAD"), cancellable = true)
    private void prismengine$reach(BlockPos pos, double distance, CallbackInfoReturnable<Boolean> cir) {
        Boolean reaches = PrismPlots.reaches((Player) (Object) this, pos, distance);
        if (reaches != null) cir.setReturnValue(reaches);
    }
}
