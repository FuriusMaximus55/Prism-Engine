package com.furiusmax.prismengine.client.shader;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Keeps the depth of the world and the camera that drew it, for the screen blocks that need distances
 * <p>
 * The depth buffer is cleared before the hand is drawn, so it has to be copied right after the level
 */
public final class WorldCapture {
    /** World positions repeat every this many blocks to keep float precision */
    private static final double WRAP = 4096;

    private static TextureTarget depth;
    private static final Matrix4f INVERSE = new Matrix4f();
    private static float cameraX, cameraY, cameraZ;
    private static boolean valid;

    private WorldCapture() {}

    public static void capture(Matrix4f projection, Matrix4f modelView, Vec3 camera) {
        capture(projection, modelView, camera, Minecraft.getInstance().getMainRenderTarget());
    }

    /** Same for a target other than the screen, such as the preview of the editor */
    public static void capture(Matrix4f projection, Matrix4f modelView, Vec3 camera, RenderTarget main) {
        if (depth == null || depth.width != main.width || depth.height != main.height) {
            if (depth != null) depth.destroyBuffers();
            depth = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        }
        depth.copyDepthFrom(main);
        main.bindWrite(true);
        projection.mul(modelView, INVERSE).invert();
        cameraX = (float) (camera.x % WRAP);
        cameraY = (float) camera.y;
        cameraZ = (float) (camera.z % WRAP);
        valid = true;
    }

    public static void reset() {
        valid = false;
    }

    public static int texture() {
        return valid ? depth.getDepthTextureId() : 0;
    }

    public static Matrix4f inverse() {
        return INVERSE;
    }

    public static float[] camera() {
        return new float[] {cameraX, cameraY, cameraZ};
    }
}
