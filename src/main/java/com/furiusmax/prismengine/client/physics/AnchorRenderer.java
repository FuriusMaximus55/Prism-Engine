package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.AnchorBlock;
import com.furiusmax.prismengine.physics.AnchorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * The anchor and its chain. On a ship they are drawn in the world, wherever the physics has them
 */
public class AnchorRenderer implements BlockEntityRenderer<AnchorEntity> {
    private static final ResourceLocation IRON = ResourceLocation.withDefaultNamespace("textures/block/anvil.png");

    @Override
    public void render(AnchorEntity anchor, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                       int overlay) {
        var level = anchor.getLevel();
        if (level == null || level.getBlockEntity(anchor.getBlockPos()) != anchor) return;
        var state = anchor.getBlockState();
        if (!(state.getBlock() instanceof AnchorBlock)) return;
        float facing = state.getValue(AnchorBlock.FACING).toYRot();
        arm(pose, buffers, facing, light);
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing));
        pose.translate(0, 0, 0.75);
        anchor(pose, buffers, light);
        pose.popPose();
    }

    /** The bar the chain runs over, from the winch out past the edge. Drawn from the corner of the winch */
    static void arm(PoseStack pose, MultiBufferSource buffers, float facing, int light) {
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing));
        HelmRenderer.box(pose, buffers.getBuffer(RenderType.entityCutout(IRON)), -0.07f, -0.02f, 0.2f, 0.07f, 0.12f,
                0.82f, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** Links along a line of points, turned one across the next */
    static void chain(PoseStack pose, MultiBufferSource buffers, List<Vec3> points, ToIntFunction<Vec3> light) {
        VertexConsumer iron = buffers.getBuffer(RenderType.entityCutout(IRON));
        int link = 0;
        for (int i = 0; i + 1 < points.size(); i++) {
            Vec3 from = points.get(i), along = points.get(i + 1).subtract(from);
            float length = (float) along.length();
            if (length < 0.02f) continue;
            int lit = light.applyAsInt(from);
            pose.pushPose();
            pose.translate(from.x, from.y, from.z);
            pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, (float) along.x / length, (float) along.y / length,
                    (float) along.z / length));
            for (float y = 0; y < length; y += 0.22f, link++) {
                float x = link % 2 == 0 ? 0.065f : 0.02f, z = link % 2 == 0 ? 0.02f : 0.065f;
                HelmRenderer.box(pose, iron, -x, y, -z, x, Math.min(length, y + 0.26f), z, lit,
                        OverlayTexture.NO_OVERLAY);
            }
            pose.popPose();
        }
    }

    /** The anchor itself, hanging from its ring at the origin with its stock across the Z axis */
    static void anchor(PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer iron = buffers.getBuffer(RenderType.entityCutout(IRON));
        // Ring, shank, stock, crown, arms and flukes
        HelmRenderer.box(pose, iron, -0.14f, -0.22f, -0.03f, 0.14f, -0.02f, 0.03f, light, OverlayTexture.NO_OVERLAY);
        HelmRenderer.box(pose, iron, -0.07f, -1.25f, -0.07f, 0.07f, -0.2f, 0.07f, light, OverlayTexture.NO_OVERLAY);
        HelmRenderer.box(pose, iron, -0.05f, -0.45f, -0.42f, 0.05f, -0.34f, 0.42f, light, OverlayTexture.NO_OVERLAY);
        HelmRenderer.box(pose, iron, -0.14f, -1.38f, -0.09f, 0.14f, -1.2f, 0.09f, light, OverlayTexture.NO_OVERLAY);
        for (int side = -1; side <= 1; side += 2) {
            MastRenderer.line(pose, iron, 0, -1.3f, 0, side * 0.5f, -1.05f, 0, 0.065f, light);
            MastRenderer.line(pose, iron, side * 0.5f, -1.05f, 0, side * 0.5f, -0.82f, 0, 0.05f, light);
            HelmRenderer.box(pose, iron, side * 0.5f - 0.11f, -0.95f, -0.04f, side * 0.5f + 0.11f, -0.8f, 0.04f,
                    light, OverlayTexture.NO_OVERLAY);
        }
    }

    @Override
    public AABB getRenderBoundingBox(AnchorEntity anchor) {
        return new AABB(anchor.getBlockPos()).inflate(2);
    }
}
