package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.client.PrismInstance;
import com.furiusmax.prismengine.client.PrismLibrary;
import com.furiusmax.prismengine.client.anim.FirstPersonHand;
import com.furiusmax.prismengine.client.shader.ShaderOverlays;
import com.furiusmax.prismengine.core.PrismDefinition.Anchor;
import com.furiusmax.prismengine.core.PrismDefinition.AnchorType;
import com.furiusmax.prismengine.core.PrismDefinition.At;
import com.furiusmax.prismengine.core.PrismDefinition.Side;
import com.furiusmax.prismengine.core.anim.PrismAnimation;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The world of the editor viewports: a floor of real blocks and the chosen player, entity, block or item
 */
final class SceneRenderer {
    private static final int LIGHT = 0xF000F0, FLOOR = 6;
    /** Blocks standing around as {@code x, z, height}, something for lights and waves to fall on */
    private static final int[][] PILLARS = {{3, 2, 1}, {3, 3, 2}, {-4, 1, 1}, {-3, -4, 2}, {1, 5, 1}, {2, 5, 1}, {-2, 5, 3}};
    static final float EYE_HEIGHT = 1.62f;

    final PlayerPuppet puppet = new PlayerPuppet();
    private Entity entity;
    private ResourceLocation entityId;
    /** Why the subject cannot be shown, empty when it can */
    String problem = "";

    /**
     * What the player is doing
     *
     * @param animation pose, {@code null} to just raise the casting arm
     * @param time second within the animation
     * @param raise angle of that arm without an animation
     * @param left whether the casting hand is the left one
     */
    record Pose(PrismAnimation animation, float time, float raise, boolean left) {}

    static Pose pose(PrismInstance instance, float partial) {
        PrismAnimation animation = SceneSettings.animation == null
                ? null : PrismLibrary.INSTANCE.animation(SceneSettings.animation);
        float time = instance == null ? 0 : (float) instance.previewSeconds(partial);
        return new Pose(animation, time, instance == null ? 0 : instance.dummyArm(partial),
                instance != null && instance.leftHanded());
    }

    /** @return where effects of each kind start in this scene, for {@link PrismInstance#previewAnchor} */
    Vec3 anchor(At at, Anchor anchor, Pose pose) {
        boolean hand = anchor.type() == AnchorType.HAND && at == At.ANCHOR;
        return switch (SceneSettings.source) {
            case PLAYER -> {
                if (hand) {
                    puppet.pose(pose.animation(), pose.time(), pose.raise(), anchor.side() != Side.MAIN);
                    yield puppet.fist(anchor.side() != Side.MAIN);
                }
                yield new Vec3(0, height(anchor, at, 1), 0);
            }
            case ENTITY -> {
                double size = entity == null ? 1.8 : entity.getBbHeight();
                double side = anchor.side() == Side.MAIN ? -0.4 : 0.4;
                yield hand ? new Vec3(side, size * 0.6, 0.2) : new Vec3(0, height(anchor, at, size * 0.5), 0);
            }
            case BLOCK -> new Vec3(0, at == At.ANCHOR ? 1.02 : 0.5, 0);
            case ITEM -> new Vec3(0, 1.2, 0);
        };
    }

    private static double height(Anchor anchor, At at, double middle) {
        if (at == At.FEET) return 0.05;
        return at == At.ANCHOR && anchor.type() == AnchorType.WORLD ? 0 : middle;
    }

    /**
     * @param eye camera position
     * @param pose what the player does
     * @param firstPerson draws only what the player sees of themselves
     * @param camera rotation of the camera, used to place the hands in first person
     */
    void draw(Vec3 eye, Pose pose, boolean firstPerson, Quaternionf camera) {
        problem = "";
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        float fog = RenderSystem.getShaderFogStart();
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        Lighting.setupFor3DItems();

        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack stack = new PoseStack();
        stack.translate(-eye.x, -eye.y, -eye.z);
        floor(stack, buffers);
        buffers.endBatch();

        ResourceLocation shader = SceneSettings.shader;
        MultiBufferSource target = shader == null ? buffers : ShaderOverlays.preview(buffers, shader);
        boolean atlas = false;
        if (firstPerson) {
            firstPerson(eye, camera, pose, buffers);
        } else {
            switch (SceneSettings.source) {
                case PLAYER -> player(stack, target, pose);
                case ENTITY -> entity(stack, target);
                case BLOCK -> {
                    block(stack, target, state(SceneSettings.block), -0.5f, 0, -0.5f);
                    atlas = true;
                }
                case ITEM -> {
                    item(stack, target, SceneSettings.item);
                    atlas = true;
                }
            }
        }
        buffers.endBatch();
        if (shader != null) ShaderOverlays.previewFinish(target, atlas);

        RenderSystem.setShaderFogStart(fog);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }

    private static void floor(PoseStack stack, MultiBufferSource buffers) {
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState(), stone = Blocks.STONE_BRICKS.defaultBlockState();
        for (int x = -FLOOR; x <= FLOOR; x++) {
            for (int z = -FLOOR; z <= FLOOR; z++) block(stack, buffers, grass, x - 0.5f, -1, z - 0.5f);
        }
        for (int[] p : PILLARS) {
            for (int y = 0; y < p[2]; y++) block(stack, buffers, stone, p[0] - 0.5f, y, p[1] - 0.5f);
        }
    }

