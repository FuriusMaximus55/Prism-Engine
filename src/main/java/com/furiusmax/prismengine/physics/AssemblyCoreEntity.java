package com.furiusmax.prismengine.physics;

import com.furiusmax.prismengine.PrismConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * The area an assembly core takes
 */
public class AssemblyCoreEntity extends BlockEntity {
    /** Blocks taken in each direction, in the order of {@link Direction#values()} */
    private final int[] range = {2, 8, 5, 5, 5, 5};
    private boolean water;
    private boolean outline = true;

    public AssemblyCoreEntity(BlockPos pos, BlockState state) {
        super(PrismBlockTypes.CORE_ENTITY.get(), pos, state);
    }

    /** @return blocks taken towards a side */
    public int range(Direction side) {
        return range[side.ordinal()];
    }

    /** @return whether water in the area becomes part of the structure */
    public boolean water() {
        return water;
    }

    /** @return whether the area is drawn */
    public boolean outline() {
        return outline;
    }

    /** @return the area, in world coordinates */
    public AABB area() {
        BlockPos pos = getBlockPos();
        return new AABB(pos.getX() - range(Direction.WEST), pos.getY() - range(Direction.DOWN),
                pos.getZ() - range(Direction.NORTH), pos.getX() + range(Direction.EAST) + 1,
                pos.getY() + range(Direction.UP) + 1, pos.getZ() + range(Direction.SOUTH) + 1);
    }

    /** Server: takes the settings a player chose, within the limits of the config */
    public void configure(int[] values, boolean includeWater, boolean showOutline) {
        int max = PrismConfig.SHIP_MAX_RANGE.get();
        for (int i = 0; i < range.length && i < values.length; i++) range[i] = Mth.clamp(values[i], 0, max);
        water = includeWater;
        outline = showOutline;
        setChanged();
        if (level != null) level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    /** The structure came back facing another way, the area turns with it */
    void turn(Rotation rotation) {
        int[] before = range.clone();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            range[rotation.rotate(side).ordinal()] = before[side.ordinal()];
        }
        setChanged();
        if (level != null) level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putIntArray("Range", range);
        tag.putBoolean("Water", water);
        tag.putBoolean("Outline", outline);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int[] saved = tag.getIntArray("Range");
        System.arraycopy(saved, 0, range, 0, Math.min(saved.length, range.length));
        water = tag.getBoolean("Water");
        outline = !tag.contains("Outline") || tag.getBoolean("Outline");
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
