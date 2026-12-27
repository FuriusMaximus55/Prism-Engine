package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.client.PrismInstance;
import com.furiusmax.prismengine.client.PrismManager;
import com.furiusmax.prismengine.client.shader.ScreenEffects;
import com.furiusmax.prismengine.client.shader.ShaderPrograms;
import com.furiusmax.prismengine.core.PrismParser;
import com.furiusmax.prismengine.core.shader.GlslCompiler;
import com.furiusmax.prismengine.core.shader.ShaderGraph;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * Live images of a graph: the thumbnail of every node, the result, and the material on a real effect
 */
final class ShaderPreview {
    /** Id under which the effect previews see the graph being edited */
    static final String EDITING = "prismengine:__editing";

    enum Mode {
        FLAT, PARTICLES, RING, SPHERE, BEAM, BLOCK, ITEM, ENTITY, PLAYER;

        /** @return the subject of the scene the material is put on, {@code null} if it goes on an effect */
        SceneSettings.Source subject() {
            return switch (this) {
                case BLOCK -> SceneSettings.Source.BLOCK;
                case ITEM -> SceneSettings.Source.ITEM;
                case ENTITY -> SceneSettings.Source.ENTITY;
                case PLAYER -> SceneSettings.Source.PLAYER;
                default -> null;
            };
        }
    }

    private final Map<String, TextureTarget> targets = new HashMap<>();
    private final PreviewViewport viewport = new PreviewViewport();
    private TextureTarget scene, game;
    private PrismInstance effect;
    private Mode effectMode;
    int tint = 0x46C8FF;