    private static void block(PoseStack stack, MultiBufferSource buffers, BlockState state, float x, float y, float z) {
        stack.pushPose();
        stack.translate(x, y, z);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, stack, buffers, LIGHT, OverlayTexture.NO_OVERLAY);
        stack.popPose();
    }

    private static BlockState state(ResourceLocation id) {
        return BuiltInRegistries.BLOCK.get(id).defaultBlockState();
    }

    private void player(PoseStack stack, MultiBufferSource buffers, Pose pose) {
        puppet.pose(pose.animation(), pose.time(), pose.raise(), pose.left());
        puppet.render(stack, buffers, new ItemStack(BuiltInRegistries.ITEM.get(SceneSettings.held)));
    }

    private static void item(PoseStack stack, MultiBufferSource buffers, ResourceLocation id) {
        ItemStack held = new ItemStack(BuiltInRegistries.ITEM.get(id));
        if (held.isEmpty()) return;
        stack.pushPose();
        stack.translate(0, 1.2, 0);
        stack.scale(1.2f, 1.2f, 1.2f);
        Minecraft.getInstance().getItemRenderer().renderStatic(held, ItemDisplayContext.FIXED, LIGHT,
                OverlayTexture.NO_OVERLAY, stack, buffers, null, 0);
        stack.popPose();
    }

    /** Entities can only be created inside a world */
    private void entity(PoseStack stack, MultiBufferSource buffers) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            problem = "Entities can only be shown inside a world";
            return;
        }
        try {
            if (entity == null || entity.level() != mc.level || !SceneSettings.entity.equals(entityId)) {
                entityId = SceneSettings.entity;
                entity = BuiltInRegistries.ENTITY_TYPE.get(entityId).create(mc.level);
                if (entity instanceof LivingEntity living) {
                    living.yBodyRot = living.yBodyRotO = living.yHeadRot = living.yHeadRotO = 0;
                }
            }
            if (entity == null) {
                problem = "That entity cannot be shown";
                return;
            }
            EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
            dispatcher.setRenderShadow(false);
            dispatcher.render(entity, stack.last().pose().m30(), stack.last().pose().m31(), stack.last().pose().m32(),
                    0, 1, new PoseStack(), buffers, LIGHT);
            dispatcher.setRenderShadow(true);
        } catch (RuntimeException e) {
            // Some entities expect more of a world than the editor gives them
            problem = "That entity cannot be shown: " + e.getMessage();
            mc.getEntityRenderDispatcher().setRenderShadow(true);
        }
    }

    /** The weapon where vanilla holds it and the free hand where the animation puts it */
    private void firstPerson(Vec3 eye, Quaternionf camera, Pose pose, MultiBufferSource buffers) {
        PoseStack view = new PoseStack();
        view.mulPose(camera);
        ItemStack held = new ItemStack(BuiltInRegistries.ITEM.get(SceneSettings.held));
        if (!held.isEmpty()) {
            view.pushPose();
            view.translate(0.56f, -0.52f, -0.72f);
            Minecraft.getInstance().getItemRenderer().renderStatic(held, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                    LIGHT, OverlayTexture.NO_OVERLAY, view, buffers, null, 0);
            view.popPose();
        }
        float[] position = new float[3], rotation = new float[3];
        if (!handPose(pose.animation(), pose.time(), position, rotation)) return;
        view.pushPose();
        FirstPersonHand.pose(view, position, rotation, true);
        puppet.pose(null, 0, 0, false);
        var arm = puppet.model().leftArm;
        var sleeve = puppet.model().leftSleeve;
        arm.setPos(0, 0, 0);
        sleeve.setPos(0, 0, 0);
        var out = buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityTranslucent(PlayerPuppet.skin()));
        arm.render(view, out, LIGHT, OverlayTexture.NO_OVERLAY);
        sleeve.render(view, out, LIGHT, OverlayTexture.NO_OVERLAY);
        view.popPose();
    }

    /** @return the fist of the first person hand in camera space, {@code false} if the animation has none */
    static boolean handPose(PrismAnimation animation, float seconds, float[] position, float[] rotation) {
        if (animation == null || animation.offHand() == null) return false;
        float time = animation.cycle(seconds);
        if (!animation.offHand().sample(PrismAnimation.Channel.POSITION, time, position)) return false;
        if (!animation.offHand().sample(PrismAnimation.Channel.ROTATION, time, rotation)) {
            rotation[0] = rotation[1] = rotation[2] = 0;
        }
        position[1] -= (1 - animation.weight(seconds, -1)) * 0.5f;
        return true;
    }

    /**
     * Anchor of hand effects in first person: the fist of the free hand or the weapon, in world space
     */
    Vec3 firstPersonAnchor(At at, Anchor anchor, Pose pose, Quaternionf camera) {
        if (anchor.type() != AnchorType.HAND || at != At.ANCHOR) return new Vec3(0, height(anchor, at, 1), 0);
        float[] position = new float[3], rotation = new float[3];
        Vector3f p;
        if (anchor.side() != Side.MAIN && handPose(pose.animation(), pose.time(), position, rotation)) {
            p = new Vector3f(position[0], position[1], position[2]);
        } else {
            p = new Vector3f(anchor.side() == Side.MAIN ? 0.4f : -0.4f, -0.3f, -0.8f);
        }
        camera.transform(p);
        return new Vec3(p.x, p.y + EYE_HEIGHT, p.z);
    }
}
