package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.MastEntity;
import com.furiusmax.prismengine.physics.SailLook;
import org.joml.Matrix4f;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import com.mojang.math.Axis;
import java.util.List;
import java.util.ArrayList;
import com.furiusmax.prismengine.physics.Rigging;
import com.furiusmax.prismengine.client.shader.IrisCompat;
import com.furiusmax.prismengine.physics.AnchorBlock;
import com.furiusmax.prismengine.physics.PrismStructure;
import com.furiusmax.prismengine.physics.Wind;
import com.furiusmax.prismengine.physics.MastBlock;
import com.furiusmax.prismengine.physics.StructureFrame;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Draws the blocks of a structure the way falling blocks are drawn, so biome tints and resource packs apply,
 * plus the outline and cracks of the one being mined
 */
public class StructureRenderer extends EntityRenderer<PrismStructure> {
    private final BlockRenderDispatcher blocks;
    public StructureRenderer(EntityRendererProvider.Context context) {
        super(context);
        blocks = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(PrismStructure structure, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        var view = new StructureView(structure);
        if (structure.sailing()) keepDry(structure, partialTick, pose, buffers);
        HelmRenderer.angle = structure.wheel(partialTick);
        pose.pushPose();
        if (structure.rotated() || structure.orientation(partialTick).w < 0.9999999) {
            Vec3 pivot = structure.turningPoint().subtract(0.5, 0, 0.5);
            pose.translate(pivot.x, pivot.y, pivot.z);
            pose.mulPose(new Quaternionf(structure.orientation(partialTick)));
            pose.translate(-pivot.x, -pivot.y, -pivot.z);
        }
        var mesh = StructureMeshes.of(structure, view, blocks);
        StructureMeshes.draw(mesh, structure, pose);
        // Chests, beds and signs are drawn by their block entity
        for (BlockPos cell : mesh.entities) {
            pose.pushPose();
            pose.translate(cell.getX() - 0.5, cell.getY(), cell.getZ() - 0.5);
            drawEntity(structure, view, cell, partialTick, pose, buffers);
            pose.popPose();
        }
        for (BlockPos cell : mesh.moving) {
            drawMoving(structure, view, cell, pose, buffers, !IrisCompat.shaderPack());
        }
        for (BlockPos cell : mesh.masts) {
            BlockState state = structure.cells().get(cell);
            if (state == null || !(state.getBlock() instanceof MastBlock)) continue;
            int height = 1;
            while (isMast(structure, cell.above(height))) height++;
            var rig = structure.rigging();
            SailLook look = structure.visual(cell) instanceof MastEntity dressed ? dressed.look() : SailLook.DEFAULT;
            var mast = rig.masts.get(cell);
            // Before it is a ship the sails face the way the mast was placed
            var bow = mast == null ? state.getValue(MastBlock.FACING) : rig.bow;
            float angle = mast == null ? 0 : Mth.lerp(partialTick, mast.lastAngle, mast.angle);
            float set = mast == null ? 0 : Mth.lerp(partialTick, mast.lastSet, mast.set);
            float wind = Mth.wrapDegrees(rig.windYaw - structure.heading() - bow.toYRot());
            float fill = mast == null ? 0 : (float) (Wind.catches(wind, angle) * (0.4 + 0.6 * rig.windStrength));
            // Where its braces are, from the middle of the foot
            List<float[]> braces = new ArrayList<>();
            if (mast != null) {
                for (BlockPos brace : mesh.braces) {
                    if (!cell.equals(Rigging.mastFor(brace, rig.masts.keySet()))) continue;
                    braces.add(new float[]{brace.getX() - cell.getX(), brace.getY() - cell.getY() + 0.56f,
                            brace.getZ() - cell.getZ(), Rigging.side(brace, cell, bow)});
                }
            }
            pose.pushPose();
            pose.translate(cell.getX() - 0.5, cell.getY(), cell.getZ() - 0.5);
            MastRenderer.draw(pose, buffers, height, bow, angle, set, fill,
                    mast == null ? Float.NaN : rig.windYaw - structure.heading(), rig.windStrength,
                    structure.tickCount + partialTick,
                    LevelRenderer.getLightColor(view, cell.above(height)), braces, SoftRope.of(structure, cell),
                    mast != null && (look.style() != SailLook.Style.SQUARE
                            || cell.equals(Rigging.aftMost(rig.masts.keySet(), bow)))
                            ? structure.shape().gaff(cell, bow) : null, look);
            pose.popPose();
        }
        for (BlockPos cell : mesh.anchors) {
            BlockState state = structure.cells().get(cell);
            if (state == null || !(state.getBlock() instanceof AnchorBlock)) continue;
            pose.pushPose();
            pose.translate(cell.getX() - 0.5, cell.getY(), cell.getZ() - 0.5);
            AnchorRenderer.arm(pose, buffers, state.getValue(AnchorBlock.FACING).toYRot(),
                    LevelRenderer.getLightColor(view, cell));
            pose.popPose();
        }
        if (structure.sailing() && structure.flood() > -999) drawFlood(structure, view, pose, buffers);
        if (StructureMining.target() == structure) highlight(structure, pose, buffers);
        pose.popPose();
        HelmRenderer.angle = 0;
        for (BlockPos cell : mesh.anchors) drawAnchor(structure, cell, partialTick, pose, buffers);
        super.render(structure, yaw, partialTick, pose, buffers, light);
    }

    /** The chain and the anchor, which hang in the world and do not turn with the ship */
    private void drawAnchor(PrismStructure structure, BlockPos cell, float partialTick, PoseStack pose,
                            MultiBufferSource buffers) {
        BlockState state = structure.cells().get(cell);
        if (state == null || !(state.getBlock() instanceof AnchorBlock)) return;
        Vec3 origin = structure.getPosition(partialTick);
        Vec3 pivot = structure.turningPoint().subtract(0.5, 0, 0.5);
        Vector3f arm = new Quaternionf(structure.orientation(partialTick))
                .transform(AnchorBlock.hawse(cell, state).subtract(0.5, 0, 0.5).subtract(pivot).toVector3f());
        Vec3 hawse = origin.add(pivot).add(arm.x, arm.y, arm.z);
        var anchor = structure.rigging().anchors.get(cell);
        Vec3 end = anchor == null || anchor.at == null ? hawse : anchor.lastAt.lerp(anchor.at, partialTick);

        List<Vec3> points = new ArrayList<>();
        if (anchor != null) points = anchor.chain.points(partialTick);
        if (points.size() >= 2) {
            points.set(0, hawse);
            points.set(points.size() - 1, end);
            AnchorRenderer.chain(pose, buffers, points.stream().map(point -> point.subtract(origin)).toList(),
                    point -> LevelRenderer.getLightColor(structure.level(), BlockPos.containing(point.add(origin))));
        }
        // It turns to face the pull of its chain
        double dx = hawse.x - end.x, dz = hawse.z - end.z;
        float facing = dx * dx + dz * dz > 1 ? (float) Math.toDegrees(Math.atan2(-dx, dz))
                : state.getValue(AnchorBlock.FACING).toYRot() + structure.heading();
        Vec3 at = end.subtract(origin);
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(-facing));
        AnchorRenderer.anchor(pose, buffers, LevelRenderer.getLightColor(structure.level(), BlockPos.containing(end)));
        pose.popPose();
    }

