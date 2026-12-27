package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.client.HandTracker;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tracks the held item in first person
 */
@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
    @Inject(method = "renderItem", at = @At("HEAD"))
    private void prismengine$trackItem(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
                                       boolean leftHand, PoseStack pose, MultiBufferSource buffer, int light,
                                       CallbackInfo ci) {
        if (context.firstPerson() && !stack.isEmpty()) {
            HandTracker.captureView(leftHand ? HumanoidArm.LEFT : HumanoidArm.RIGHT, pose, 0, 0, 0);
        }
    }
}
