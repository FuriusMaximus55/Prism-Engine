package com.furiusmax.prismengine.client.anim;

import net.minecraft.world.entity.HumanoidArm;
import com.furiusmax.prismengine.network.PrismPayloads;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;

/**
 * Entry point of the player animations. Together with {@link PrismPlayerAnimation} it is the only code
 * touching the animation library, so another library only needs these two classes replaced
 */
public final class PlayerAnimations {
    private static final ResourceLocation LAYER = ResourceLocation.fromNamespaceAndPath("prismengine", "ability");
    /** Above combat mods: casting an ability wins over a swing of the weapon */
    private static final int PRIORITY = 3000;

    private PlayerAnimations() {}

    /** Gives every player created from now on a layer for these animations */
    public static void register() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, PRIORITY, PrismPlayerAnimation::new);
    }

    /** Used by the network */
    public static void receive(PrismPayloads.Anim message) {
        var level = Minecraft.getInstance().level;
        if (level == null || !(level.getEntity(message.entity()) instanceof AbstractClientPlayer player)) return;
        PrismPlayerAnimation layer = layer(player);
        if (layer == null) return;
        if (message.animation().isEmpty()) layer.stop();
        else layer.play(ResourceLocation.tryParse(message.animation()));
    }

    /**
     * @return whether the arms of this player are currently drawn from the player model in first person
     * by another mod
     */
    public static boolean drawsFirstPerson(AbstractClientPlayer player, HumanoidArm arm) {
        PrismPlayerAnimation layer = layer(player);
        // The casting hand stays in front of the camera even then
        if (layer != null && layer.castingHand() && arm != player.getMainArm()) return false;
        return PlayerAnimationAccess.getPlayerAnimLayer(player).getFirstPersonMode(0) == FirstPersonMode.THIRD_PERSON_MODEL;
    }

    /** @see PrismPlayerAnimation#offHand */
    static boolean offHand(AbstractClientPlayer player, float partialTick, float[] position, float[] rotation) {
        PrismPlayerAnimation layer = layer(player);
        return layer != null && layer.offHand(partialTick, position, rotation);
    }

    private static PrismPlayerAnimation layer(AbstractClientPlayer player) {
        return PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER) instanceof PrismPlayerAnimation layer
                ? layer : null;
    }
}
