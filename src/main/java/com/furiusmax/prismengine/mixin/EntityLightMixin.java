package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.client.physics.StructureLight;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Players, mobs and items on a structure are lit by its torches, the hand in first person too
 */
@Mixin(EntityRenderer.class)
public class EntityLightMixin {
    @Inject(method = "getBlockLightLevel", at = @At("RETURN"), cancellable = true)
    private void prismengine$light(Entity entity, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        int light = StructureLight.at(entity.level(), pos);
        if (light > cir.getReturnValue()) cir.setReturnValue(light);
    }
}
