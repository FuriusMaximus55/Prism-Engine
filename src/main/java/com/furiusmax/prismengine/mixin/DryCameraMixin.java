package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismStructure;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * No underwater haze when looking from inside a hull below the water line
 */
@Mixin(Camera.class)
public class DryCameraMixin {
    @ModifyReturnValue(method = "getFluidInCamera", at = @At("RETURN"))
    private FogType prismengine$dry(FogType type) {
        var level = Minecraft.getInstance().level;
        if (type != FogType.WATER || level == null) return type;
        Camera camera = (Camera) (Object) this;
        return PrismStructure.dryView(level, camera.getPosition(), camera.getPartialTickTime()) ? FogType.NONE : type;
    }
}
