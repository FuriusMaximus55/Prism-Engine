package com.furiusmax.prismengine.client.shader;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/**
 * Draws materials over blocks, items and entities
 * <p>
 * Models are recorded while the game draws them and drawn a second time with the material, only on the pixels
 * the original covered. Nothing is recorded for things without a binding
 */
public final class ShaderOverlays {
    /** Position, normal and texture coordinates of the original model */
    private static final int STRIDE = 8, BLOCK_RADIUS = 16, BLOCK_HEIGHT = 10, MAX_BLOCKS = 600;

    /** A model waiting to be drawn, with the matrices that were current when it was recorded */
    private record Overlay(float[] vertices, int count, ResourceLocation shader, Matrix4f modelView,
                           Matrix4f projection, boolean gui, boolean atlas) {}

    private static final List<Overlay> WORLD = new ArrayList<>(), HAND = new ArrayList<>();
    private static final List<BlockPos> BLOCKS = new ArrayList<>();
    private static boolean inLevel;
    private static long scanned;
    private static int scannedVersion = -1;

    private ShaderOverlays() {}

    /** Forwards everything to the game while keeping the positions */
    public static final class Recorder implements MultiBufferSource {
        private final MultiBufferSource delegate;
        private final ResourceLocation shader;
        private final ItemDisplayContext context;
        private float[] data = new float[STRIDE * 256];
        /** Recorded by an editor, drawn only when it asks */
        private boolean preview;
        private int count;

        private Recorder(MultiBufferSource delegate, ResourceLocation shader, ItemDisplayContext context) {
            this.delegate = delegate;
            this.shader = shader;
            this.context = context;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            VertexConsumer target = delegate.getBuffer(type);
            // Models only: glint, text and lines use other formats
            boolean model = type.mode() == VertexFormat.Mode.QUADS
                    && (type.format() == DefaultVertexFormat.NEW_ENTITY || type.format() == DefaultVertexFormat.BLOCK);
            return model ? new Tee(target, this) : target;
        }

        private void position(float x, float y, float z) {
            if ((count + 1) * STRIDE > data.length) data = Arrays.copyOf(data, data.length * 2);
            data[count * STRIDE] = x;
            data[count * STRIDE + 1] = y;
            data[count * STRIDE + 2] = z;
            count++;
        }

        private void normal(float x, float y, float z) {
            if (count == 0) return;
            data[count * STRIDE - 5] = x;
            data[count * STRIDE - 4] = y;
            data[count * STRIDE - 3] = z;
        }

        private void texture(float u, float v) {
            if (count == 0) return;
            data[count * STRIDE - 2] = u;
            data[count * STRIDE - 1] = v;
        }
    }

    private record Tee(VertexConsumer target, Recorder recorder) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            target.addVertex(x, y, z);
            recorder.position(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            target.setColor(red, green, blue, alpha);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            target.setUv(u, v);
            recorder.texture(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            target.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            target.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            target.setNormal(x, y, z);
            recorder.normal(x, y, z);
            return this;
        }
    }

