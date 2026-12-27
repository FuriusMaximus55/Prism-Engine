package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.client.BodyCapture;
import com.furiusmax.prismengine.client.shader.ShaderOverlays;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records the models of items that carry a material
 */
@Mixin(ItemRenderer.class)
public class ItemRendererMixin {
    @ModifyVariable(method = "render", at = @At("HEAD"), argsOnly = true, require = 0)
    private MultiBufferSource prismengine$record(MultiBufferSource buffers, ItemStack stack, ItemDisplayContext context) {
        return ShaderOverlays.item(buffers, stack, context);
    }

    @Inject(method = "render", at = @At("RETURN"), require = 0)
    private void prismengine$recorded(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
                                      MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        // Items with their own renderer, like shields, use textures outside the atlas
        ShaderOverlays.finish(buffers, !model.isCustomRenderer());
        BodyCapture.heldItem(stack, context, leftHand, pose, model);
    }
}
