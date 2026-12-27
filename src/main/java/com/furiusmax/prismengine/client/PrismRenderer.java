package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.client.editor.PrismScreenBase;
import com.furiusmax.prismengine.client.shader.IrisCompat;
import com.furiusmax.prismengine.client.shader.ShaderOverlays;
import com.furiusmax.prismengine.client.shader.ShaderPrograms;
import com.furiusmax.prismengine.client.shader.UserTextures;
import com.furiusmax.prismengine.client.shader.WorldCapture;
import com.furiusmax.prismengine.client.PrismProfiler.Stage;
import com.furiusmax.prismengine.core.PrismDefinition.GlowRadius;
import com.furiusmax.prismengine.core.SpritePool;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;

/**
 * Draws every effect with one call per material, then redraws only the glowing layers for bloom
 */
public final class PrismRenderer {
    private static final double MAX_DISTANCE_SQR = 128 * 128;
    private static final Set<BatchKey> KEYS = new LinkedHashSet<>();
    private static final List<Batch> BATCHES = new ArrayList<>();
    private static int used;
    /** Copy of the world depth while soft particles are drawn, {@code 0} otherwise */
    private static int softDepth;
    /** Cuts afterimages out with the texture of their model while keeping the color of the effect */
    public static ShaderInstance ghostShader;
    /** Material of domain layers: sky from inside, cracked shell from outside */
    public static ShaderInstance domeShader;
    /** Material of marks with depth: a hole that seems to go into the ground */
    public static ShaderInstance depthShader;
    private static final String DOME = "prism:dome", BLOCKS = "prism:blocks", DEPTH = "prism:depth|";
    private static final List<PrismInstance> VISIBLE = new ArrayList<>();
    private static final PrismGeometry GEOMETRY = new PrismGeometry();
    private static final InstanceData DATA = new InstanceData();

    /** Layers sharing a key are drawn together, {@code radius} being {@code null} without bloom */
    private record BatchKey(String material, GlowRadius radius, float glow, PrismInstancer.Kind kind,
                            String model, int columns, int rows, boolean solid, float soft,
                            boolean dark) {}

    /** GPU buffers reused across frames, only the one matching the kind of the key is used */
    private static final class Batch {
        private VertexBuffer quads;
        private PrismInstancer.Buffer instanced;
        private BatchKey key;
    }

    /**
     * Vanilla draws its clouds and weather after the particles, so the fog and the effects wait for them, or clouds
     * behind a volume would be painted over it.
     *
     * @return whether they have to be drawn over the finished level: a shaderpack allows nothing else, and with
     * fabulous graphics the clouds only reach the screen then
     */
    static boolean drawsLast() {
        return IrisCompat.shaderPack() || Minecraft.useShaderTransparency();
    }

    /**
     * Draws the ground marks on their own, before the fog, so fog lying over a mark hides it like any other part of
     * the ground
     */
    public static void renderMarks(RenderLevelStageEvent event) {
        if (Minecraft.getInstance().screen instanceof PrismScreenBase) return;
        boolean last = drawsLast();
        // Well before the fog, which waits for the clouds of the game
        var stage = last ? RenderLevelStageEvent.Stage.AFTER_LEVEL : RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        if (event.getStage() != stage) return;
        Vec3 eye = event.getCamera().getPosition();
        collect(event, eye);
        if (VISIBLE.isEmpty()) return;
        PrismBloom.worldDepth = 0;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Matrix4fStack modelView = last ? push(event.getModelViewMatrix()) : null;
        PrismGeometry.camera(event.getCamera().rotation());
        FogRenderer.survey(PrismManager.ACTIVE, eye, partial);
        build(partial, eye, false, Pass.MARKS);
        drawColor(false);
        // Their glow goes under the fog too
        if (used > 0 && PrismBloom.enabled()) bloom(Minecraft.getInstance().getMainRenderTarget(), false);
        used = 0;
        if (modelView != null) pop(modelView);
    }

