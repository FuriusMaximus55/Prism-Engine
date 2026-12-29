package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.AssemblyCoreEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/**
 * Draws the area an assembly core will take
 */
public class CoreRenderer implements BlockEntityRenderer<AssemblyCoreEntity> {
    @Override
    public void render(AssemblyCoreEntity core, float partialTick, PoseStack pose, MultiBufferSource buffers,
                       int light, int overlay) {
        BlockPos pos = core.getBlockPos();
        // Not on a structure, where this is only a picture of the block
        if (!core.outline() || core.getLevel() == null || core.getLevel().getBlockEntity(pos) != core) return;
        LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()),
                core.area().move(-pos.getX(), -pos.getY(), -pos.getZ()), 0.3f, 0.9f, 1, 1);
    }

    @Override
    public AABB getRenderBoundingBox(AssemblyCoreEntity core) {
        return core.area();
    }

    @Override
    public boolean shouldRenderOffScreen(AssemblyCoreEntity core) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
