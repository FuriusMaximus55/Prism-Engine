package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.client.anim.FirstPersonHand;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the casting hand before anything else. The priority is lower than the default so it runs before
 * the animation library cancels the vanilla hands, which it does while a combat mod animates them
 */
@Mixin(value = ItemInHandRenderer.class, priority = 500)
public class CastingHandMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"))
    private void prismengine$castingHand(float partialTick, PoseStack pose, MultiBufferSource.BufferSource buffer,
                                         LocalPlayer player, int light, CallbackInfo ci) {
        FirstPersonHand.render(player, partialTick, pose, buffer, light);
    }
}
