package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismPlots;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Same as {@link MenuAccessMixin} for anvils and smithing tables, which check on their own
 */
@Mixin(ItemCombinerMenu.class)
public abstract class ItemCombinerMenuMixin {
    @Shadow
    @Final
    protected ContainerLevelAccess access;

    @Shadow
    protected abstract boolean isValidBlock(BlockState state);

    @Inject(method = "stillValid", at = @At("RETURN"), cancellable = true)
    private void prismengine$moved(Player player, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && access.evaluate(
                (level, pos) -> PrismPlots.movedTo(level, pos, player, this::isValidBlock), false)) {
            cir.setReturnValue(true);
        }
    }
}