    public static MultiBufferSource entity(MultiBufferSource buffers, Entity entity) {
        // The shadow pass of a shaderpack sees the models from the sun
        if (!inLevel || !PrismShaders.anyEntity() || IrisCompat.shadowPass()) return buffers;
        ResourceLocation shader = PrismShaders.of(entity);
        if (shader == null) {
            shader = PrismShaders.of(PrismShaders.Target.ENTITY, BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
        }
        return shader == null ? buffers : new Recorder(buffers, shader, null);
    }

    public static MultiBufferSource item(MultiBufferSource buffers, ItemStack stack, ItemDisplayContext context) {
        // Things held or dropped by a shaded entity are not part of its body
        if (buffers instanceof Recorder r && r.context == null) buffers = r.delegate;
        if (stack.isEmpty() || !PrismShaders.any(PrismShaders.Target.ITEM)) return buffers;
        // Outside the level only the hand and the inventory are drawn with known timing
        if (!inLevel && !context.firstPerson() && context != ItemDisplayContext.GUI) return buffers;
        if (context != ItemDisplayContext.GUI && IrisCompat.shadowPass()) return buffers;
        ResourceLocation shader = PrismShaders.of(PrismShaders.Target.ITEM, BuiltInRegistries.ITEM.getKey(stack.getItem()));
        return shader == null ? buffers : new Recorder(buffers, shader, context);
    }

    /** Records models an editor draws, to put a material on them with {@link #previewFinish} */
    public static MultiBufferSource preview(MultiBufferSource buffers, ResourceLocation shader) {
        Recorder recorder = new Recorder(buffers, shader, ItemDisplayContext.FIXED);
        recorder.preview = true;
        return recorder;
    }

    /**
     * Draws the material right away, over what was recorded and already flushed
     *
     * @param atlas whether the texture coordinates belong to the block and item atlas
     */
    public static void previewFinish(MultiBufferSource buffers, boolean atlas) {
        if (!(buffers instanceof Recorder r) || r.count < 4) return;
        // Marked as interface so the depth is compared exactly, no shaderpack is involved in an editor
        draw(List.of(new Overlay(r.data, r.count, r.shader, new Matrix4f(RenderSystem.getModelViewMatrix()),
                new Matrix4f(RenderSystem.getProjectionMatrix()), true, atlas)));
    }

    /** Called once the model has been submitted */
    public static void finish(MultiBufferSource buffers) {
        finish(buffers, false);
    }

    /**
     * @param buffers source the model was drawn into
     * @param atlas whether its texture coordinates belong to the block and item atlas
     */
    public static void finish(MultiBufferSource buffers, boolean atlas) {
        if (!(buffers instanceof Recorder r) || r.preview || r.count < 4) return;
        Overlay overlay = new Overlay(r.data, r.count, r.shader, new Matrix4f(RenderSystem.getModelViewMatrix()),
                new Matrix4f(RenderSystem.getProjectionMatrix()), r.context == ItemDisplayContext.GUI, atlas);
        if (r.context == ItemDisplayContext.GUI) {
            // Interface items are flushed one by one, so the overlay can follow right away
            if (r.delegate instanceof MultiBufferSource.BufferSource source) {
                source.endBatch();
                draw(List.of(overlay));
            }
        } else if (r.context != null && r.context.firstPerson()) {
            HAND.add(overlay);
        } else {
            WORLD.add(overlay);
        }
    }

    public static void levelStarted() {
        inLevel = true;
        WORLD.clear();
        HAND.clear();
    }

    /** Every model of the level is on screen at this point */
    public static void levelFinished(Vec3 camera) {
        inLevel = false;
        // A shaderpack has not composed its image yet, they are drawn by packFinished
        if (IrisCompat.shaderPack()) return;
        draw(WORLD);
        WORLD.clear();
        blocks(camera);
    }

    /**
     * Draws every material over the finished image of a shaderpack, hand included
     *
     * @param camera position of the camera, its rotation must be on the model view stack
     */
    public static void packFinished(Vec3 camera) {
        draw(WORLD);
        WORLD.clear();
        blocks(camera);
        draw(HAND);
        HAND.clear();
    }

    public static void handFinished() {
        draw(HAND);
        HAND.clear();
    }

    private static void draw(List<Overlay> overlays) {
        if (overlays.isEmpty()) return;
        var window = Minecraft.getInstance().getMainRenderTarget();
        for (Overlay overlay : overlays) {
            ShaderPrograms.Ready ready = ShaderPrograms.get(overlay.shader(), ShaderPrograms.Stage.QUADS);
            if (ready == null) continue;
            // A material that moves vertices forms a shell around the model instead of covering it exactly
            boolean shell = ready.graph().vertex() != null;
            // The vertex shaders of a pack do not land on exactly the same depth, so equality cannot be asked
            // of what it drew. The interface is still drawn by the game
            boolean pack = IrisCompat.shaderPack() && !overlay.gui();
            boolean mask = pack && !shell && overlay.atlas();
            // Writes a depth of our own with the holes of the texture, which equality then respects
            if (mask) mask(overlay);
            // Started after the mask, both use the same shared buffer
            BufferBuilder builder = Tesselator.getInstance()
                    .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            project(builder, overlay.vertices(), overlay.count() / 4 * 4);
            state(ready, shell || pack && !mask ? GL11.GL_LEQUAL : GL11.GL_EQUAL, pack);
            ShaderPrograms.use(ready, overlay.modelView(), overlay.projection(), 1, 0, window.width, window.height);
            BufferUploader.draw(builder.buildOrThrow());
            ShaderPrograms.finish();
            restore();
        }
    }

    /** Depth only pass through the original texture, so its transparent pixels stay without material */
    private static void mask(Overlay overlay) {
        BufferBuilder builder = Tesselator.getInstance()
                .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float[] data = overlay.vertices();
        for (int i = 0; i < overlay.count() / 4 * 4; i++) {
            int at = i * STRIDE;
            builder.addVertex(data[at], data[at + 1], data[at + 2]).setUv(data[at + 6], data[at + 7])
                    .setColor(255, 255, 255, 255);
        }
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(overlay.projection(), VertexSorting.DISTANCE_TO_ORIGIN);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix().set(overlay.modelView());
        RenderSystem.applyModelViewMatrix();

        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(-1, -10);
        RenderSystem.disableCull();
        RenderSystem.colorMask(false, false, false, false);
        // This shader discards transparent pixels
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        BufferUploader.drawWithShader(builder.buildOrThrow());
        RenderSystem.colorMask(true, true, true, true);
        restore();

        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
    }

    /** Texture coordinates come from the position inside the bounds of the model, along the side each face looks at */
    private static void project(BufferBuilder builder, float[] data, int count) {
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (int i = 0; i < count; i++) {
            for (int a = 0; a < 3; a++) {
                min[a] = Math.min(min[a], data[i * STRIDE + a]);
                max[a] = Math.max(max[a], data[i * STRIDE + a]);
            }
        }
        float extent = Math.max(0.0001f, Math.max(max[0] - min[0], Math.max(max[1] - min[1], max[2] - min[2])));
        for (int i = 0; i < count; i++) {
            int face = i / 4 * 4 * STRIDE, at = i * STRIDE;
            float nx = Math.abs(data[face + 3]), ny = Math.abs(data[face + 4]), nz = Math.abs(data[face + 5]);
            int u = nx >= ny && nx >= nz ? 2 : 0, v = ny > nx && ny >= nz ? 2 : 1;
            float s = (data[at + u] - (min[u] + max[u]) / 2) / extent + 0.5f;
            float t = 0.5f - (data[at + v] - (min[v] + max[v]) / 2) / extent;
            builder.addVertex(data[at], data[at + 1], data[at + 2]).setUv(s, t).setColor(255, 255, 255, 255);
        }
    }

    private static void state(ShaderPrograms.Ready ready, int depth, boolean offset) {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, ready.graph().solid()
                ? GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA : GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(depth);
        if (offset) {
            RenderSystem.enablePolygonOffset();
            RenderSystem.polygonOffset(-1, -10);
        }
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
    }

    private static void restore() {
        RenderSystem.polygonOffset(0, 0);
        RenderSystem.disablePolygonOffset();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    // Blocks are part of chunk meshes, so their faces are rebuilt from their shapes

    private static void scan(ClientLevel level, BlockPos center) {
        BLOCKS.clear();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = -BLOCK_RADIUS; x <= BLOCK_RADIUS; x++) {
            for (int y = -BLOCK_HEIGHT; y <= BLOCK_HEIGHT; y++) {
                for (int z = -BLOCK_RADIUS; z <= BLOCK_RADIUS && BLOCKS.size() < MAX_BLOCKS; z++) {
                    pos.set(center.getX() + x, center.getY() + y, center.getZ() + z);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || shaderOf(state) == null) continue;
                    for (Direction side : Direction.values()) {
                        BlockPos next = pos.relative(side);
                        if (!level.getBlockState(next).isSolidRender(level, next)) {
                            BLOCKS.add(pos.immutable());
                            break;
                        }
                    }
                }
            }
        }
    }

