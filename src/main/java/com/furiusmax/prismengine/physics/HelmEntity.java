package com.furiusmax.prismengine.physics;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Only there so the wheel can be drawn turning
 */
public class HelmEntity extends BlockEntity {
    public HelmEntity(BlockPos pos, BlockState state) {
        super(PrismBlockTypes.HELM_ENTITY.get(), pos, state);
    }
}
