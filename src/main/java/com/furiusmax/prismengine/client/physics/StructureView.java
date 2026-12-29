package com.furiusmax.prismengine.client.physics;

import com.furiusmax.prismengine.physics.PrismStructure;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

/**
 * A structure as the block renderer sees it: its own blocks as neighbors, lit by the place it is at and by its
 * own lights. Positions are cells of the structure.
 */
final class StructureView implements BlockAndTintGetter {
    private final PrismStructure structure;
    private final Level level;
    private final Map<BlockPos, Integer> light;

    StructureView(PrismStructure structure) {
        this.structure = structure;
        level = structure.level();
        light = StructureLight.of(structure);
    }

    /** World position a cell is at, or just above the structure for the parts still in the ground */
    private BlockPos seen(BlockPos cell) {
        BlockPos here = BlockPos.containing(structure.center(cell));
        return level.getBlockState(here).canOcclude()
                ? BlockPos.containing(here.getX(), structure.getBoundingBox().maxY + 0.1, here.getZ()) : here;
    }

    @Override
    public int getBrightness(LightLayer layer, BlockPos cell) {
        BlockPos here = seen(cell);
        // Past the loaded terrain there is no light to read, which would paint it black. Open sky is assumed
        int world = level.getChunkSource().hasChunk(here.getX() >> 4, here.getZ() >> 4)
                ? level.getBrightness(layer, here)
                : layer == LightLayer.SKY && level.dimensionType().hasSkyLight() ? 15 : 0;
        return layer == LightLayer.BLOCK ? Math.max(world, light.getOrDefault(cell, 0)) : world;
    }

    @Override
    public BlockState getBlockState(BlockPos cell) {
        BlockState state = structure.cells().get(cell);
        return state == null ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    public FluidState getFluidState(BlockPos cell) {
        return getBlockState(cell).getFluidState();
    }

    @Override
    public BlockEntity getBlockEntity(BlockPos cell) {
        return null;
    }

    @Override
    public float getShade(Direction direction, boolean shade) {
        return level.getShade(direction, shade);
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return level.getLightEngine();
    }

    @Override
    public int getBlockTint(BlockPos cell, ColorResolver resolver) {
        return level.getBlockTint(seen(cell), resolver);
    }

    @Override
    public int getHeight() {
        return level.getHeight();
    }

    @Override
    public int getMinBuildHeight() {
        return level.getMinBuildHeight();
    }
}
