package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismStructure;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Rain and snow fall on the deck of a ship instead of going through it, in sight and in sound
 */
@Mixin(LevelRenderer.class)
public class ShipRoofMixin {
    @WrapOperation(method = "renderSnowAndRain", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
    private int prismengine$seen(Level level, Heightmap.Types type, int x, int z, Operation<Integer> original) {
        return PrismStructure.roof(level, x, z, original.call(level, type, x, z));
    }

    @WrapOperation(method = "tickRain", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelReader;getHeightmapPos(Lnet/minecraft/world/level/levelgen/Heightmap$Types;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/BlockPos;"))
    private BlockPos prismengine$heard(LevelReader reader, Heightmap.Types type, BlockPos pos,
                                       Operation<BlockPos> original) {
        BlockPos top = original.call(reader, type, pos);
        var level = Minecraft.getInstance().level;
        if (level == null) return top;
        double deck = PrismStructure.deck(level, top.getX(), top.getZ());
        // The game puts the splash on the block under this one
        return deck > top.getY() ? top.atY(Mth.floor(deck) + 1) : top;
    }

    /** Over a ship that block is only air to the game, so the splash is lifted onto the deck itself */
    @WrapOperation(method = "tickRain", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void prismengine$splash(ClientLevel level, ParticleOptions particle, double x, double y, double z,
                                    double dx, double dy, double dz, Operation<Void> original) {
        double deck = PrismStructure.deck(level, Mth.floor(x), Mth.floor(z));
        original.call(level, particle, x, deck > y - 0.5 ? deck + 0.02 : y, z, dx, dy, dz);
    }
}
