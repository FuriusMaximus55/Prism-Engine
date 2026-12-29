package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.client.shader.IrisCompat;
import com.furiusmax.prismengine.physics.AnchorBlock;
import com.furiusmax.prismengine.physics.BraceBlock;
import com.furiusmax.prismengine.physics.MastBlock;
import com.furiusmax.prismengine.physics.PrismStructure;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;

/**
 * Keeps the solid blocks of every structure on the graphics card, so drawing one costs a few calls whatever its
 * size. A mesh is built again when a block changes or the light around the structure does.
 * <p>
 * See-through blocks and liquids are drawn each frame, they have to be sorted from where they are looked at. With a
 * shader pack everything is, packs expect their own pipeline.
 */
public final class StructureMeshes {
    private StructureMeshes() {}

    /** Ticks between looks at the light, which also limits how often a moving structure is built again for it */
    private static final int RELIGHT = 10;
    private static final Map<PrismStructure, Mesh> MESHES = new IdentityHashMap<>();

    private record Layer(RenderType type, VertexBuffer buffer) {}

    /** Everything worked out once about a structure */
    static final class Mesh {
        /** Cells with something to draw every frame: block entities, then see-through blocks and liquids */
        final List<BlockPos> entities = new ArrayList<>(), moving = new ArrayList<>();
        /** Cell of every brace */
        final List<BlockPos> braces = new ArrayList<>();
        /** Cell of every anchor winch */
        final List<BlockPos> anchors = new ArrayList<>();
        /** Foot of every mast */
        final List<BlockPos> masts = new ArrayList<>();
        private final List<BlockPos> visible = new ArrayList<>();
        private final List<Layer> layers = new ArrayList<>();
        private int version, checked;
        private long look;
        private boolean kept;

        private void close() {
            layers.forEach(layer -> layer.buffer().close());
            layers.clear();
        }
    }

    static Mesh of(PrismStructure structure, StructureView view, BlockRenderDispatcher blocks) {
        Mesh mesh = MESHES.get(structure);
        boolean keep = !IrisCompat.shaderPack();
        if (mesh != null && mesh.version == structure.version() && mesh.kept == keep) {
            if (Math.abs(structure.tickCount - mesh.checked) < RELIGHT) return mesh;
            mesh.checked = structure.tickCount;
            if (!keep || mesh.look == look(view, mesh)) return mesh;
        }
        if (mesh != null) mesh.close();
        mesh = build(structure, view, blocks, keep);
        MESHES.put(structure, mesh);
        return mesh;
    }

