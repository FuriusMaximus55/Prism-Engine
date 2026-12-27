package com.furiusmax.prismengine.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/**
 * Makes plants and leaves look set alight and charred for a while. The model of the block is drawn a second time
 * over itself, first darkened and then with a flickering glow, so it follows the exact shape of the texture. The
 * block is never changed and goes back to normal.
 */
public final class BurntBlocks {
    private static final int LIMIT = 160;

    private static final class Burnt {
        final BlockState state;
        final float life;
        int ticks;

        Burnt(BlockState state, float life) {
            this.state = state;
            this.life = life;
        }
    }

    private static final Map<BlockPos, Burnt> BLOCKS = new LinkedHashMap<>();
    private static final List<BakedQuad> QUADS = new ArrayList<>();

    private BurntBlocks() {
    }

    /** @param seconds how long the block stays marked */
    static void add(BlockPos pos, BlockState state, float seconds) {
        if (BLOCKS.size() >= LIMIT && !BLOCKS.containsKey(pos)) BLOCKS.remove(BLOCKS.keySet().iterator().next());
        BLOCKS.put(pos.immutable(), new Burnt(state, seconds));
    }

    static void clear() {
        BLOCKS.clear();
    }

    static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        for (Iterator<Map.Entry<BlockPos, Burnt>> it = BLOCKS.entrySet().iterator(); it.hasNext(); ) {
            var entry = it.next();
            Burnt burnt = entry.getValue();
            // A block broken or replaced takes its burns with it
            if (++burnt.ticks > burnt.life * 20 || level == null
                    || level.getBlockState(entry.getKey()) != burnt.state) {
                it.remove();
            }
        }
    }

    public static void render(RenderLevelStageEvent event) {
        boolean last = PrismRenderer.drawsLast();
        var stage = last ? RenderLevelStageEvent.Stage.AFTER_LEVEL : RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        ClientLevel level = Minecraft.getInstance().level;
        if (event.getStage() != stage || BLOCKS.isEmpty() || level == null) return;
        Vec3 eye = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Matrix4fStack modelView = null;
        if (last) {
            // The camera matrix has been popped by the time the level finishes
            modelView = RenderSystem.getModelViewStack();
            modelView.pushMatrix();
            modelView.mul(event.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
        }
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enablePolygonOffset();
        RenderSystem.polygonOffset(-1, -10);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
        RenderSystem.setShaderColor(1, 1, 1, 1);

        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        draw(level, eye, partial, false);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        draw(level, eye, partial, true);

        RenderSystem.polygonOffset(0, 0);
        RenderSystem.disablePolygonOffset();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        if (modelView != null) {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void draw(ClientLevel level, Vec3 eye, float partial, boolean glow) {
        BufferBuilder builder = Tesselator.getInstance()
                .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (var entry : BLOCKS.entrySet()) {
            BlockPos pos = entry.getKey();
            Burnt burnt = entry.getValue();
            float time = (burnt.ticks + partial) / 20f;
            // Chars over the first second and recovers over the last two
            float amount = glow ? ramp(time / 0.25f) * ramp((Math.min(4.5f, burnt.life) - time) / 2)
                    : ramp(time / 1.2f) * ramp((burnt.life - time) / 2);
            if (amount <= 0.02f) continue;
            model(level, pos, burnt.state);
            Vec3 offset = burnt.state.getOffset(level, pos);
            float x = (float) (pos.getX() + offset.x - eye.x);
            float y = (float) (pos.getY() + offset.y - eye.y);
            float z = (float) (pos.getZ() + offset.z - eye.z);
            float seed = (pos.getX() * 31 + pos.getZ() * 17 + pos.getY()) % 64;
            for (BakedQuad quad : QUADS) {
                int[] data = quad.getVertices();
                int stride = data.length / 4;
                for (int i = 0; i < 4; i++) {
                    int at = i * stride;
                    float px = Float.intBitsToFloat(data[at]);
                    float py = Float.intBitsToFloat(data[at + 1]);
                    float pz = Float.intBitsToFloat(data[at + 2]);
                    var vertex = builder.addVertex(x + px, y + py, z + pz)
                            .setUv(Float.intBitsToFloat(data[at + 4]), Float.intBitsToFloat(data[at + 5]));
                    if (glow) {
                        float flicker = 0.65f + 0.35f
                                * (float) Math.sin(time * 11 + seed + px * 7 + py * 9 + pz * 5);
                        // Hotter near the ground, where the fire took hold
                        float alpha = amount * flicker * (1 - 0.55f * Math.min(1, py));
                        vertex.setColor(1f, 0.42f + 0.25f * flicker, 0.08f, Math.max(0, alpha));
                    } else {
                        vertex.setColor(0.09f, 0.055f, 0.035f, 0.92f * amount);
                    }
                }
            }
        }
        MeshData mesh = builder.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    /** Leaves the faces of the block that can be seen in {@link #QUADS} */
    private static void model(ClientLevel level, BlockPos pos, BlockState state) {
        QUADS.clear();
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        long seed = state.getSeed(pos);
        RandomSource random = RandomSource.create(seed);
        for (Direction side : Direction.values()) {
            if (!Block.shouldRenderFace(state, level, pos, side, pos.relative(side))) continue;
            random.setSeed(seed);
            QUADS.addAll(model.getQuads(state, side, random, ModelData.EMPTY, null));
        }
        random.setSeed(seed);
        QUADS.addAll(model.getQuads(state, null, random, ModelData.EMPTY, null));
    }

    private static float ramp(float value) {
        return Math.max(0, Math.min(1, value));
    }
}
