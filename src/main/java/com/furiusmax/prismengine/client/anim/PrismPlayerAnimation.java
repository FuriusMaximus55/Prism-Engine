package com.furiusmax.prismengine.client.anim;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import com.furiusmax.prismengine.client.PrismLibrary;
import com.furiusmax.prismengine.core.anim.PrismAnimation;
import com.furiusmax.prismengine.core.anim.PrismAnimation.Channel;
import com.furiusmax.prismengine.core.anim.PrismAnimation.Part;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/**
 * The animation layer of one player, evaluating a {@code .prismanim} file
 */
final class PrismPlayerAnimation implements IAnimation {
    private static final float RAD = Mth.DEG_TO_RAD;

    private final AbstractClientPlayer player;
    private PrismAnimation animation;
    private int age;
    private float partial;
    /** Second at which it was told to stop, negative while playing */
    private float stopped = -1;
    private final float[] sample = new float[3];
    private boolean asking;

    PrismPlayerAnimation(AbstractClientPlayer player) {
        this.player = player;
    }

    void play(ResourceLocation id) {
        animation = id == null ? null : PrismLibrary.INSTANCE.animation(id);
        age = 0;
        partial = 0;
        stopped = -1;
    }

    void stop() {
        if (animation != null && stopped < 0) stopped = age / 20f;
    }

    @Override
    public void tick() {
        age++;
    }

    @Override
    public boolean isActive() {
        return animation != null && !animation.finished(age / 20f, stopped);
    }

    @Override
    public void setupAnim(float tickDelta) {
        partial = tickDelta;
    }

    @Override
    public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
        // In first person the arms belong to whoever else is animating them
        if (FirstPersonMode.isFirstPersonPass()) return value0;
        if (animation == null || type != TransformType.ROTATION && type != TransformType.POSITION) return value0;
        Part part = Part.byKey(modelName);
        if (part == null) return value0;
        // Files are written for right handed players
        boolean mirror = player.getMainArm() == HumanoidArm.LEFT;
        PrismAnimation.Track track = animation.parts().get(mirror ? part.mirrored() : part);
        if (track == null) return value0;

        float time = (age + tickDelta) / 20f;
        float weight = animation.weight(time, stopped);
        boolean rotation = type == TransformType.ROTATION;
        if (!track.sample(rotation ? Channel.ROTATION : Channel.POSITION, animation.cycle(time), sample)) return value0;
        float x = value0.getX(), y = value0.getY(), z = value0.getZ();
        if (!rotation) {
            // The whole body is moved in blocks, the parts in pixels with the vertical axis pointing down
            float unit = part == Part.BODY ? 1 / 16f : 1;
            float up = part == Part.BODY ? 1 : -1;
            return new Vec3f(x + (mirror ? -sample[0] : sample[0]) * unit * weight,
                    y + sample[1] * up * unit * weight, z + sample[2] * unit * weight);
        }
        float tx = sample[0] * RAD, ty = sample[1] * RAD, tz = sample[2] * RAD;
        if (mirror) {
            ty = -ty;
            tz = -tz;
        }
        if (track.aim()) {
            // Added to the pose, so an arm held forward points where the player looks
            tx += Mth.lerp(tickDelta, player.xRotO, player.getXRot()) * RAD;
            ty += Mth.wrapDegrees(Mth.lerp(tickDelta, player.yHeadRotO, player.yHeadRot)
                    - Mth.lerp(tickDelta, player.yBodyRotO, player.yBodyRot)) * RAD;
        }
        return new Vec3f(Mth.lerp(weight, x, tx), Mth.lerp(weight, y, ty), Mth.lerp(weight, z, tz));
    }

    /**
     * @param position receives the fist in camera space, mirrored for left handed players
     * @param rotation receives pitch, yaw and roll of the arm
     * @return {@code false} if the animation does not move the free hand in first person
     */
    boolean offHand(float partialTick, float[] position, float[] rotation) {
        if (!isActive() || animation.offHand() == null) return false;
        float time = (age + partialTick) / 20f;
        float at = animation.cycle(time);
        if (!animation.offHand().sample(Channel.POSITION, at, position)) return false;
        if (!animation.offHand().sample(Channel.ROTATION, at, rotation)) rotation[0] = rotation[1] = rotation[2] = 0;
        // Comes in and leaves through the bottom of the screen
        position[1] -= (1 - animation.weight(time, stopped)) * 0.5f;
        if (player.getMainArm() == HumanoidArm.LEFT) {
            position[0] = -position[0];
            rotation[1] = -rotation[1];
            rotation[2] = -rotation[2];
        }
        return true;
    }

    /** @return whether the free hand is being drawn by {@link FirstPersonHand} */
    boolean castingHand() {
        return isActive() && animation.offHand() != null;
    }

    /**
     * Transparent on its own, vanilla keeps drawing the weapon. While another mod draws the arms from the
     * player model, such as during an attack, this joins it so that only the free arm can be hidden
     */
    @Override
    public FirstPersonMode getFirstPersonMode(float tickDelta) {
        // Asking the stack comes back here
        if (asking || !castingHand()) return FirstPersonMode.NONE;
        asking = true;
        try {
            FirstPersonMode others = PlayerAnimationAccess.getPlayerAnimLayer(player).getFirstPersonMode(tickDelta);
            return others == FirstPersonMode.THIRD_PERSON_MODEL ? others : FirstPersonMode.NONE;
        } finally {
            asking = false;
        }
    }

    @Override
    public FirstPersonConfiguration getFirstPersonConfiguration(float tickDelta) {
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        return new FirstPersonConfiguration(right, !right, right, !right);
    }
}
