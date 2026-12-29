package com.furiusmax.prismengine.physics;

import com.mojang.serialization.MapCodec;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Turns what was built around it into a structure. In the world a click opens its settings, on a structure it
 * turns it back into blocks
 */
public class AssemblyCoreBlock extends BaseEntityBlock {
    public static final MapCodec<AssemblyCoreBlock> CODEC = simpleCodec(AssemblyCoreBlock::new);

    /** Opens the settings screen, set by the client */
    public static Consumer<BlockPos> screen = pos -> {};

    public AssemblyCoreBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AssemblyCoreEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (level.isClientSide) screen.accept(pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
