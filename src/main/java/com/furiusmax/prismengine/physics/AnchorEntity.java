package com.furiusmax.prismengine.physics;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Only there so the anchor is shown hanging while building
 */
public class AnchorEntity extends BlockEntity {
    public AnchorEntity(BlockPos pos, BlockState state) {
        super(PrismBlockTypes.ANCHOR_ENTITY.get(), pos, state);
    }
}
