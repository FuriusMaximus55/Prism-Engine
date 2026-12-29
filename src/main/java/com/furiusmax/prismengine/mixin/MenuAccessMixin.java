package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismPlots;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps a crafting table or similar open when its block leaves the ground or comes back
 */
@Mixin(AbstractContainerMenu.class)
public class MenuAccessMixin {
    @Inject(method = "stillValid(Lnet/minecraft/world/inventory/ContainerLevelAccess;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/block/Block;)Z",
            at = @At("RETURN"), cancellable = true)
    private static void prismengine$moved(ContainerLevelAccess access, Player player, Block block,
                                          CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && access.evaluate(
                (level, pos) -> PrismPlots.movedTo(level, pos, player, state -> state.is(block)), false)) {
            cir.setReturnValue(true);
        }
    }
}
