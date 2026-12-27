package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.core.PrismDefinition.Side;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/**
 * Evaluates the {@link PrismDefinition.Bind} rule of an effect against what an entity is holding
 */
final class HeldItems {
    static boolean matches(LivingEntity entity, PrismDefinition definition) {
        var bind = definition.bind();
        if (bind == null) return true;
        ItemStack stack = entity.getItemInHand(definition.anchor().side() == Side.MAIN
                ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        boolean block = stack.getItem() instanceof BlockItem;
        boolean category = switch (bind.hold()) {
            case ALWAYS -> true;
            case EMPTY -> stack.isEmpty();
            case ITEM -> !stack.isEmpty() && !block;
            case BLOCK -> block;
            case ANY -> !stack.isEmpty();
        };
        return category && (bind.items().isEmpty() || bind.items().stream().anyMatch(id -> is(stack, id)));
    }

    private static boolean is(ItemStack stack, String id) {
        if (id.startsWith("#")) {
            return stack.is(TagKey.create(Registries.ITEM, ResourceLocation.parse(id.substring(1))));
        }
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(ResourceLocation.parse(id));
    }
}
