package com.furiusmax.prismengine.server;

import com.furiusmax.prismengine.core.anim.PrismTriggerDefinition;
import com.mojang.logging.LogUtils;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Extra requirements of triggers, written in their {@code if} list. Mods add their own, which the trigger
 * editor then offers next to the built in ones:
 *
 * <pre>{@code
 * PrismConditions.register(ResourceLocation.fromNamespaceAndPath("witcher", "perk"), "perk name",
 *         context -> Perks.isEquipped(context.player(), context.value()));
 * }</pre>
 *
 * Register while the mod loads, on both sides, so clients can list them
 */
public final class PrismConditions {
    /**
     * @param player who the trigger is about to act for
     * @param enemy who it happened against, {@code null} if there is nobody
     * @param value text written next to the condition, empty if none
     */
    public record Context(ServerPlayer player, Entity enemy, String value) {}

    @FunctionalInterface
    public interface Condition {
        /** @return whether the trigger may happen. Runs on the server thread, often for lasting triggers */
        boolean test(Context context);
    }

    private record Entry(String hint, Condition condition) {}

    private static final Map<ResourceLocation, Entry> REGISTRY = new ConcurrentHashMap<>();
    /** Each broken or missing condition is reported once */
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private PrismConditions() {}

    /**
     * @param id name used in trigger files, in the namespace of the mod adding it
     * @param hint what the value means, shown by the editor, empty if it takes none
     * @param condition test to run
     * @throws IllegalStateException if the name is taken
     */
    public static void register(ResourceLocation id, String hint, Condition condition) {
        if (REGISTRY.putIfAbsent(id, new Entry(hint, condition)) != null) {
            throw new IllegalStateException("Condition registered twice: " + id);
        }
    }

    /** @return every known condition, sorted */
    public static List<ResourceLocation> ids() {
        List<ResourceLocation> out = new ArrayList<>(REGISTRY.keySet());
        Collections.sort(out);
        return out;
    }

    /** @return what the value of a condition means, empty if it takes none */
    public static String hint(ResourceLocation id) {
        Entry entry = REGISTRY.get(id);
        return entry == null ? "" : entry.hint();
    }

    /** @return whether all of them hold. An unknown or failing condition never does */
    static boolean all(List<PrismTriggerDefinition.Check> checks, ServerPlayer player, Entity enemy) {
        for (PrismTriggerDefinition.Check check : checks) {
            Entry entry = REGISTRY.get(ResourceLocation.parse(check.id()));
            if (entry == null) {
                if (REPORTED.add(check.id())) LogUtils.getLogger().warn("Unknown trigger condition {}", check.id());
                return false;
            }
            try {
                if (entry.condition().test(new Context(player, enemy, check.value())) == check.not()) return false;
            } catch (RuntimeException e) {
                if (REPORTED.add(check.id() + " " + check.value())) {
                    LogUtils.getLogger().error("Trigger condition {} with '{}' failed", check.id(), check.value(), e);
                }
                return false;
            }
        }
        return true;
    }

    private static void add(String name, String hint, Condition condition) {
        register(ResourceLocation.fromNamespaceAndPath("prismengine", name), hint, condition);
    }

    private static boolean item(ItemStack stack, String wanted) {
        return !stack.isEmpty() && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(ResourceLocation.parse(wanted));
    }

    private static float percent(LivingEntity living) {
        return living.getHealth() / living.getMaxHealth() * 100;
    }

    static {
        add("has_tag", "tag given with /tag", c -> c.player().getTags().contains(c.value()));
        add("health_below", "percent", c -> percent(c.player()) < Float.parseFloat(c.value()));
        add("health_above", "percent", c -> percent(c.player()) > Float.parseFloat(c.value()));
        add("enemy_health_below", "percent",
                c -> c.enemy() instanceof LivingEntity living && percent(living) < Float.parseFloat(c.value()));
        add("enemy_is", "entity, like minecraft:zombie", c -> c.enemy() != null
                && BuiltInRegistries.ENTITY_TYPE.getKey(c.enemy().getType()).equals(ResourceLocation.parse(c.value())));
        add("has_effect", "potion, like minecraft:speed", c -> BuiltInRegistries.MOB_EFFECT
                .getHolder(ResourceLocation.parse(c.value())).map(c.player()::hasEffect).orElse(false));
        add("holding", "item", c -> item(c.player().getMainHandItem(), c.value())
                || item(c.player().getOffhandItem(), c.value()));
        add("wearing", "item", c -> {
            for (ItemStack armor : c.player().getArmorSlots()) {
                if (item(armor, c.value())) return true;
            }
            return false;
        });
        add("sneaking", "", c -> c.player().isCrouching());
        add("sprinting", "", c -> c.player().isSprinting());
        add("on_ground", "", c -> c.player().onGround());
        add("in_water", "", c -> c.player().isInWater());
        add("night", "", c -> c.player().level().isNight());
        add("raining", "", c -> c.player().level().isRaining());
        add("dimension", "like minecraft:the_nether",
                c -> c.player().level().dimension().location().equals(ResourceLocation.parse(c.value())));
    }
}
