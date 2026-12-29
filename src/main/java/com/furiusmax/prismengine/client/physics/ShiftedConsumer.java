package com.furiusmax.prismengine.client.physics;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * The game draws liquids in the coordinates of their chunk section and takes no transform, this moves them where
 * the structure is
 */
final class ShiftedConsumer implements VertexConsumer {
    private final VertexConsumer out;
    private final PoseStack.Pose pose;
    private final float x, y, z;

    ShiftedConsumer(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z) {
        this.out = out;
        this.pose = pose;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public VertexConsumer addVertex(float vx, float vy, float vz) {
        out.addVertex(pose, vx + x, vy + y, vz + z);
        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha) {
        out.setColor(red, green, blue, alpha);
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        out.setUv(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        out.setUv1(u, v);
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        out.setUv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer setNormal(float nx, float ny, float nz) {
        out.setNormal(nx, ny, nz);
        return this;
    }
}
