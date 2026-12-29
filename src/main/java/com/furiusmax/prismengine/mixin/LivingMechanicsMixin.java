package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.StructureMechanics;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Ladders, ice and the way a bed points
 */
@Mixin(LivingEntity.class)
public class LivingMechanicsMixin {
    @ModifyReturnValue(method = "onClimbable", at = @At("RETURN"))
    private boolean prismengine$climb(boolean original) {
        return original || StructureMechanics.climbing((LivingEntity) (Object) this);
    }

    @ModifyExpressionValue(method = "travel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getFriction(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)F"))
    private float prismengine$slippery(float original) {
        LivingEntity self = (LivingEntity) (Object) this;
        var floor = StructureMechanics.floor(self);
        return floor == null ? original : floor.state().getFriction(floor.level(self), floor.pos(), self);
    }

    @ModifyReturnValue(method = "getBedOrientation", at = @At("RETURN"))
    private Direction prismengine$bed(Direction original) {
        var bed = StructureMechanics.sleepingOn((LivingEntity) (Object) this);
        return bed == null ? original : StructureMechanics.bedFacing(bed);
    }
}