    /**
     * What has to be drawn again every frame
     *
     * @param kept whether the solid layers of the block are already in the mesh
     */
    private void drawMoving(PrismStructure structure, StructureView view, BlockPos cell, PoseStack pose,
                            MultiBufferSource buffers, boolean kept) {
        BlockState state = structure.cells().get(cell);
        if (state == null) return;
        pose.pushPose();
        pose.translate(cell.getX() - 0.5, cell.getY(), cell.getZ() - 0.5);
        var fluid = state.getFluidState();
        if (!fluid.isEmpty()) {
            blocks.renderLiquid(cell, view, new ShiftedConsumer(
                    buffers.getBuffer(RenderType.translucentMovingBlock()), pose.last(),
                    -(cell.getX() & 15), -(cell.getY() & 15), -(cell.getZ() & 15)), state, fluid);
        }
        if (state.getRenderShape() == RenderShape.MODEL) {
            var model = blocks.getBlockModel(state);
            long seed = state.getSeed(cell);
            for (var type : model.getRenderTypes(state, RandomSource.create(seed), ModelData.EMPTY)) {
                if (kept && type != RenderType.translucent() && type != RenderType.tripwire()) continue;
                blocks.getModelRenderer().tesselateBlock(view, model, state, cell, pose,
                        buffers.getBuffer(RenderTypeHelper.getMovingBlockRenderType(type)), true,
                        RandomSource.create(), seed, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
            }
        }
        pose.popPose();
    }

    /**
     * Surface of the water that got in. Drawn solid, a see-through one would be hidden by the lid that keeps the
     * sea out
     */
    private void drawFlood(PrismStructure structure, StructureView view, PoseStack pose, MultiBufferSource buffers) {
        double line = structure.flood();
        var sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS)
                .apply(ResourceLocation.withDefaultNamespace("block/water_still"));
        var out = buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        int top = Mth.ceil(line) - 1;
        int highest = structure.room().stream().mapToInt(BlockPos::getY).max().orElse(0);
        // Full to the top, there is no surface inside
        if (line >= highest + 0.95) return;
        var frame = structure.frame();
        for (BlockPos cell : structure.room()) {
            if (cell.getY() != top || structure.cells().containsKey(cell)) continue;
            // Under the sea it is all one water
            Vec3 over = frame.toWorld(new Vec3(cell.getX() + 0.5, highest + 1.3, cell.getZ() + 0.5));
            if (!structure.level().getFluidState(BlockPos.containing(over)).isEmpty()) continue;
            int color = view.getBlockTint(cell, BiomeColors.WATER_COLOR_RESOLVER);
            int light = LevelRenderer.getLightColor(view, cell);
            float x = cell.getX() - 0.5f, y = (float) line, z = cell.getZ() - 0.5f;
            float[][] corners = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
            for (float[] corner : corners) {
                out.addVertex(pose.last(), x + corner[0], y, z + corner[1])
                        .setColor(color >> 16 & 255, color >> 8 & 255, color & 255, 255)
                        .setUv(sprite.getU(corner[0]), sprite.getV(corner[1])).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light).setNormal(pose.last(), 0, 1, 0);
            }
        }
    }

    private static boolean isMast(PrismStructure structure, BlockPos cell) {
        BlockState state = structure.cells().get(cell);
        return state != null && state.getBlock() instanceof MastBlock;
    }

    /** How far under the height of the fluid the game really draws its surface */
    private static final double SUNK = 0.001;
    /**
     * Heights over and under that surface where the lid goes. With the eye almost touching the water, whatever room is
     * left between the two shows as a blue stripe across the screen, so the closest pair all but touches it
     */
    private static final float[] SIDES = {0.004f, 0.0008f, 0.00003f, -0.00003f, -0.0008f, -0.004f};

    /**
     * The sea is still there where the ship is. Like vanilla boats, an invisible lid at the water line over the
     * inside of the hull keeps the water from being drawn in it
     */
    private void keepDry(PrismStructure structure, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        var frame = structure.frame();
        var lid = structure.shape().lid;
        if (lid.isEmpty()) return;
        var mask = buffers.getBuffer(RenderType.waterMask());
        // The pose is at the drawn position of the entity, which lags the current one between ticks
        Vec3 drawn = structure.getPosition(partialTick);
        var turn = structure.orientation(partialTick);
        var between = new StructureFrame(new Vec3(drawn.x - 0.5, drawn.y, drawn.z - 0.5), frame.pivot(), turn);
        BlockPos.MutableBlockPos sea = new BlockPos.MutableBlockPos();
        double known = Double.NaN;
        for (BlockPos cell : lid) {
            // Full of water to the top, the sea shows as it is
            if (structure.flood() >= cell.getY() + 1) continue;
            Vec3 middle = between.toWorld(Vec3.atCenterOf(cell));
            // False while the line is unknown
            if (Math.abs(known - middle.y) > 0.85) continue;
            // The water line rarely goes through the middle of a cell, so it is looked for above and below too
            for (int near = 1; near >= -1; near--) {
                sea.set(middle.x, middle.y + near, middle.z);
                var fluid = structure.level().getFluidState(sea);
                if (fluid.isEmpty() || !structure.level().getFluidState(sea.above()).isEmpty()) continue;
                double line = sea.getY() + fluid.getHeight(structure.level(), sea);
                known = line;
                if (Math.abs(line - middle.y) > 0.85) break;
                // It has to be in front of the water, but the view bobs and the game does not know on which side of it
                // the eye really is. So there is one just over and one just under, each seen from its side
                float[][] corners = {{-0.05f, -0.05f}, {-0.05f, 1.05f}, {1.05f, 1.05f}, {1.05f, -0.05f}};
                for (float off : SIDES) {
                    float y = (float) (line - SUNK + off - drawn.y);
                    for (int i = 0; i < 4; i++) {
                        // Seen from below the corners have to go the other way round
                        float[] corner = corners[off < 0 ? 3 - i : i];
                        Vec3 at = between.toWorld(new Vec3(cell.getX() + corner[0], cell.getY() + 0.5,
                                cell.getZ() + corner[1])).subtract(drawn);
                        mask.addVertex(pose.last(), (float) at.x, y, (float) at.z);
                    }
                }
                break;
            }
        }
    }

    private void drawEntity(PrismStructure structure, StructureView view, BlockPos cell, float partialTick,
                            PoseStack pose, MultiBufferSource buffers) {
        BlockEntity entity = structure.visual(cell);
        if (entity == null) return;
        var renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(entity);
        if (renderer == null) return;
        renderer.render(entity, partialTick, pose, buffers,
                LevelRenderer.getLightColor(view, cell), OverlayTexture.NO_OVERLAY);
    }

    private void highlight(PrismStructure structure, PoseStack pose, MultiBufferSource buffers) {
        BlockPos cell = StructureMining.cell();
        BlockState state = structure.cells().get(cell);
        if (state == null) return;
        pose.pushPose();
        pose.translate(cell.getX() - 0.5, cell.getY(), cell.getZ() - 0.5);
        var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (!shape.isEmpty()) {
            LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), shape.bounds().inflate(0.002),
                    0, 0, 0, 0.4f);
        }
        int stage = StructureMining.stage();
        if (stage >= 0) {
            var cracks = new SheetedDecalTextureGenerator(
                    buffers.getBuffer(ModelBakery.DESTROY_TYPES.get(stage)), pose.last(), 1);
            blocks.renderBreakingTexture(state, BlockPos.containing(structure.corner(cell)), structure.level(),
                    pose, cracks, ModelData.EMPTY);
        }
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(PrismStructure structure) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
