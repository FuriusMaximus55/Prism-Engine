package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.client.BodyCapture;
import com.furiusmax.prismengine.client.shader.ShaderOverlays;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Records the model of entities carrying a shader or watched by an effect. Only the call to the entity renderer is wrapped,
 * so the shadow, the fire overlay and hitboxes drawn by the dispatcher stay untouched
 */
@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"),
            require = 0)
    private void prismengine$record(EntityRenderer<Entity> renderer, Entity entity, float yaw, float partialTick,
                                    PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
        // The body recording goes underneath, so held items still leave the shader of the entity
        MultiBufferSource body = BodyCapture.begin(buffers, entity);
        MultiBufferSource recorded = ShaderOverlays.entity(body, entity);
        original.call(renderer, entity, yaw, partialTick, pose, recorded, light);
        ShaderOverlays.finish(recorded);
        BodyCapture.end(body, entity, partialTick);
    }
}