    private static Mesh build(PrismStructure structure, StructureView view, BlockRenderDispatcher blocks,
                              boolean keep) {
        Mesh mesh = new Mesh();
        mesh.version = structure.version();
        mesh.checked = structure.tickCount;
        mesh.kept = keep;
        Map<RenderType, ByteBufferBuilder> memory = new LinkedHashMap<>();
        Map<RenderType, BufferBuilder> builders = new LinkedHashMap<>();
        PoseStack pose = new PoseStack();
        var cells = structure.cells();
        for (var entry : cells.entrySet()) {
            BlockPos cell = entry.getKey();
            BlockState state = entry.getValue();
            if (state.getBlock() instanceof MastBlock && !isMast(structure, cell.below())) mesh.masts.add(cell);
            if (state.getBlock() instanceof AnchorBlock) mesh.anchors.add(cell);
            if (state.getBlock() instanceof BraceBlock) mesh.braces.add(cell);
            if (hidden(structure, cell)) continue;
            mesh.visible.add(cell);
            if (state.getBlock() instanceof EntityBlock) mesh.entities.add(cell);
            boolean moving = !state.getFluidState().isEmpty();
            if (state.getRenderShape() == RenderShape.MODEL) {
                var model = blocks.getBlockModel(state);
                long seed = state.getSeed(cell);
                for (RenderType type : model.getRenderTypes(state, RandomSource.create(seed), ModelData.EMPTY)) {
                    if (!keep || type == RenderType.translucent() || type == RenderType.tripwire()) {
                        moving = true;
                        continue;
                    }
                    BufferBuilder out = builders.computeIfAbsent(type, t -> new BufferBuilder(
                            memory.computeIfAbsent(t, k -> new ByteBufferBuilder(1 << 16)), t.mode(), t.format()));
                    pose.pushPose();
                    pose.translate(cell.getX() - 0.5, cell.getY(), cell.getZ() - 0.5);
                    blocks.getModelRenderer().tesselateBlock(view, model, state, cell, pose, out, true,
                            RandomSource.create(), seed, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
                    pose.popPose();
                }
            }
            if (moving) mesh.moving.add(cell);
        }
        builders.forEach((type, builder) -> {
            MeshData data = builder.build();
            if (data == null) return;
            VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            buffer.bind();
            buffer.upload(data);
            VertexBuffer.unbind();
            mesh.layers.add(new Layer(type, buffer));
        });
        memory.values().forEach(ByteBufferBuilder::close);
        mesh.look = look(view, mesh);
        return mesh;
    }

    /** A sample of the light and tint a mesh is baked with, to notice when they are no longer right */
    private static long look(StructureView view, Mesh mesh) {
        int size = mesh.visible.size();
        if (size == 0) return 0;
        long look = Minecraft.useAmbientOcclusion() ? 1 : 2;
        for (int i = 0; i < 16; i++) {
            BlockPos cell = mesh.visible.get((int) ((long) i * size / 16)).above();
            look = look * 31 + view.getBrightness(LightLayer.SKY, cell);
            look = look * 31 + view.getBrightness(LightLayer.BLOCK, cell);
        }
        return look * 31 + view.getBlockTint(mesh.visible.get(0), BiomeColors.GRASS_COLOR_RESOLVER);
    }

    /** Draws the kept blocks where the pose says */
    static void draw(Mesh mesh, PrismStructure structure, PoseStack pose) {
        if (mesh.layers.isEmpty()) return;
        // These shaders measure fog from the origin of the mesh, so it is moved closer by how far that is
        float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd();
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float shift = (float) Math.max(0, Math.sqrt(camera.distanceToSqr(structure.position())) - 8);
        RenderSystem.setShaderFogStart(start - shift);
        RenderSystem.setShaderFogEnd(end - shift);
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
        for (Layer layer : mesh.layers) {
            layer.type().setupRenderState();
            ShaderInstance shader = RenderSystem.getShader();
            if (shader != null) {
                if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0f, 0f, 0f);
                layer.buffer().bind();
                layer.buffer().drawWithShader(modelView, RenderSystem.getProjectionMatrix(), shader);
                VertexBuffer.unbind();
            }
            layer.type().clearRenderState();
        }
        RenderSystem.setShaderFogStart(start);
        RenderSystem.setShaderFogEnd(end);
    }

    /** Frees the memory of the structures that are gone */
    public static void tick(ClientTickEvent.Post event) {
        var level = Minecraft.getInstance().level;
        MESHES.entrySet().removeIf(entry -> {
            PrismStructure structure = entry.getKey();
            if (!structure.isRemoved() && structure.level() == level) return false;
            entry.getValue().close();
            return true;
        });
    }

    /** Builds everything again, as after changing resource packs */
    public static void clear() {
        MESHES.values().forEach(Mesh::close);
        MESHES.clear();
    }

    private static boolean isMast(PrismStructure structure, BlockPos cell) {
        BlockState state = structure.cells().get(cell);
        return state != null && state.getBlock() instanceof MastBlock;
    }

    /** A block with full neighbors on all six sides cannot be seen */
    private static boolean hidden(PrismStructure structure, BlockPos cell) {
        for (Direction side : Direction.values()) {
            BlockState next = structure.cells().get(cell.relative(side));
            if (next == null || !next.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) return false;
        }
        return true;
    }
}