    /** Takes the image the graph reads as the player view, before the editor draws over it */
    void captureGame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) game = ScreenEffects.capture(mc.getMainRenderTarget(), game);
    }

    /** @return the image view nodes read, a drawn landscape outside of a world */
    private int sceneTexture() {
        if (Minecraft.getInstance().level != null && game != null) return game.getColorTextureId();
        if (scene == null) {
            scene = new TextureTarget(480, 270, false, Minecraft.ON_OSX);
            var ready = ShaderPrograms.link(new GlslCompiler.Program(LANDSCAPE, new float[4], List.of(), false, null, List.of()),
                    ShaderPrograms.Stage.SCREEN);
            if (ready != null) {
                scene.bindWrite(true);
                ShaderPrograms.fullscreen(ready, 0, 0xFFFFFF);
                Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
            }
        }
        return scene.getColorTextureId();
    }

    /** Draws one node, or the result when {@code node} is its id, into the given area of the editor */
    void node(GuiGraphics g, ShaderGraph graph, String node, int x, int y, int width, int height, int pixelWidth,
              int pixelHeight) {
        GlslCompiler.Program program;
        try {
            program = GlslCompiler.compile(graph, node);
        } catch (IllegalArgumentException e) {
            return;
        }
        var ready = ShaderPrograms.link(program, ShaderPrograms.Stage.SCREEN);
        if (ready == null) {
            g.fill(x, y, x + width, y + height, 0xFF602020);
            return;
        }
        g.flush();
        // The large preview and the thumbnail of the result are separate buffers
        String key = width > 150 ? node + "!large" : node;
        TextureTarget target = targets.get(key);
        if (target == null || target.width != pixelWidth || target.height != pixelHeight) {
            if (target != null) target.destroyBuffers();
            target = new TextureTarget(pixelWidth, pixelHeight, false, Minecraft.ON_OSX);
            targets.put(key, target);
        }
        int source = sceneTexture();
        target.bindWrite(true);
        ShaderPrograms.fullscreen(ready, source, tint);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        blit(g, target.getColorTextureId(), x, y, width, height);
    }

    private static void blit(GuiGraphics g, int texture, int x, int y, int width, int height) {
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, texture);
        Matrix4f pose = g.pose().last().pose();
        BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad.addVertex(pose, x, y + height, 0).setUv(0, 0);
        quad.addVertex(pose, x + width, y + height, 0).setUv(1, 0);
        quad.addVertex(pose, x + width, y, 0).setUv(1, 1);
        quad.addVertex(pose, x, y, 0).setUv(0, 1);
        BufferUploader.drawWithShader(quad.buildOrThrow());
        RenderSystem.enableDepthTest();
    }

    /** Draws the material on an effect like the ones it will be used on, or on a real block, item or entity */
    void effect(GuiGraphics g, Mode mode, int x, int y, int width, int height, double pixelsPerUnit) {
        if (effectMode != mode) {
            effectMode = mode;
            effect = null;
            viewport.reset();
            SceneSettings.Source subject = mode.subject();
            if (subject != null) {
                viewport.look(0, subject == SceneSettings.Source.BLOCK ? 0.5f : subject == SceneSettings.Source.ITEM ? 1.2f : 1, 0);
                viewport.distance(subject == SceneSettings.Source.BLOCK || subject == SceneSettings.Source.ITEM ? 2.6f : 3.8f);
            } else {
                viewport.distance(mode == Mode.BEAM ? 4.5f : 3.5f);
            }
        }
        // The scene settings are shared with the other editors, borrowed for this draw only
        boolean visible = SceneSettings.visible;
        SceneSettings.Source source = SceneSettings.source;
        ResourceLocation shader = SceneSettings.shader;
        SceneSettings.visible = mode.subject() != null;
        if (mode.subject() != null) {
            SceneSettings.source = mode.subject();
            SceneSettings.shader = ResourceLocation.parse(EDITING);
            viewport.render(g, List.of(), new SceneRenderer.Pose(null, 0, 0, false), 1, x, y, width, height, pixelsPerUnit);
        } else {
            if (effect == null) {
                effect = PrismInstance.preview(PrismParser.parse(definition(mode)), false, 0);
                for (int i = 0; i < 30; i++) effect.tick(PrismManager.MAX_SPRITES);
            }
            viewport.render(g, effect, 1, x, y, width, height, pixelsPerUnit);
        }
        SceneSettings.visible = visible;
        SceneSettings.source = source;
        SceneSettings.shader = shader;
    }

    void orbit(double dx, double dy) {
        viewport.orbit(dx, dy);
    }

    void zoom(double amount) {
        viewport.zoom(amount);
    }

    void tick() {
        if (effect != null) effect.tick(PrismManager.MAX_SPRITES);
    }

    /** The layer color changed, effects have to be rebuilt */
    void tint(int color) {
        tint = color;
        effect = null;
    }

    private String definition(Mode mode) {
        String color = String.format("\"color\":[\"#%06X\"]", tint);
        String layer = switch (mode) {
            case RING -> "\"type\":\"mesh\",\"shape\":\"ring\",\"radius\":[1.2,1.2],\"width\":[0.6,0.6],\"spin\":40,\"tile\":4";
            case SPHERE -> "\"type\":\"mesh\",\"shape\":\"sphere\",\"radius\":[1,1],\"spin\":30,\"tile\":2";
            case BEAM -> "\"type\":\"beam\",\"to\":[0,2,0],\"width\":[0.6,0.6],\"jitter\":0.1";
            default -> "\"type\":\"sprites\",\"rate\":14,\"life\":1.4,\"velocity\":[0,0.7,0],\"velocityRandom\":0.4,"
                    + "\"spread\":0.25,\"size\":[0.9,0.3]";
        };
        return "{\"format\":1,\"duration\":30,\"loop\":true,\"anchor\":{\"type\":\"world\"},\"layers\":[{" + layer
                + "," + color + ",\"glow\":0.5,\"shader\":\"" + EDITING + "\"}]}";
    }

    void close() {
        targets.values().forEach(TextureTarget::destroyBuffers);
        targets.clear();
        if (scene != null) scene.destroyBuffers();
        if (game != null) game.destroyBuffers();
        scene = game = null;
        viewport.close();
    }

    private static final String LANDSCAPE = """
            #version 150

            in vec2 texCoord0;
            out vec4 fragColor;

            float box(vec2 p, vec2 from, vec2 to) {
                return step(from.x, p.x) * step(p.x, to.x) * step(from.y, p.y) * step(p.y, to.y);
            }

            void main() {
                vec2 p = texCoord0;
                vec3 c = mix(vec3(0.35, 0.55, 0.92), vec3(0.72, 0.84, 1.0), p.y);
                c = mix(c, vec3(1.0, 0.93, 0.65), step(length((p - vec2(0.8, 0.18)) * vec2(1.78, 1.0)), 0.07));
                c = mix(c, vec3(0.33, 0.56, 0.24), step(0.63, p.y));
                for (int i = 0; i < 3; i++) {
                    float x = 0.14 + 0.29 * float(i), top = 0.42 - 0.07 * mod(float(i), 2.0);
                    c = mix(c, vec3(0.45, 0.32, 0.2), box(p, vec2(x, top), vec2(x + 0.05, 0.7)));
                    c = mix(c, vec3(0.2, 0.42, 0.16), box(p, vec2(x - 0.05, top - 0.14), vec2(x + 0.1, top + 0.05)));
                }
                fragColor = vec4(c, 1.0);
            }
            """;
}