    private static ResourceLocation shaderOf(BlockState state) {
        return PrismShaders.of(PrismShaders.Target.BLOCK, BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    private static void blocks(Vec3 camera) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !PrismShaders.any(PrismShaders.Target.BLOCK)) {
            BLOCKS.clear();
            return;
        }
        // Looking for bound blocks twice a second is enough, drawing them happens every frame
        long now = System.currentTimeMillis();
        if (now - scanned > 500 || scannedVersion != PrismShaders.version()) {
            scanned = now;
            scannedVersion = PrismShaders.version();
            scan(level, BlockPos.containing(camera));
        }
        Map<ResourceLocation, List<BlockPos>> batches = new HashMap<>();
        for (BlockPos pos : BLOCKS) {
            ResourceLocation shader = shaderOf(level.getBlockState(pos));
            if (shader != null) batches.computeIfAbsent(shader, s -> new ArrayList<>()).add(pos);
        }
        var window = Minecraft.getInstance().getMainRenderTarget();
        for (var batch : batches.entrySet()) {
            ShaderPrograms.Ready ready = ShaderPrograms.get(batch.getKey(), ShaderPrograms.Stage.QUADS);
            if (ready == null) continue;
            BufferBuilder builder = Tesselator.getInstance()
                    .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (BlockPos pos : batch.getValue()) faces(builder, level, pos, camera);
            MeshData mesh = builder.build();
            if (mesh == null) continue;
            state(ready, GL11.GL_LEQUAL, IrisCompat.shaderPack());
            ShaderPrograms.use(ready, 1, 0, window.width, window.height);
            BufferUploader.draw(mesh);
            ShaderPrograms.finish();
            restore();
        }
    }

