package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismStructure;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Nothing sees through the hull of a ship: what hunts by sight loses whoever is behind its blocks
 */
@Mixin(LivingEntity.class)
public class ShipSightMixin {
    @ModifyReturnValue(method = "hasLineOfSight", at = @At("RETURN"))
    private boolean prismengine$hull(boolean sees, Entity target) {
        if (!sees) return false;
        LivingEntity self = (LivingEntity) (Object) this;
        return !PrismStructure.blocksView(self.level(), new Vec3(self.getX(), self.getEyeY(), self.getZ()),
                new Vec3(target.getX(), target.getEyeY(), target.getZ()));
    }
}
