package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismStructure;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Sneaking asks whether the next step would have ground under it, which may be a structure
 */
@Mixin(Player.class)
public class StructureEdgeMixin {
    @WrapOperation(method = {"maybeBackOffFromEdge", "canFallAtLeast"}, require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"))
    private boolean prismengine$ground(Level level, Entity entity, AABB next, Operation<Boolean> original) {
        boolean empty = original.call(level, entity, next);
        if (!empty) return false;
        for (PrismStructure structure : PrismStructure.in(level)) {
            if (structure.collides(next)) return false;
        }
        return true;
    }
}
