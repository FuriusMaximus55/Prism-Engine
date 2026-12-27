package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.client.DistortRenderer;
import com.furiusmax.prismengine.client.FogRenderer;
import com.furiusmax.prismengine.client.LightRenderer;
import com.furiusmax.prismengine.client.PrismInstance;
import com.furiusmax.prismengine.client.ScanRenderer;
import com.furiusmax.prismengine.client.PrismRenderer;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Orbit camera rendering an effect into its own buffer, usable without a loaded world
 */
final class PreviewViewport {
    private float yaw = 0.6f, pitch = 0.4f, distance = 6;
    private final Vector3f target = new Vector3f(0, 1, 0);
    private TextureTarget buffer;
    /** Matrices and area of the last frame, used to place the gizmos over the image */
    private final Matrix4f viewProjection = new Matrix4f();
    private final Vector3f eyePosition = new Vector3f();
    private int areaX, areaY, areaWidth, areaHeight;
    /** What is drawn behind the effects, shown when {@link SceneSettings#visible} */
    final SceneRenderer world = new SceneRenderer();
    /** Looks through the eyes of the player */
    boolean firstPerson;

    void view(float yaw, float pitch) {
        this.yaw = yaw;
        this.pitch = pitch;
    }

    /** Orbits around another point */
    void look(float x, float y, float z) {
        target.set(x, y, z);
    }

    void distance(float value) {
        distance = value;
    }

    void reset() {
        view(0.6f, 0.4f);
        distance = 6;
        target.set(0, 1, 0);
    }

    /** @return the editor position of a world point, {@code null} when it is behind the camera */
    float[] project(double x, double y, double z) {
        var clip = viewProjection.transform(new org.joml.Vector4f((float) x - eyePosition.x,
                (float) y - eyePosition.y, (float) z - eyePosition.z, 1));
        if (clip.w <= 0.05f) return null;
        return new float[] {areaX + (clip.x / clip.w + 1) / 2 * areaWidth, areaY + (1 - clip.y / clip.w) / 2 * areaHeight};
    }

    /** @return the world direction matching the right of the screen */
    float[] right() {
        Vector3f v = rotation().transform(new Vector3f(1, 0, 0));
        return new float[] {v.x, v.y, v.z};
    }

    /** @return the world direction matching the top of the screen */
    float[] up() {
        Vector3f v = rotation().transform(new Vector3f(0, 1, 0));
        return new float[] {v.x, v.y, v.z};
    }

    void orbit(double dx, double dy) {
        yaw += (float) dx * 0.01f;
        pitch = Math.max(-1.5f, Math.min(1.5f, pitch + (float) dy * 0.01f));
    }

    void pan(double dx, double dy) {
        float speed = distance * 0.0025f;
        target.add(rotation().transform(new Vector3f((float) -dx * speed, (float) dy * speed, 0)));
    }

    void zoom(double amount) {
        distance = (float) Math.max(1, Math.min(40, distance * Math.pow(0.9, amount)));
    }

    private Quaternionf rotation() {
        // In first person the camera looks towards positive z, like the player
        if (firstPerson) return new Quaternionf().rotationY((float) Math.PI);
        return new Quaternionf().rotationY(-yaw).rotateX(-pitch);
    }

    void render(GuiGraphics graphics, PrismInstance instance, float partial, int x, int y, int width, int height,
                double pixelsPerUnit) {
        List<PrismInstance> list = instance == null ? List.of() : List.of(instance);
        render(graphics, list, SceneRenderer.pose(instance, partial), partial, x, y, width, height, pixelsPerUnit);
    }

    /** Makes the hands and bodies of an effect follow what the scene shows */
    void anchor(PrismInstance instance, java.util.function.DoubleFunction<SceneRenderer.Pose> pose) {
        instance.previewAnchor(SceneSettings.visible ? (at, anchor, seconds) -> firstPerson
                ? world.firstPersonAnchor(at, anchor, pose.apply(seconds), rotation())
                : world.anchor(at, anchor, pose.apply(seconds)) : null);
    }

