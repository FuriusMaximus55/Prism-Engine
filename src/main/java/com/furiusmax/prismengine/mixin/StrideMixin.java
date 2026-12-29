package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismStructure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Legs move with what is walked over the deck, not with what the ship carries its riders
 */
@Mixin(LivingEntity.class)
public class StrideMixin {
    @ModifyVariable(method = "updateWalkAnimation", at = @At("HEAD"), argsOnly = true)
    private float prismengine$stride(float distance) {
        Float walked = PrismStructure.stride((Entity) (Object) this);
        return walked == null ? distance : walked;
    }
}
