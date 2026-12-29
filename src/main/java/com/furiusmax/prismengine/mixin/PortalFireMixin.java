package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismPlots;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A nether portal can be lit on a structure
 */
@Mixin(BaseFireBlock.class)
public class PortalFireMixin {
    @ModifyReturnValue(method = "inPortalDimension", at = @At("RETURN"))
    private static boolean prismengine$storage(boolean original, Level level) {
        return original || PrismPlots.isStorage(level);
    }
}
