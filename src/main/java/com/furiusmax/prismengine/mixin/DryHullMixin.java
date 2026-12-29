package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismStructure;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Entities inside the hull of a ship are not in the water that is there in the world
 */
@Mixin(Entity.class)
public class DryHullMixin {
    @WrapOperation(method = {"updateFluidHeightAndDoFluidPushing*", "updateFluidOnEyes"}, require = 0,
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"))
    private FluidState prismengine$dry(Level level, BlockPos pos, Operation<FluidState> original) {
        FluidState fluid = original.call(level, pos);
        return !fluid.isEmpty() && PrismStructure.dry((Entity) (Object) this) ? Fluids.EMPTY.defaultFluidState() : fluid;
    }
}
