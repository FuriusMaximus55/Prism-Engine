package com.furiusmax.prismengine.mixin;

import com.furiusmax.prismengine.physics.PrismStructure;
import com.furiusmax.prismengine.physics.StructureCollider;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Adds the blocks of moving structures to what every entity collides with
 */
@Mixin(Entity.class)
public class StructureCollisionMixin {
    @ModifyExpressionValue(method = "collide", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<VoxelShape> prismengine$structures(List<VoxelShape> original, Vec3 movement) {
        Entity self = (Entity) (Object) this;
        var structures = PrismStructure.in(self.level());
        if (structures.isEmpty() || self instanceof PrismStructure) return original;
        // Room for stepping up as well
        AABB region = self.getBoundingBox().expandTowards(movement).expandTowards(0, self.maxUpStep(), 0);
        List<VoxelShape> shapes = new ArrayList<>(original);
        for (PrismStructure structure : structures) structure.addShapes(region, shapes);
        return shapes;
    }

    @ModifyReturnValue(method = "collide", at = @At("RETURN"))
    private Vec3 prismengine$rotated(Vec3 result, Vec3 movement) {
        Entity self = (Entity) (Object) this;
        // A player is moved by their client, checking it again a tick apart would pull them back while it turns
        if (self instanceof PrismStructure || self instanceof ServerPlayer) return result;
        for (PrismStructure structure : PrismStructure.in(self.level())) {
            if (structure.rotated()) result = StructureCollider.collide(self, result, structure);
        }
        return result;
    }
}
