package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.core.anim.PrismAnimation;
import com.furiusmax.prismengine.core.anim.PrismAnimation.Channel;
import com.furiusmax.prismengine.core.anim.PrismAnimation.Part;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A player model posed directly from a {@code .prismanim}, so it can be scrubbed to any second without a
 * world. It stands on the origin facing positive z
 */
final class PlayerPuppet {
    private static final float SCALE = 0.9375f;
    private static final int LIGHT = 0xF000F0;

    private PlayerModel<AbstractClientPlayer> wide, slim;
    private final float[] sample = new float[3];
    /** Offset of the whole model in pixels, and its rotation in radians */
    private final float[] bodyOffset = new float[3], bodyRotation = new float[3];

    PlayerModel<AbstractClientPlayer> model() {
        var models = Minecraft.getInstance().getEntityModels();
        if (slim()) {
            if (slim == null) slim = new PlayerModel<>(models.bakeLayer(ModelLayers.PLAYER_SLIM), true);
            return slim;
        }
        if (wide == null) wide = new PlayerModel<>(models.bakeLayer(ModelLayers.PLAYER), false);
        return wide;
    }

    static boolean slim() {
        return switch (SceneSettings.arms) {
            case WIDE -> false;
            case SLIM -> true;
            case AUTO -> playerSkin().model() == PlayerSkin.Model.SLIM;
        };
    }

