package com.furiusmax.prismengine.physics;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A piece of mast. Stacked, the column carries a square sail as big as it is tall, facing the way the bow is
 */
public class MastBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final MapCodec<MastBlock> CODEC = simpleCodec(MastBlock::new);
    private static final VoxelShape SHAPE = Block.box(5, 0, 5, 11, 16, 11);

    /** Pieces a mast needs to carry a sail */
    public static final int SHORTEST = 3;

    /** @return width of the sail of a mast, in blocks */
    public static float sailWidth(int height) {
        return Math.min(21, height * 0.75f + 1);
    }

    /** @return height of that sail when fully set */
    public static float sailDrop(int height) {
        return height * 0.7f;
    }

    /** One yard of a mast: how high it hangs, how wide its sail is and how far that falls */
    public record Yard(float top, float width, float drop) {}

    /** Space between a sail and the yard under it */
    private static final float GAP = 0.35f;

    /** @return the yards of a mast from the lowest up. The taller it is the more sails it stacks, each one smaller */
    public static List<Yard> yards(int height) {
        return yards(height, height - 0.35f - sailDrop(height));
    }

    /**
     * @param bottom height the lowest sail may come down to
     * @return the same for a mast that keeps its lower part for something else
     */
    public static List<Yard> yards(int height, float bottom) {
        float[][] shares = {{1}, {0.58f, 0.42f}, {0.44f, 0.33f, 0.23f}, {0.36f, 0.28f, 0.21f, 0.15f}};
        float[] widths = {1, 0.78f, 0.6f, 0.46f};
        float space = height - 0.35f - bottom;
        int tiers = height >= 19 ? 4 : height >= 13 ? 3 : height >= 8 ? 2 : 1;
        // No slivers of cloth on a mast with little room
        float[] share = shares[Math.max(1, Math.min(tiers, (int) (space / 1.8f))) - 1];
        float room = space - GAP * (share.length - 1);
        float top = bottom;
        List<Yard> yards = new ArrayList<>();
        for (int i = 0; i < share.length; i++) {
            top += room * share[i] + (i == 0 ? 0 : GAP);
            yards.add(new Yard(top, sailWidth(height) * widths[i], room * share[i]));
        }
        return yards;
    }

    /** Shortest mast that carries a gaff sail, when it is the one furthest aft */
    public static final int GAFF = 8;

    /** @return length of the boom of the gaff sail */
    public static float boom(int height) {
        return Math.min(9, sailWidth(height) / 2 + 1.5f);
    }

    public MastBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MastEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
