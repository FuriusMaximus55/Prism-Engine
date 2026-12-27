package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.client.PrismRenderer;
import com.furiusmax.prismengine.client.editor.PrismScreenBase;
import com.furiusmax.prismengine.client.shader.ScreenEffects;
import com.furiusmax.prismengine.client.shader.ShaderOverlays;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws first person effects once the hand is on screen and screen shaders once the world is done
 */
@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Inject(method = "renderItemInHand", at = @At("TAIL"))
    private void prismengine$afterHand(CallbackInfo ci) {
        ShaderOverlays.handFinished();
        PrismRenderer.renderHand();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
    private void prismengine$afterWorld(DeltaTracker delta, boolean advance, CallbackInfo ci) {
        // The editors show the world untouched so they can preview over it
        if (!(Minecraft.getInstance().screen instanceof PrismScreenBase)) ScreenEffects.apply();
    }
}
