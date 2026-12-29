package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.StructureRails;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A minecart with no rail in the world under it may be on one of a structure
 */
@Mixin(AbstractMinecart.class)
public class MinecartRailMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/AbstractMinecart;comeOffTrack()V"))
    private void prismengine$ride(AbstractMinecart cart, Operation<Void> original) {
        if (!StructureRails.ride(cart)) original.call(cart);
    }
}