    void render(GuiGraphics graphics, List<PrismInstance> instances, SceneRenderer.Pose pose, float partial,
                int x, int y, int width, int height, double pixelsPerUnit) {
        if (width <= 0 || height <= 0) return;
        areaX = x;
        areaY = y;
        areaWidth = width;
        areaHeight = height;
        graphics.flush();
        Minecraft mc = Minecraft.getInstance();
        resize((int) (width * pixelsPerUnit), (int) (height * pixelsPerUnit));

        buffer.clear(Minecraft.ON_OSX);
        buffer.bindWrite(true);

        Quaternionf camera = rotation();
        Vector3f back = firstPerson ? new Vector3f(0, SceneRenderer.EYE_HEIGHT, 0)
                : camera.transform(new Vector3f(0, 0, 1)).mul(distance).add(target);
        Vec3 eye = new Vec3(back.x, back.y, back.z);

        eyePosition.set(back);
        Matrix4f projection = new Matrix4f().setPerspective((float) Math.toRadians(firstPerson ? 70 : 60),
                width / (float) height, 0.05f, 200);
        viewProjection.set(projection).rotate(new Quaternionf(camera).conjugate());

        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix().set(new Matrix4f().rotation(new Quaternionf(camera).conjugate()));
        RenderSystem.applyModelViewMatrix();

        Matrix4f view = new Matrix4f().rotation(new Quaternionf(camera).conjugate());
        boolean scene = SceneSettings.visible;
        if (scene) {
            world.draw(eye, pose, firstPerson, camera);
            buffer.bindWrite(true);
            for (PrismInstance instance : instances) {
                LightRenderer.preview(instance, projection, view, eye, partial, buffer);
                ScanRenderer.preview(instance, projection, view, eye, partial, buffer);
            }
        } else {
            grid(eye);
        }
        for (PrismInstance instance : instances) FogRenderer.preview(instance, projection, view, eye, partial, buffer);
        PrismRenderer.renderPreview(instances, camera, eye, partial, buffer, scene);
        for (PrismInstance instance : instances) DistortRenderer.preview(instance, projection, view, eye, partial, buffer);

        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
        mc.getMainRenderTarget().bindWrite(true);

        // Copy the finished image onto the screen
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, buffer.getColorTextureId());
        Matrix4f screen = graphics.pose().last().pose();
        BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad.addVertex(screen, x, y + height, 0).setUv(0, 0);
        quad.addVertex(screen, x + width, y + height, 0).setUv(1, 0);
        quad.addVertex(screen, x + width, y, 0).setUv(1, 1);
        quad.addVertex(screen, x, y, 0).setUv(0, 1);
        BufferUploader.drawWithShader(quad.buildOrThrow());
        RenderSystem.enableDepthTest();
    }

    private static void grid(Vec3 eye) {
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder lines = Tesselator.getInstance()
                .begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        float ex = (float) eye.x, ey = (float) eye.y, ez = (float) eye.z;
        for (int i = -5; i <= 5; i++) {
            int color = i == 0 ? 0xFF6A6A80 : 0xFF33333F;
            lines.addVertex(i - ex, -ey, -5 - ez).setColor(color);
            lines.addVertex(i - ex, -ey, 5 - ez).setColor(color);
            lines.addVertex(-5 - ex, -ey, i - ez).setColor(color);
            lines.addVertex(5 - ex, -ey, i - ez).setColor(color);
        }
        BufferUploader.drawWithShader(lines.buildOrThrow());
        RenderSystem.enableDepthTest();
    }

    private void resize(int width, int height) {
        if (buffer != null && buffer.width == width && buffer.height == height) return;
        close();
        buffer = new TextureTarget(width, height, true, Minecraft.ON_OSX);
        buffer.setClearColor(0.06f, 0.06f, 0.09f, 1);
    }

    void close() {
        if (buffer != null) buffer.destroyBuffers();
        buffer = null;
    }
}
