package com.furiusmax.prismengine.physics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Shows the yard and furled sail while building, and keeps how the mast is dressed. Only the foot of a mast is
 * asked for it, and it travels with the block when the ship is assembled or taken apart
 */
public class MastEntity extends BlockEntity {
    private SailLook look = SailLook.DEFAULT;

    public MastEntity(BlockPos pos, BlockState state) {
        super(PrismBlockTypes.MAST_ENTITY.get(), pos, state);
    }

    /** @return how this mast is dressed */
    public SailLook look() {
        return look;
    }

    /** Dresses the mast */
    public void dress(SailLook look) {
        this.look = look;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (look != SailLook.DEFAULT) tag.put("Look", look.save());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        look = tag.contains("Look") ? SailLook.load(tag.getCompound("Look")) : SailLook.DEFAULT;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