    private static void collect(RenderLevelStageEvent event, Vec3 eye) {
        VISIBLE.clear();
        for (PrismInstance i : PrismManager.ACTIVE) {
            if (i.definition != null && i.bounds.distanceToSqr(eye) < MAX_DISTANCE_SQR
                    && event.getFrustum().isVisible(i.bounds)) VISIBLE.add(i);
        }
    }

    public static void renderWorld(RenderLevelStageEvent event) {
        // The editor owns the buffers while it is open
        if (Minecraft.getInstance().screen instanceof PrismScreenBase) return;
        boolean pack = IrisCompat.shaderPack();
        boolean last = drawsLast();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER && !last) {
            renderColor(event);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            if (last) {
                // Drawn over the finished image
                Matrix4fStack modelView = push(event.getModelViewMatrix());
                if (pack) ShaderOverlays.packFinished(event.getCamera().getPosition());
                renderColor(event);
                pop(modelView);
            }
            if (PrismBloom.enabled() && used > 0) {
                // The camera matrix has been popped by the time the level finishes
                Matrix4fStack modelView = push(event.getModelViewMatrix());
                bloom(Minecraft.getInstance().getMainRenderTarget(), false);
                pop(modelView);
            }
            used = 0;
            // The shaderpack draws the hand on its own, so vanilla never reaches the usual hook
            if (pack) drawHand();
        }
    }

    private static void renderColor(RenderLevelStageEvent event) {
        used = 0;
        PrismBloom.worldDepth = 0;
        Camera camera = event.getCamera();
        Vec3 eye = camera.getPosition();
        collect(event, eye);
        if (VISIBLE.isEmpty()) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PrismGeometry.camera(camera.rotation());
        for (PrismInstance i : VISIBLE) i.sampleTrails(false, partial);

        PrismProfiler.push(Stage.BUILD);
        build(partial, eye, false, Pass.EFFECTS);
        PrismProfiler.pop();
        softDepth = 0;
        for (int i = 0; i < used; i++) {
            if (BATCHES.get(i).key.soft() <= 0) continue;
            // The depth cannot be read while it is being tested against, so soft particles sample a copy
            WorldCapture.capture(event.getProjectionMatrix(), event.getModelViewMatrix(), eye);
            softDepth = WorldCapture.texture();
            break;
        }
        PrismProfiler.push(Stage.COLOR);
        drawColor(false);
        softDepth = 0;
        occlude(event, eye);
        PrismProfiler.pop();
    }

    /** Invoked after the hand has been drawn, so first person effects render over the arm */
    public static void renderHand() {
        if (!IrisCompat.shaderPack()) drawHand();
    }

    private static void drawHand() {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.options.getCameraType().isFirstPerson() || mc.screen instanceof PrismScreenBase) return;
        VISIBLE.clear();
        for (PrismInstance i : PrismManager.ACTIVE) {
            if (i.definition != null && i.firstPerson) VISIBLE.add(i);
        }
        if (VISIBLE.isEmpty()) return;
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        PrismGeometry.camera(null);
        for (PrismInstance i : VISIBLE) i.sampleTrails(true, partial);

        // With a shaderpack this runs outside the hand pass, where the world projection is still set
        Matrix4f projection = IrisCompat.shaderPack() ? HandTracker.projection() : null;
        if (projection != null) {
            RenderSystem.backupProjectionMatrix();
            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        }
        Matrix4fStack modelView = push(new Matrix4f());
        PrismProfiler.push(Stage.BUILD);
        build(partial, Vec3.ZERO, true, Pass.ALL);
        PrismProfiler.pop();
        PrismProfiler.push(Stage.COLOR);
        drawColor(true);
        PrismProfiler.pop();
        if (PrismBloom.enabled()) bloom(mc.getMainRenderTarget(), true);
        used = 0;
        pop(modelView);
        if (projection != null) RenderSystem.restoreProjectionMatrix();
    }

    private static long previewNanos;
    private static int previewDraws;

    /** @return milliseconds the processor spent on the last editor preview, smoothed */
    public static float previewMillis() {
        return previewNanos / 1e6f;
    }

    /** @return draw calls of the last editor preview */
    public static int previewDraws() {
        return previewDraws;
    }

    /** Draws an editor preview into the bound target, with the camera matrices already set */
    public static void renderPreview(List<PrismInstance> instances, Quaternionf camera, Vec3 eye, float partial,
                              RenderTarget target, boolean occlude) {
        VISIBLE.clear();
        for (PrismInstance instance : instances) if (instance.definition != null) VISIBLE.add(instance);
        if (VISIBLE.isEmpty()) return;
        PrismGeometry.camera(camera);
        long begin = System.nanoTime();
        build(partial, eye, false, Pass.ALL);
        drawColor(!occlude);
        if (PrismBloom.enabled()) bloom(target, !occlude);
        previewNanos += (System.nanoTime() - begin - previewNanos) / 10;
        previewDraws = used;
        used = 0;
    }

    /** Which layers a frame is built from */
    private enum Pass { ALL, MARKS, EFFECTS }

    private static Pass building = Pass.ALL;

    private static boolean in(SpritePool pool) {
        return building == Pass.ALL || (pool.layer.type() == PrismDefinition.Type.MARK) == (building == Pass.MARKS);
    }

    /** Generates the geometry of the frame once, color and bloom passes both draw from it */
    private static void build(float partial, Vec3 eye, boolean viewSpace, Pass pass) {
        KEYS.clear();
        for (PrismInstance i : VISIBLE)
            for (int layer = 0; layer < i.pools.length; layer++) {
                SpritePool pool = i.pools[layer];
                // Scan waves are drawn by their own pass
                if (pool.viewSpace != viewSpace || !pool.layer.type().drawn() || !in(pool)) continue;
                if (skinned(pool)) {
                    Summoned cast = i.summoned[layer];
                    if (cast != null && cast.shatter != null) {
                        for (String texture : cast.shatter.textures()) KEYS.add(withMaterial(key(pool), "%" + texture));
                    }
                    continue;
                }
                if (!silhouette(pool)) {
                    KEYS.add(key(pool));
                    continue;
                }
                // One batch per texture of the recorded models
                for (Ghosts.Image image : i.ghosts[layer].list) {
                    for (String texture : image.textures()) KEYS.add(withMaterial(key(pool), "#" + texture));
                }
            }

        used = 0;
        for (BatchKey key : KEYS) {
            if (used == BATCHES.size()) BATCHES.add(new Batch());
            Batch batch = BATCHES.get(used);
            batch.key = key;
            if (key.kind() == null ? buildQuads(batch, partial, eye, viewSpace)
                    : buildInstances(batch, partial, eye, viewSpace)) used++;
        }
    }

    /** Trails and beams have a unique shape each, so they are still built on the CPU */
    private static boolean buildQuads(Batch batch, float partial, Vec3 eye, boolean viewSpace) {
        BufferBuilder builder = Tesselator.getInstance()
                .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        GEOMETRY.begin(builder);
        append(batch.key, partial, eye, viewSpace);
        MeshData mesh = builder.build();
        if (mesh == null) return false;
        if (batch.quads == null) batch.quads = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        batch.quads.bind();
        batch.quads.upload(mesh);
        VertexBuffer.unbind();
        return true;
    }

    private static boolean buildInstances(Batch batch, float partial, Vec3 eye, boolean viewSpace) {
        DATA.clear();
        GEOMETRY.begin(DATA);
        append(batch.key, partial, eye, viewSpace);
        if (DATA.count() == 0) return false;
        if (batch.instanced == null) batch.instanced = new PrismInstancer.Buffer();
        BatchKey key = batch.key;
        PrismInstancer.upload(batch.instanced, key.kind(), DATA,
                key.model() == null ? null : ModelLibrary.get(key.model()), key.columns(), key.rows(), key.solid());
        return true;
    }

    private static void append(BatchKey key, float partial, Vec3 eye, boolean viewSpace) {
        for (PrismInstance instance : VISIBLE) {
            for (int i = 0; i < instance.pools.length; i++) {
                SpritePool pool = instance.pools[i];
                if (pool.viewSpace != viewSpace || !pool.layer.type().drawn() || !in(pool)) continue;
                boolean matches = skinned(pool)
                        ? key.material().startsWith("%") && instance.summoned[i] != null
                                && instance.summoned[i].shatter.textures().contains(key.material().substring(1))
                                && withMaterial(key(pool), key.material()).equals(key)
                        : silhouette(pool)
                        ? key.material().startsWith("#") && withMaterial(key(pool), key.material()).equals(key)
                        : key(pool).equals(key);
                if (matches) {
                    GEOMETRY.material = key.material();
                    GEOMETRY.layer(instance, i, viewSpace, partial, eye);
                }
            }
        }
    }

    /** Broken models that keep their skin are drawn texture by texture */
    private static boolean skinned(SpritePool pool) {
        return pool.layer.type() == PrismDefinition.Type.SHATTER
                && pool.layer.grand().style() == PrismDefinition.Style.SKIN;
    }

    /** Afterimages without a shader graph are cut out with the textures of the model */
    private static boolean silhouette(SpritePool pool) {
        return pool.layer.type() == PrismDefinition.Type.GHOST && pool.layer.shader() == null;
    }

    private static BatchKey withMaterial(BatchKey k, String material) {
        return new BatchKey(material, k.radius(), k.glow(), k.kind(), k.model(), k.columns(), k.rows(), k.solid(), k.soft(), k.dark());
    }

    private static BatchKey key(SpritePool pool) {
        float glow = pool.layer.glow();
        var art = pool.layer.art();
        PrismInstancer.Kind kind = switch (pool.layer.type()) {
            case SPRITES -> art.model() == null ? PrismInstancer.Kind.SPRITE : PrismInstancer.Kind.MODEL;
            case CREATURE -> PrismInstancer.Kind.SPRITE;
            case DOMAIN, DEBRIS, SHATTER -> null;
            case MESH -> switch (pool.layer.extra().shape()) {
                // Four corners of its own, drawn with the quads
                case DISC, LENS, BAND -> null;
                case RING -> PrismInstancer.Kind.RING;
                case SPHERE -> PrismInstancer.Kind.SPHERE;
                case CYLINDER -> PrismInstancer.Kind.CYLINDER;
            };
            case TIME, SCREEN, TRAIL, BEAM, SCAN, SOUND, SHAKE, FLASH, LIGHT, DISTORT, BLADE, GHOST, FOG, MARK, CAMERA, FORCE -> null;
        };
        // Shader materials are marked so they never share a batch with a texture of the same name
        String material = pool.layer.shader() != null ? "@" + pool.layer.shader() : pool.layer.material();
        // Domains and torn up ground are solid matter with materials of their own
        if (pool.layer.type() == PrismDefinition.Type.DOMAIN || pool.layer.type() == PrismDefinition.Type.DEBRIS) {
            material = pool.layer.type() == PrismDefinition.Type.DOMAIN ? DOME : BLOCKS;
            return new BatchKey(material, null, 0, null, null, 1, 1, true, 0, false);
        }
        if (pool.layer.type() == PrismDefinition.Type.SHATTER) {
            material = pool.layer.grand().style() == PrismDefinition.Style.ICE ? DOME
                    : pool.layer.grand().style() == PrismDefinition.Style.ASH ? "prismengine:white" : "%";
            return new BatchKey(material, null, 0, null, null, 1, 1, true, 0, false);
        }
        var impact = pool.layer.impact();
        if (pool.layer.type() == PrismDefinition.Type.MARK && impact.depth() > 0) {
            // The settings travel in the name, so marks that differ never share a draw
            material = DEPTH + impact.inside().ordinal() + '|' + impact.depth() + '|' + pool.layer.material();
            return new BatchKey(material, null, 0, null, null, 1, 1, false, 0, true);
        }
        // Marks that cover the ground are blended over it and never glow
        boolean dark = pool.layer.type() == PrismDefinition.Type.MARK && !pool.layer.impact().additive();
        if (dark) glow = 0;
        return new BatchKey(material, glow > 0 ? pool.layer.glowRadius() : null, glow, kind, art.model(),
                art.columns(), art.rows(), art.solid(),
                kind == PrismInstancer.Kind.SPRITE && !art.solid() ? art.soft() : 0, dark);
    }

    private static void drawColor(boolean viewSpace) {
        state(!viewSpace);
        // Marks belong to the ground, everything else goes over them
        for (int i = 0; i < used; i++) {
            if (!BATCHES.get(i).key.dark()) continue;
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            draw(BATCHES.get(i), GameRenderer.getPositionTexColorShader(), 1, false);
        }
        // Solid particles first, so the glowing ones are hidden behind them. They need depth even in hand
        for (int i = 0; i < used; i++) {
            if (!BATCHES.get(i).key.solid()) continue;
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(!hazy(BATCHES.get(i).key));
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            draw(BATCHES.get(i), GameRenderer.getPositionTexColorShader(), 1, false);
        }
        state(!viewSpace);
        for (int i = 0; i < used; i++) {
            if (!BATCHES.get(i).key.solid() && !BATCHES.get(i).key.dark()) draw(BATCHES.get(i), GameRenderer.getPositionTexColorShader(), 1, false);
        }
        restore();
    }

    /**
     * @return whether the batch is made of sprites with a see through fringe. Those must not write depth: the invisible
     * part of each square would cut holes into whatever is drawn behind it afterwards
     */
    private static boolean hazy(BatchKey key) {
        return key.kind() == PrismInstancer.Kind.SPRITE
                && (key.material().equals("prismengine:glow") || key.material().startsWith("@"));
    }

    /** Runs one blur chain per radius actually in use, nothing at all when no visible layer glows */
    /**
     * Writes the depth of the opaque part of solid materials, so what the game draws later (block materials, clouds)
     * does not show through them. It runs after every effect is on screen, so effects behind stay visible inside.
     */
    private static void occlude(RenderLevelStageEvent event, Vec3 eye) {
        boolean started = false;
        for (int i = 0; i < used; i++) {
            Batch batch = BATCHES.get(i);
            String material = batch.key.material();
            if (batch.key.kind() != null || batch.key.dark() || !material.startsWith("@")) continue;
            ShaderPrograms.Ready graph = ShaderPrograms.get(ResourceLocation.parse(material.substring(1)),
                    ShaderPrograms.Stage.QUADS);
            if (graph == null || !graph.graph().solid()) continue;
            if (!started) {
                // The glow keeps testing against the depth without the effects
                WorldCapture.capture(event.getProjectionMatrix(), event.getModelViewMatrix(), eye);
                PrismBloom.worldDepth = WorldCapture.texture();
                state(true);
                RenderSystem.colorMask(false, false, false, false);
                RenderSystem.depthMask(true);
                started = true;
            }
            batch.quads.bind();
            ShaderPrograms.use(graph, 1, 0, 1, 1);
            ShaderPrograms.cutoff(graph, 0.85f);
            batch.quads.draw();
            ShaderPrograms.cutoff(graph, 0);
            ShaderPrograms.finish();
            VertexBuffer.unbind();
        }
        if (started) {
            RenderSystem.colorMask(true, true, true, true);
            restore();
        }
    }

    private static void bloom(RenderTarget target, boolean viewSpace) {
        boolean started = false;
        for (GlowRadius radius : GlowRadius.values()) {
            boolean present = false;
            for (int i = 0; i < used; i++) present |= BATCHES.get(i).key.radius() == radius;
            if (!present) continue;
            if (!started) PrismBloom.begin(target, !viewSpace);
            started = true;
            PrismBloom.apply(radius, () -> {
                state(false); // Occlusion is resolved by the glow shader
                for (int i = 0; i < used; i++) {
                    Batch batch = BATCHES.get(i);
                    // Halved to leave headroom above 1.0, the composite doubles it back
                    if (batch.key.radius() == radius) draw(batch, PrismBloom.glowShader, batch.key.glow() / 2, true);
                }
                restore();
            });
        }
        if (started) PrismBloom.end(target);
    }

    private static void draw(Batch batch, ShaderInstance shader, float alpha, boolean glowPass) {
        String material = batch.key.material();
        int sceneDepth = glowPass ? PrismBloom.sceneDepth : 0;
        ShaderPrograms.Ready graph = null;
        if (material.startsWith("@")) {
            var stage = batch.key.kind() == null ? ShaderPrograms.Stage.QUADS
                    : switch (batch.key.kind()) {
                        case SPRITE -> ShaderPrograms.Stage.SPRITE;
                        case MODEL -> ShaderPrograms.Stage.MODEL;
                        case RING, SPHERE, CYLINDER -> ShaderPrograms.Stage.MESH;
                    };
            graph = ShaderPrograms.get(ResourceLocation.parse(material.substring(1)), stage);
            // A missing or broken shader still shows up as a plain glow
            if (graph == null) material = "prismengine:glow";
        }
        int texture = 0;
        ResourceLocation file = null;
        if (material.equals(DOME)) {
            if (domeShader == null || glowPass) return;
            shader = domeShader;
            file = InventoryMenu.BLOCK_ATLAS;
        } else if (material.startsWith(DEPTH)) {
            if (depthShader == null || glowPass) return;
            String[] settings = material.split("\\|");
            shader = depthShader;
            shader.safeGetUniform("Inside").set(Float.parseFloat(settings[1]));
            shader.safeGetUniform("Depth").set(Float.parseFloat(settings[2]));
            file = UserTextures.resolve(settings[3]);
        } else if (material.startsWith("%")) {
            file = ResourceLocation.parse(material.substring(1));
            texture = Minecraft.getInstance().getTextureManager().getTexture(file).getId();
        } else if (material.equals(BLOCKS)) {
            file = InventoryMenu.BLOCK_ATLAS;
        } else if (graph == null) {
            boolean model = material.startsWith("#");
            if (model && !glowPass && ghostShader != null) shader = ghostShader;
            file = model ? ResourceLocation.parse(material.substring(1)) : UserTextures.resolve(material);
            texture = Minecraft.getInstance().getTextureManager().getTexture(file).getId();
        }
        if (batch.key.kind() != null) {
            blend(graph, glowPass);
            boolean soft = !glowPass && softDepth != 0 && batch.key.soft() > 0;
            RenderTarget screen = Minecraft.getInstance().getMainRenderTarget();
            PrismInstancer.draw(batch.instanced, texture, alpha, PrismGeometry.RIGHT, PrismGeometry.UP,
                    soft ? softDepth : sceneDepth, soft ? screen.width : PrismBloom.targetWidth,
                    soft ? screen.height : PrismBloom.targetHeight, graph, soft ? batch.key.soft() : 0);
            unblend(graph, glowPass);
            return;
        }
        batch.quads.bind();
        if (graph != null) {
            ShaderPrograms.use(graph, alpha, sceneDepth, PrismBloom.targetWidth, PrismBloom.targetHeight);
            blend(graph, glowPass);
            batch.quads.draw();
            unblend(graph, glowPass);
            ShaderPrograms.finish();
        } else {
            RenderSystem.setShaderTexture(0, file);
            RenderSystem.setShaderColor(1, 1, 1, alpha);
            batch.quads.drawWithShader(RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), shader);
        }
        VertexBuffer.unbind();
    }

    /** Solid materials cover what is behind them, the glow pass always adds light */
    private static void blend(ShaderPrograms.Ready graph, boolean glowPass) {
        if (!glowPass && graph != null && graph.graph().solid()) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        }
    }

    private static void unblend(ShaderPrograms.Ready graph, boolean glowPass) {
        if (!glowPass && graph != null && graph.graph().solid()) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        }
    }

    private static void state(boolean depthTest) {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        if (depthTest) RenderSystem.enableDepthTest();
        else RenderSystem.disableDepthTest();
    }

    private static void restore() {
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static Matrix4fStack push(Matrix4f matrix) {
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix().set(matrix);
        RenderSystem.applyModelViewMatrix();
        return modelView;
    }

    private static void pop(Matrix4fStack modelView) {
        modelView.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }
}
