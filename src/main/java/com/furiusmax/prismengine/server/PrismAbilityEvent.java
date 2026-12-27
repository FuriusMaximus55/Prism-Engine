package com.furiusmax.prismengine.server;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/**
 * Fired on {@code NeoForge.EVENT_BUS}, on the server, so other mods can react to abilities
 */
public abstract class PrismAbilityEvent extends Event {
    private final LivingEntity caster;
    private final ResourceLocation ability;
    private final float power = PrismAbilities.firing;

    protected PrismAbilityEvent(LivingEntity caster, ResourceLocation ability) {
        this.caster = caster;
        this.ability = ability;
    }

    public LivingEntity getCaster() {
        return caster;
    }

    public ResourceLocation getAbility() {
        return ability;
    }

    /** @return how charged the ability was let go, from 0 to 1, and 0 for one cast at once */
    public float getPower() {
        return power;
    }

    /** Before an ability starts. Cancel to stop it */
    public static final class Cast extends PrismAbilityEvent implements ICancellableEvent {
        Cast(LivingEntity caster, ResourceLocation ability) {
            super(caster, ability);
        }
    }

    /** The timeline reached an {@code event} action, the moment to apply damage or anything else */
    public static final class Action extends PrismAbilityEvent {
        private final String name;

        Action(LivingEntity caster, ResourceLocation ability, String name) {
            super(caster, ability);
            this.name = name;
        }

        public String getName() {
            return name;
        }
    }

    /**
     * A targeted action reached a creature, the place to deal damage
     */
    public static final class Reach extends PrismAbilityEvent {
        private final LivingEntity target;
        private final int index;

        Reach(LivingEntity caster, ResourceLocation ability, LivingEntity target, int index) {
            super(caster, ability);
            this.target = target;
            this.index = index;
        }

        public LivingEntity getTarget() {
            return target;
        }

        /** @return position in the chain or area, {@code 0} for the first */
        public int getIndex() {
            return index;
        }
    }
}