    private static PlayerSkin playerSkin() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null ? mc.player.getSkin() : mc.getSkinManager().getInsecureSkin(mc.getGameProfile());
    }

    static ResourceLocation skin() {
        return playerSkin().texture();
    }

    private ModelPart part(Part part) {
        PlayerModel<AbstractClientPlayer> m = model();
        return switch (part) {
            case HEAD -> m.head;
            case TORSO -> m.body;
            case RIGHT_ARM -> m.rightArm;
            case LEFT_ARM -> m.leftArm;
            case RIGHT_LEG -> m.rightLeg;
            case LEFT_LEG -> m.leftLeg;
            case BODY -> null;
        };
    }

    private static void reset(ModelPart part, float x, float y, float z) {
        part.setPos(x, y, z);
        part.setRotation(0, 0, 0);
        part.visible = true;
    }

    /**
     * @param animation pose to take, {@code null} for none
     * @param seconds time within the animation
     * @param raise arm raised when there is no animation, in radians
     * @param left whether that arm is the left one
     */
    void pose(PrismAnimation animation, float seconds, float raise, boolean left) {
        PlayerModel<AbstractClientPlayer> m = model();
        reset(m.head, 0, 0, 0);
        reset(m.body, 0, 0, 0);
        float shoulder = slim() ? 2.5f : 2;
        reset(m.rightArm, -5, shoulder, 0);
        reset(m.leftArm, 5, shoulder, 0);
        reset(m.rightLeg, -1.9f, 12, 0);
        reset(m.leftLeg, 1.9f, 12, 0);
        for (int i = 0; i < 3; i++) bodyOffset[i] = bodyRotation[i] = 0;

        if (animation == null) {
            (left ? m.leftArm : m.rightArm).xRot = -raise;
        } else {
            float time = animation.cycle(seconds);
            float weight = animation.weight(seconds, -1);
            for (var entry : animation.parts().entrySet()) {
                PrismAnimation.Track track = entry.getValue();
                ModelPart target = part(entry.getKey());
                if (track.sample(Channel.ROTATION, time, sample)) {
                    float x = sample[0] * Mth.DEG_TO_RAD * weight, y = sample[1] * Mth.DEG_TO_RAD * weight;
                    float z = sample[2] * Mth.DEG_TO_RAD * weight;
                    if (target != null) target.setRotation(x, y, z);
                    else set(bodyRotation, x, y, z);
                }
                if (track.sample(Channel.POSITION, time, sample)) {
                    float x = sample[0] * weight, y = sample[1] * weight, z = sample[2] * weight;
                    if (target != null) {
                        target.x += x;
                        target.y -= y;
                        target.z += z;
                    } else {
                        set(bodyOffset, x, y, z);
                    }
                }
            }
        }
        m.hat.copyFrom(m.head);
        m.jacket.copyFrom(m.body);
        m.rightSleeve.copyFrom(m.rightArm);
        m.leftSleeve.copyFrom(m.leftArm);
        m.rightPants.copyFrom(m.rightLeg);
        m.leftPants.copyFrom(m.leftLeg);
    }

    private static void set(float[] out, float x, float y, float z) {
        out[0] = x;
        out[1] = y;
        out[2] = z;
    }

    /** Brings the pose stack from world space into the space of the model parts */
    private void transform(PoseStack pose) {
        pose.translate(bodyOffset[0] / 16, bodyOffset[1] / 16, bodyOffset[2] / 16);
        pose.translate(0, 0.7f, 0);
        pose.mulPose(Axis.ZP.rotation(bodyRotation[2]));
        pose.mulPose(Axis.YP.rotation(bodyRotation[1]));
        pose.mulPose(Axis.XP.rotation(bodyRotation[0]));
        pose.translate(0, -0.7f, 0);
        // Same steps the game takes for a living entity looking towards positive z
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(-1, -1, 1);
        pose.scale(SCALE, SCALE, SCALE);
        pose.translate(0, -1.501f, 0);
    }

    /** @param held item of the weapon hand, placed the way the game places it */
    void render(PoseStack pose, MultiBufferSource buffers, ItemStack held) {
        PlayerModel<AbstractClientPlayer> m = model();
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(skin()));
        pose.pushPose();
        transform(pose);
        for (ModelPart part : new ModelPart[] {m.head, m.hat, m.body, m.jacket, m.rightArm, m.rightSleeve, m.leftArm,
                m.leftSleeve, m.rightLeg, m.rightPants, m.leftLeg, m.leftPants}) {
            part.render(pose, out, LIGHT, OverlayTexture.NO_OVERLAY);
        }
        if (!held.isEmpty()) {
            m.translateToHand(HumanoidArm.RIGHT, pose);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate(1 / 16f, 0.125f, -0.625f);
            Minecraft.getInstance().getItemRenderer().renderStatic(held, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    LIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, null, 0);
        }
        pose.popPose();
    }

    /**
     * @return where the fist of an arm is in the current pose, relative to the feet
     */
    Vec3 fist(boolean left) {
        PoseStack pose = new PoseStack();
        transform(pose);
        (left ? model().leftArm : model().rightArm).translateAndRotate(pose);
        float x = slim() ? 0.5f / 16 : 1 / 16f;
        Vector3f p = pose.last().pose().transformPosition(new Vector3f(left ? x : -x, 10 / 16f, 0));
        return new Vec3(p.x, p.y, p.z);
    }

    // What the gizmos need, all of it for the last pose taken

    /** @return from the space the parts are placed in to the world */
    Matrix4f parentSpace() {
        PoseStack pose = new PoseStack();
        transform(pose);
        return new Matrix4f(pose.last().pose());
    }

    /** @return from the space of one part, pivot at zero, to the world */
    Matrix4f partSpace(Part part) {
        PoseStack pose = new PoseStack();
        transform(pose);
        part(part).translateAndRotate(pose);
        return new Matrix4f(pose.last().pose());
    }

    /** @return the point the whole body turns around */
    Vec3 bodyPivot() {
        return new Vec3(bodyOffset[0] / 16, bodyOffset[1] / 16 + 0.7, bodyOffset[2] / 16);
    }

    /** @return the box of a part in pixels of its own space, as {@code x0, y0, z0, x1, y1, z1} */
    static float[] box(Part part) {
        boolean thin = slim();
        return switch (part) {
            case HEAD -> new float[] {-4, -8, -4, 4, 0, 4};
            case TORSO -> new float[] {-4, 0, -2, 4, 12, 2};
            case RIGHT_ARM -> new float[] {thin ? -2 : -3, -2, -2, 1, 10, 2};
            case LEFT_ARM -> new float[] {-1, -2, -2, thin ? 2 : 3, 10, 2};
            case RIGHT_LEG, LEFT_LEG -> new float[] {-2, 0, -2, 2, 12, 2};
            case BODY -> null;
        };
    }
}
