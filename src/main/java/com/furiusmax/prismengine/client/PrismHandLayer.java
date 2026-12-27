package com.furiusmax.prismengine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;

/**
 * Draws nothing, only records where each fist of the player model ends up
 * <p>
 * It extends the item layer because while arms are animated in first person the animation library
 * only runs layers of that kind
 */
public class PrismHandLayer extends PlayerItemInHandLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    public PrismHandLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent,
                          ItemInHandRenderer items) {
        super(parent, items);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffer, int light, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        for (HumanoidArm arm : HumanoidArm.values()) {
            pose.pushPose();
            getParentModel().translateToHand(arm, pose);
            float x = arm == HumanoidArm.RIGHT ? -1 / 16f : 1 / 16f;
            HandTracker.captureWorld(player, arm, pose, x, 10 / 16f, 0);
            pose.popPose();
        }
    }
}
