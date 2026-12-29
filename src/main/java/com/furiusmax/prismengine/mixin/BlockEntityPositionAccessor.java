package com.furiusmax.prismengine.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets a block entity move with its block, so it is the same object for whoever has it open
 */
@Mixin(BlockEntity.class)
public interface BlockEntityPositionAccessor {
    @Mutable
    @Accessor("worldPosition")
    void prismengine$setPosition(BlockPos pos);
}
