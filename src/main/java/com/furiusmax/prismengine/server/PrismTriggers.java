package com.furiusmax.prismengine.server;

import com.furiusmax.prismengine.core.anim.PrismAbilityDefinition;
import com.furiusmax.prismengine.core.anim.PrismTriggerDefinition;
import com.furiusmax.prismengine.core.anim.PrismTriggerDefinition.Event;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerFlyableFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Runs the {@code .prismtrigger} files: abilities and effects started by what players do, without code
 */
final class PrismTriggers {
    /** Ticks between readings of the files, and between checks of lasting conditions */
    private static final int RELOAD = 20, CHECK = 4;

    private record Key(UUID player, ResourceLocation trigger) {}

    private static Map<ResourceLocation, PrismTriggerDefinition> triggers = Map.of();
    private static final Map<Key, Long> READY = new HashMap<>();
    /** Effects kept by lasting conditions that are true right now */
    private static final Map<Key, UUID> LASTING = new HashMap<>();
    private static final Set<UUID> SNEAKING = new HashSet<>();
    private static final Random RANDOM = new Random();
    private static int ticks;
    /** What a trigger does never sets off another one */
    private static boolean firing;

    private PrismTriggers() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post e) -> {
            if (e.getEntity().level().isClientSide()) return;
            Entity attacker = e.getSource().getEntity(), direct = e.getSource().getDirectEntity();
            if (attacker instanceof ServerPlayer player && player != e.getEntity()) {
                if (direct == player) fire(Event.HIT, player, e.getEntity(), player.getMainHandItem(), 0);
                else if (direct instanceof Projectile) {
                    fire(Event.SHOOT_HIT, player, e.getEntity(), player.getMainHandItem(), 0);
                }
            }
            if (e.getEntity() instanceof ServerPlayer player) {
                fire(Event.HURT, player, attacker == player ? null : attacker, player.getMainHandItem(), 0);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (e.getSource().getEntity() instanceof ServerPlayer player && player != e.getEntity()) {
                fire(Event.KILL, player, e.getEntity(), player.getMainHandItem(), 0);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem e) -> {
            if (e.getEntity() instanceof ServerPlayer player) fire(Event.USE, player, null, e.getItemStack(), 0);
        });
        NeoForge.EVENT_BUS.addListener((LivingEvent.LivingJumpEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                fire(Event.JUMP, player, null, player.getMainHandItem(), 0);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingFallEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                fire(Event.FALL, player, null, player.getMainHandItem(), e.getDistance());
            }
        });
        // Players allowed to fly, as in creative, take no fall damage and get this event instead
        NeoForge.EVENT_BUS.addListener((PlayerFlyableFallEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                fire(Event.FALL, player, null, player.getMainHandItem(), e.getDistance());
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) forget(player);
        });
    }

    static void clear() {
        triggers = Map.of();
        READY.clear();
        LASTING.clear();
        SNEAKING.clear();
        ticks = 0;
    }

    private static void forget(ServerPlayer player) {
        LASTING.entrySet().removeIf(entry -> {
            if (!entry.getKey().player().equals(player.getUUID())) return false;
            PrismEffects.stop(player.server, entry.getValue());
            return true;
        });
        SNEAKING.remove(player.getUUID());
    }

    private static void fire(Event event, ServerPlayer player, Entity enemy, ItemStack item, float distance) {
        if (firing || player.isSpectator()) return;
        for (var entry : triggers.entrySet()) {
            PrismTriggerDefinition trigger = entry.getValue();
            if (trigger.on() != event || !trigger.enabled() || !matches(trigger.item(), item)) continue;
            if (event == Event.FALL && distance < trigger.min()) continue;
            run(entry.getKey(), trigger, player, enemy);
        }
    }

    private static boolean matches(String wanted, ItemStack stack) {
        if (wanted == null) return true;
        if (stack.isEmpty()) return false;
        if (wanted.startsWith("#")) {
            return stack.is(TagKey.create(Registries.ITEM, ResourceLocation.parse(wanted.substring(1))));
        }
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(ResourceLocation.parse(wanted));
    }

    /** @return whether the cooldown let it happen */
    private static boolean run(ResourceLocation id, PrismTriggerDefinition trigger, ServerPlayer player, Entity enemy) {
        Key key = new Key(player.getUUID(), id);
        long now = player.server.overworld().getGameTime();
        Long ready = READY.get(key);
        if (ready != null && now < ready) return false;
        if (!PrismConditions.all(trigger.checks(), player, enemy)) return false;
        if (trigger.chance() < 1 && RANDOM.nextFloat() >= trigger.chance()) return false;
        firing = true;
        try {
            if (trigger.ability() != null) {
                // A trigger never cuts short what the player is already doing
                if (PrismAbilities.casting(player) || PrismAbilities.charging(player) != null) return false;
                if (!PrismAbilities.cast(player, ResourceLocation.parse(trigger.ability()), enemy)) return false;
            } else {
                PrismAbilities.perform(player, player.serverLevel(), id, trigger.action(), enemy);
            }
        } finally {
            firing = false;
        }
        READY.put(key, now + (long) Math.ceil(trigger.cooldown() * 20));
        return true;
    }

    private static void tick(MinecraftServer server) {
        if (ticks++ % RELOAD == 0) triggers = ServerPrisms.triggers();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isCrouching()) {
                if (SNEAKING.add(player.getUUID())) fire(Event.SNEAK, player, null, player.getMainHandItem(), 0);
            } else {
                SNEAKING.remove(player.getUUID());
            }
        }
        if (ticks % CHECK != 0) return;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            for (var entry : triggers.entrySet()) {
                if (entry.getValue().on().lasting()) keep(entry.getKey(), entry.getValue(), player);
            }
        }
        // Effects of triggers that were deleted, disabled or changed to something else
        LASTING.entrySet().removeIf(entry -> {
            PrismTriggerDefinition trigger = triggers.get(entry.getKey().trigger());
            if (trigger != null && trigger.enabled() && trigger.on().lasting() && trigger.action() != null) return false;
            PrismEffects.stop(server, entry.getValue());
            return true;
        });
    }

    private static boolean holds(PrismTriggerDefinition trigger, ServerPlayer player) {
        if (!trigger.enabled() || !player.isAlive() || player.isSpectator()) return false;
        if (!PrismConditions.all(trigger.checks(), player, null)) return false;
        return switch (trigger.on()) {
            case HOLDING -> matches(trigger.item(), player.getMainHandItem())
                    || matches(trigger.item(), player.getOffhandItem());
            case WEARING -> {
                for (ItemStack armor : player.getArmorSlots()) {
                    if (matches(trigger.item(), armor)) yield true;
                }
                yield false;
            }
            case POTION -> BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(trigger.effect()))
                    .map(player::hasEffect).orElse(false);
            default -> false;
        };
    }

    /** Starts, restarts or stops what a lasting condition keeps on a player */
    private static void keep(ResourceLocation id, PrismTriggerDefinition trigger, ServerPlayer player) {
        Key key = new Key(player.getUUID(), id);
        UUID handle = LASTING.get(key);
        if (!holds(trigger, player)) {
            if (handle != null) {
                PrismEffects.stop(player.server, handle);
                LASTING.remove(key);
            }
            return;
        }
        // Abilities simply repeat as their cooldown allows
        if (trigger.ability() != null) {
            run(id, trigger, player, null);
            return;
        }
        if (handle != null && PrismEffects.running(player.server, handle)) return;
        PrismAbilityDefinition.Action action = trigger.action();
        ResourceLocation prism = ResourceLocation.parse(action.prism());
        // One saved with the world by an earlier session would be doubled
        PrismEffects.stop(player, prism);
        UUID started = action.target() == PrismAbilityDefinition.Target.SELF
                ? PrismEffects.attach(player, prism, false, player.getViewYRot(1), player.getViewXRot(1), action.cast())
                : PrismEffects.attach(player, prism, action.cast());
        if (started != null) LASTING.put(key, started);
    }
}
