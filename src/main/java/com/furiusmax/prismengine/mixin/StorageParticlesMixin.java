package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismPlots;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Particles the server sends from a block of a structure, such as the path of a vibration, are shown where the
 * structure is
 */
@Mixin(ServerLevel.class)
public class StorageParticlesMixin {
    @Inject(method = "sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I",
            at = @At("HEAD"), cancellable = true)
    private void prismengine$move(ParticleOptions type, double x, double y, double z, int count, double dx,
                                  double dy, double dz, double speed, CallbackInfoReturnable<Integer> cir) {
        ServerLevel level = (ServerLevel) (Object) this;
        if (!PrismPlots.isStorage(level)) return;
        cir.setReturnValue(PrismPlots.particles(level, type, x, y, z, count, dx, dy, dz, speed));
    }
}