    private static void faces(BufferBuilder builder, ClientLevel level, BlockPos pos, Vec3 camera) {
        float x = (float) (pos.getX() - camera.x), y = (float) (pos.getY() - camera.y), z = (float) (pos.getZ() - camera.z);
        for (AABB box : level.getBlockState(pos).getShape(level, pos).toAabbs()) {
            for (Direction side : Direction.values()) {
                double[] low = {box.minX, box.minY, box.minZ}, high = {box.maxX, box.maxY, box.maxZ};
                int axis = side.getAxis().ordinal();
                boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
                double plane = positive ? high[axis] : low[axis];
                if (plane == (positive ? 1 : 0)) {
                    BlockPos next = pos.relative(side);
                    if (level.getBlockState(next).isSolidRender(level, next)) continue;
                }
                // Lifted slightly so it does not flicker against the block
                plane += positive ? 0.002 : -0.002;
                int u = axis == 0 ? 2 : 0, v = axis == 1 ? 2 : 1;
                for (int corner = 0; corner < 4; corner++) {
                    double[] p = new double[3];
                    p[axis] = plane;
                    p[u] = corner == 1 || corner == 2 ? high[u] : low[u];
                    p[v] = corner >= 2 ? high[v] : low[v];
                    float s = (float) p[u], t = (float) (v == 1 ? 1 - p[v] : p[v]);
                    builder.addVertex(x + (float) p[0], y + (float) p[1], z + (float) p[2])
                            .setUv(s, t).setColor(255, 255, 255, 255);
                }
            }
        }
    }
}
