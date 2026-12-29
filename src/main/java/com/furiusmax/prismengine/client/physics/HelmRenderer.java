package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.HelmBlock;
import com.furiusmax.prismengine.physics.HelmEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

/**
 * The wheel of a helm, turning with its ship. The handle that points up when the rudder is centred is gilded
 */
public class HelmRenderer implements BlockEntityRenderer<HelmEntity> {
    /** Turn of the wheel being drawn, set while a structure draws its blocks */
    static float angle;

    private static final ResourceLocation WOOD = ResourceLocation.withDefaultNamespace("textures/block/spruce_planks.png");
    private static final ResourceLocation DARK = ResourceLocation.withDefaultNamespace("textures/block/dark_oak_planks.png");
    private static final ResourceLocation GOLD = ResourceLocation.withDefaultNamespace("textures/block/gold_block.png");

    @Override
    public void render(HelmEntity helm, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        var state = helm.getBlockState();
        if (!(state.getBlock() instanceof HelmBlock)) return;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        // From here +Z is the bow and the wheel is on the side of whoever steers
        pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(HelmBlock.FACING).toYRot()));
        pose.translate(0, 0.78, -0.3);
        // Axle
        box(pose, buffers.getBuffer(RenderType.entityCutout(DARK)), -0.05f, -0.05f, 0, 0.05f, 0.05f, 0.22f, light, overlay);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        box(pose, buffers.getBuffer(RenderType.entityCutout(DARK)), -0.1f, -0.1f, -0.06f, 0.1f, 0.1f, 0.04f, light, overlay);
        for (int i = 0; i < 8; i++) {
            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees(i * 45));
            VertexConsumer wood = buffers.getBuffer(RenderType.entityCutout(WOOD));
            // Spoke, piece of the rim and handle beyond it
            box(pose, wood, -0.025f, 0.08f, -0.035f, 0.025f, 0.4f, 0.015f, light, overlay);
            box(pose, buffers.getBuffer(RenderType.entityCutout(i == 0 ? GOLD : DARK)),
                    -0.035f, 0.44f, -0.045f, 0.035f, i == 0 ? 0.62f : 0.57f, 0.025f, light, overlay);
            pose.mulPose(Axis.ZP.rotationDegrees(22.5f));
            box(pose, buffers.getBuffer(RenderType.entityCutout(WOOD)),
                    -0.175f, 0.362f, -0.05f, 0.175f, 0.432f, 0.03f, light, overlay);
            pose.popPose();
        }
        pose.popPose();
    }

    static void box(PoseStack pose, VertexConsumer out, float x0, float y0, float z0, float x1, float y1,
                            float z1, int light, int overlay) {
        var last = pose.last();
        face(last, out, light, overlay, 0, 0, -1, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        face(last, out, light, overlay, 0, 0, 1, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1);
        face(last, out, light, overlay, -1, 0, 0, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0);
        face(last, out, light, overlay, 1, 0, 0, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
        face(last, out, light, overlay, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        face(last, out, light, overlay, 0, -1, 0, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
    }

    private static void face(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, float nx, float ny,
                             float nz, float... corners) {
        float[] uv = {0, 0, 0, 0.25f, 0.25f, 0.25f, 0.25f, 0};
        for (int i = 0; i < 4; i++) {
            out.addVertex(pose, corners[i * 3], corners[i * 3 + 1], corners[i * 3 + 2])
                    .setColor(255, 255, 255, 255).setUv(uv[i * 2], uv[i * 2 + 1]).setOverlay(overlay)
                    .setLight(light).setNormal(pose, nx, ny, nz);
        }
    }

    @Override
    public AABB getRenderBoundingBox(HelmEntity helm) {
        return new AABB(helm.getBlockPos()).inflate(0.5);
    }
}
