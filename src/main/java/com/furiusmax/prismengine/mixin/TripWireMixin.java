package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismPlots;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A trip wire of a structure looks for who crosses it where it is seen
 */
@Mixin(TripWireBlock.class)
public class TripWireMixin {
    @WrapOperation(method = "checkPressed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<Entity> prismengine$crossing(Level level, Entity except, AABB box, Operation<List<Entity>> original) {
        List<Entity> seen = PrismPlots.entitiesAt(level, box);
        return seen != null ? seen : original.call(level, except, box);
    }
}
