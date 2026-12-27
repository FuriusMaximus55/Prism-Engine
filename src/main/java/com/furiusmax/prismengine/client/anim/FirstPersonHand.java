package com.furiusmax.prismengine.client.anim;

import com.furiusmax.prismengine.client.HandTracker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/**
 * Draws the free hand of a casting player in first person, fixed to the camera so it is on screen
 * wherever the body is facing
 */
public final class FirstPersonHand {
    /** Slightly smaller than the model, a full size arm this close covers too much */
    private static final float SCALE = 0.85f;
    private static final float[] POSITION = new float[3];
    private static final float[] ROTATION = new float[3];

    private FirstPersonHand() {}

    /** Called every time the hands are about to be rendered */
    public static void render(AbstractClientPlayer player, float partialTick, PoseStack pose,
                              MultiBufferSource.BufferSource buffer, int light) {
        if (player.isInvisible() || !PlayerAnimations.offHand(player, partialTick, POSITION, ROTATION)) return;
        draw(player, pose, buffer, light);
        // Nothing else flushes it when the vanilla hands are skipped
        buffer.endBatch();
    }

    /**
     * Puts away whatever the free hand holds while casting
     *
     * @param event hand about to be rendered
     */
    public static void hideHeld(RenderHandEvent event) {
        AbstractClientPlayer player = Minecraft.getInstance().player;
        if (player != null && event.getHand() == InteractionHand.OFF_HAND
                && PlayerAnimations.offHand(player, event.getPartialTick(), POSITION, ROTATION)) {
            event.setCanceled(true);
        }
    }

    private static void draw(AbstractClientPlayer player, PoseStack pose, MultiBufferSource buffer, int light) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) {
            return;
        }
        HumanoidArm arm = player.getMainArm().getOpposite();
        boolean left = arm == HumanoidArm.LEFT;
        PlayerModel<AbstractClientPlayer> model = renderer.getModel();
        ModelPart part = left ? model.leftArm : model.rightArm;
        ModelPart sleeve = left ? model.leftSleeve : model.rightSleeve;
        // Posed by hand: going through the model setup would apply the third person animation on top
        reset(part);
        reset(sleeve);

        // Center of the fist, measured from the pivot of the arm
        float x = left ? 1 / 16f : -1 / 16f;
        float y = 10 / 16f;
        pose.pushPose();
        pose(pose, POSITION, ROTATION, left);

        var skin = player.getSkin().texture();
        part.render(pose, buffer.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        if (player.isModelPartShown(left ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE)) {
            sleeve.render(pose, buffer.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        }
        // Effects bound to this hand follow it
        HandTracker.captureView(arm, pose, x, y, 0);
        pose.popPose();
    }

    /**
     * Places the space of an arm part, with its pivot at zero, so the fist ends up in camera space
     *
     * @param position fist in blocks
     * @param rotation pitch, yaw and roll in degrees
     * @param left whether it is the left arm
     */
    public static void pose(PoseStack pose, float[] position, float[] rotation, boolean left) {
        pose.translate(position[0], position[1], position[2]);
        // Positive yaw turns the fingers towards the middle of the screen
        pose.mulPose(Axis.YP.rotationDegrees(left ? -rotation[1] : rotation[1]));
        pose.mulPose(Axis.XP.rotationDegrees(rotation[0]));
        // The arm of the model hangs downwards, lay it forward
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(left ? rotation[2] : -rotation[2]));
        pose.scale(SCALE, SCALE, SCALE);
        pose.translate(left ? -1 / 16f : 1 / 16f, -10 / 16f, 0);
    }

    private static void reset(ModelPart part) {
        part.setPos(0, 0, 0);
        part.setRotation(0, 0, 0);
        part.visible = true;
    }
}
