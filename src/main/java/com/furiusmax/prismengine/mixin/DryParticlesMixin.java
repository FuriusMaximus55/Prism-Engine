package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismStructure;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.SplashParticle;
import net.minecraft.client.particle.SuspendedParticle;
import net.minecraft.client.particle.WaterDropParticle;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * No motes of the sea nor drops of rain inside a hull, neither born there nor left there as the ship moves on
 */
@Mixin(ParticleEngine.class)
public class DryParticlesMixin {
    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void prismengine$born(Particle particle, CallbackInfo info) {
        if (prismengine$wet(particle)) info.cancel();
    }

    @Inject(method = "tickParticle", at = @At("TAIL"))
    private void prismengine$passed(Particle particle, CallbackInfo info) {
        if (prismengine$wet(particle)) particle.remove();
    }

    /** @return whether it is water of the outside that found itself inside */
    private static boolean prismengine$wet(Particle particle) {
        // Splashes are left alone, they show where a hull is leaking
        if (!(particle instanceof SuspendedParticle)
                && !(particle instanceof WaterDropParticle && !(particle instanceof SplashParticle))) return false;
        var level = Minecraft.getInstance().level;
        if (level == null) return false;
        var at = particle.getBoundingBox().getCenter();
        if (PrismStructure.dryAt(level, at)) return true;
        // Drops fall straight through the blocks of a ship, so they end when they get under its deck
        return particle instanceof WaterDropParticle
                && at.y < PrismStructure.deck(level, Mth.floor(at.x), Mth.floor(at.z)) - 0.25;
    }
}
