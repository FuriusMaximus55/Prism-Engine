package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.StructureMechanics;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Blocks of structures act on entities that touch, walk on or land on them
 */
@Mixin(Entity.class)
public class EntityMechanicsMixin {
    @Inject(method = "checkInsideBlocks", at = @At("TAIL"))
    private void prismengine$touch(CallbackInfo ci) {
        StructureMechanics.touch((Entity) (Object) this);
    }

    /** What it is inside of, where the world only has air */
    @ModifyReturnValue(method = "getInBlockState", at = @At("RETURN"))
    private BlockState prismengine$inside(BlockState original) {
        if (!original.isAir()) return original;
        var inside = StructureMechanics.inside((Entity) (Object) this);
        return inside == null ? original : inside;
    }

    /** Soul sand, honey */
    @ModifyReturnValue(method = "getBlockSpeedFactor", at = @At("RETURN"))
    private float prismengine$speed(float original) {
        var floor = StructureMechanics.floor((Entity) (Object) this);
        return floor == null ? original : floor.state().getBlock().getSpeedFactor();
    }

    @ModifyReturnValue(method = "getBlockJumpFactor", at = @At("RETURN"))
    private float prismengine$jump(float original) {
        var floor = StructureMechanics.floor((Entity) (Object) this);
        return floor == null ? original : floor.state().getBlock().getJumpFactor();
    }

    /** Hay bales and beds soften a fall */
    @WrapOperation(method = "checkFallDamage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;fallOn(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;F)V"))
    private void prismengine$land(Block block, Level level, BlockState state, BlockPos pos, Entity entity,
                                  float distance, Operation<Void> original) {
        var floor = StructureMechanics.floor(entity);
        if (floor == null) original.call(block, level, state, pos, entity, distance);
        else original.call(floor.state().getBlock(), floor.level(entity), floor.state(), floor.pos(), entity, distance);
    }

    /** Slime blocks and beds bounce */
    @WrapOperation(method = "move", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;updateEntityAfterFallOn(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;)V"))
    private void prismengine$bounce(Block block, BlockGetter level, Entity entity, Operation<Void> original) {
        var floor = StructureMechanics.floor(entity);
        original.call(floor == null ? block : floor.state().getBlock(), level, entity);
    }
}
