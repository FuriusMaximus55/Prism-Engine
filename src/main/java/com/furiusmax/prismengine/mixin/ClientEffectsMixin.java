package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.client.physics.StructureEffects;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Blocks of a structure are animated where they are kept, their particles and sounds are moved to where they
 * are seen
 */
@Mixin(ClientLevel.class)
public class ClientEffectsMixin {
    private static final String SOUND =
            "playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V";

    @ModifyVariable(method = {"addParticle", "addAlwaysVisibleParticle", SOUND}, at = @At("HEAD"),
            ordinal = 0, argsOnly = true)
    private double prismengine$x(double x) {
        return x + StructureEffects.offsetX;
    }

    @ModifyVariable(method = {"addParticle", "addAlwaysVisibleParticle", SOUND}, at = @At("HEAD"),
            ordinal = 1, argsOnly = true)
    private double prismengine$y(double y) {
        return y + StructureEffects.offsetY;
    }

    @ModifyVariable(method = {"addParticle", "addAlwaysVisibleParticle", SOUND}, at = @At("HEAD"),
            ordinal = 2, argsOnly = true)
    private double prismengine$z(double z) {
        return z + StructureEffects.offsetZ;
    }
}
