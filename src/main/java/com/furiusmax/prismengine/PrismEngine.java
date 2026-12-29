package com.furiusmax.prismengine;

import com.furiusmax.prismengine.client.anim.FirstPersonHand;
import com.furiusmax.prismengine.client.anim.PlayerAnimations;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import com.furiusmax.prismengine.client.*;
import com.furiusmax.prismengine.client.editor.PrismEditorScreen;
import com.furiusmax.prismengine.network.PrismPayloads;
import com.furiusmax.prismengine.client.physics.ClientHelm;
import com.furiusmax.prismengine.client.physics.ClientSleep;
import com.furiusmax.prismengine.client.physics.StructureMeshes;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.EventPriority;
import com.furiusmax.prismengine.client.physics.CoreRenderer;
import com.furiusmax.prismengine.client.physics.HelmRenderer;
import com.furiusmax.prismengine.client.physics.MastRenderer;
import com.furiusmax.prismengine.client.physics.AnchorRenderer;
import com.furiusmax.prismengine.client.physics.ShipHud;
import com.furiusmax.prismengine.client.physics.WindStreaks;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import com.furiusmax.prismengine.client.physics.CoreScreen;
import com.furiusmax.prismengine.physics.AssemblyCoreBlock;
import com.furiusmax.prismengine.physics.PrismBlockTypes;
import com.furiusmax.prismengine.client.physics.StructureEffects;
import com.furiusmax.prismengine.client.physics.StructureMining;
import com.furiusmax.prismengine.client.physics.StructureRenderer;
import com.furiusmax.prismengine.physics.PrismBodies;
import com.furiusmax.prismengine.client.editor.ShaderEditorScreen;
import com.furiusmax.prismengine.client.shader.PrismShaders;
import com.furiusmax.prismengine.client.shader.ShaderOverlays;
import com.furiusmax.prismengine.client.shader.WorldCapture;
import com.furiusmax.prismengine.client.shader.ScreenEffects;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.math.Axis;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client entry point
 */
@Mod(value = PrismEngine.ID, dist = Dist.CLIENT)
public class PrismEngine {
    public static final String ID = "prismengine";
    private static final ResourceLocation IGNI = ResourceLocation.fromNamespaceAndPath(ID, "igni");
    private static final KeyMapping CAST_IGNI =
            // Unbound, so bundling this mod inside another does not take a key from its players
            new KeyMapping("key.prismengine.igni", GLFW.GLFW_KEY_UNKNOWN, "key.categories.prismengine");
    private static final KeyMapping CHARGE =
            new KeyMapping("key.prismengine.charge", GLFW.GLFW_KEY_UNKNOWN, "key.categories.prismengine");
    private boolean charging;

    public PrismEngine(IEventBus modBus, ModContainer container) {
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post e) -> {
            if (!(e.getScreen() instanceof TitleScreen title) || !PrismConfig.EDITOR_ENABLED.get()) return;
            e.addListener(Button.builder(Component.literal("Prism Editor"),
                            button -> Minecraft.getInstance().setScreen(new PrismEditorScreen(title)))
                    .bounds(4, 4, 80, 20).build());
        });
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener(PrismLibrary.INSTANCE));
        // Meshes hold positions in the block atlas, which is stitched again
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener(
                (ResourceManagerReloadListener) manager -> StructureMeshes.clear()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            PrismLibrary.INSTANCE.pollFolder();
            var player = Minecraft.getInstance().player;
           /* while (CAST_IGNI.consumeClick()) {
                if (player == null) continue;
                // The server shows it to everyone; without the mod there it stays local
                if (player.connection.hasChannel(PrismPayloads.CastIgni.TYPE)) {
                    PacketDistributor.sendToServer(new PrismPayloads.CastIgni(player.getYRot(), player.getXRot()));
                } else {
                    PrismManager.attachToHand(IGNI, player);
                }
            }*/
            boolean held = player != null && Minecraft.getInstance().screen == null && CHARGE.isDown();
           /* if (held != charging && player != null
                    && player.connection.hasChannel(PrismPayloads.ChargeExample.TYPE)) {
                PacketDistributor.sendToServer(new PrismPayloads.ChargeExample(held));
            }
            charging = held;*/
            PrismManager.tick();
        });
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(CAST_IGNI);
            e.register(CHARGE);
        });
        modBus.addListener((FMLClientSetupEvent e) -> e.enqueueWork(PlayerAnimations::register));
        // Lights go first, they share a stage with the effects when a shaderpack is active
        NeoForge.EVENT_BUS.addListener(LightRenderer::render);
            NeoForge.EVENT_BUS.addListener(com.furiusmax.prismengine.client.HiddenEntities::render);
        // Marks are part of the ground, so they are drawn first and the fog goes over them. The fog comes before the
        // effects, so particles and their glow show through it
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            // Charred plants are part of the scene, the fog goes over them too
            BurntBlocks.render(e);
            PrismRenderer.renderMarks(e);
            FogRenderer.render(e);
        });
        NeoForge.EVENT_BUS.addListener(PrismRenderer::renderWorld);
        NeoForge.EVENT_BUS.addListener(ScanRenderer::render);
        // After the effects, so their glow is bent too
        NeoForge.EVENT_BUS.addListener(DistortRenderer::render);
        NeoForge.EVENT_BUS.addListener(PrismFeedback::shake);
        NeoForge.EVENT_BUS.addListener(PrismFeedback::lean);
        NeoForge.EVENT_BUS.addListener(PrismFeedback::zoom);
        // Before the flashes, which go over the held picture
        NeoForge.EVENT_BUS.addListener(PrismHitstop::render);
        NeoForge.EVENT_BUS.addListener(PrismFeedback::flash);
        // Materials on blocks, items and entities, and the depth used by screen shaders
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            var mc = Minecraft.getInstance();
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
                ShaderOverlays.levelStarted();
            } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
                ShaderOverlays.levelFinished(e.getCamera().getPosition());
            } else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL
                    && (ScreenEffects.busy() || mc.screen instanceof ShaderEditorScreen)) {
                WorldCapture.capture(e.getProjectionMatrix(), e.getModelViewMatrix(), e.getCamera().getPosition());
            }
        });
        modBus.addListener((RegisterShadersEvent e) -> {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(ID, "prism_blur"), DefaultVertexFormat.POSITION),
                        shader -> PrismBloom.blur = shader);
                e.registerShader(new ShaderInstance(e.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(ID, "prism_glow"), DefaultVertexFormat.POSITION_TEX_COLOR),
                        shader -> PrismBloom.glowShader = shader);
                e.registerShader(new ShaderInstance(e.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(ID, "prism_ghost"), DefaultVertexFormat.POSITION_TEX_COLOR),
                        shader -> PrismRenderer.ghostShader = shader);
                e.registerShader(new ShaderInstance(e.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(ID, "prism_dome"), DefaultVertexFormat.POSITION_TEX_COLOR),
                        shader -> PrismRenderer.domeShader = shader);
                e.registerShader(new ShaderInstance(e.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(ID, "prism_depth"), DefaultVertexFormat.POSITION_TEX_COLOR),
                        shader -> PrismRenderer.depthShader = shader);
                e.registerShader(new ShaderInstance(e.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(ID, "prism_scan"), DefaultVertexFormat.POSITION),
                        shader -> ScanRenderer.shader = shader);
                e.registerShader(new ShaderInstance(e.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(ID, "prism_distort"), DefaultVertexFormat.POSITION),
                        shader -> DistortRenderer.shader = shader);
                e.registerShader(new ShaderInstance(e.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(ID, "prism_fog"), DefaultVertexFormat.POSITION),
                        shader -> FogRenderer.shader = shader);
                e.registerShader(new ShaderInstance(e.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(ID, "prism_fog_composite"), DefaultVertexFormat.POSITION),
                        shader -> FogRenderer.composite = shader);
                e.registerShader(new ShaderInstance(e.getResourceProvider(),
                        ResourceLocation.fromNamespaceAndPath(ID, "prism_light"), DefaultVertexFormat.POSITION),
                        shader -> LightRenderer.shader = shader);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        });

        // Hand tracking
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> {
            HandTracker.beginFrame();
            PrismProfiler.frame();
        });
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) HandTracker.endLevel();
        });
        NeoForge.EVENT_BUS.addListener(FirstPersonHand::hideHeld);
        NeoForge.EVENT_BUS.addListener((RenderArmEvent e) -> {
            // Empty handed first person: the fist, relative to the arm pivot of the model
            boolean right = e.getArm() == HumanoidArm.RIGHT;
            float side = right ? 1 : -1;
            var pose = e.getPoseStack();
            pose.pushPose();
            pose.translate(-5 / 16f * side, 2 / 16f, 0);
            pose.mulPose(Axis.ZP.rotation(0.1f * side));
            HandTracker.captureView(e.getArm(), pose, -1 / 16f * side, 10 / 16f, 0);
            pose.popPose();
        });
        NeoForge.EVENT_BUS.addListener(StructureMining::tick);
        NeoForge.EVENT_BUS.addListener(WindStreaks::tick);
        NeoForge.EVENT_BUS.addListener(WindStreaks::render);
        NeoForge.EVENT_BUS.addListener(StructureEffects::tick);
        NeoForge.EVENT_BUS.addListener(StructureMeshes::tick);
        NeoForge.EVENT_BUS.addListener(StructureEffects::frame);
        NeoForge.EVENT_BUS.addListener(ClientHelm::input);
        NeoForge.EVENT_BUS.addListener(ClientHelm::tick);
        NeoForge.EVENT_BUS.addListener(ClientHelm::scroll);
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath("prismengine", "ship_hud"), ShipHud::draw));
        // Last, so nobody can cancel the drawing after the pose was pushed
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ClientSleep::before);
        NeoForge.EVENT_BUS.addListener(ClientSleep::after);
        NeoForge.EVENT_BUS.addListener(ClientSleep::camera);
        NeoForge.EVENT_BUS.addListener(StructureMining::input);
        AssemblyCoreBlock.screen = CoreScreen::open;
        modBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(PrismBodies.STRUCTURE.get(), StructureRenderer::new);
            e.registerBlockEntityRenderer(PrismBlockTypes.CORE_ENTITY.get(), context -> new CoreRenderer());
            e.registerBlockEntityRenderer(PrismBlockTypes.HELM_ENTITY.get(), context -> new HelmRenderer());
            e.registerBlockEntityRenderer(PrismBlockTypes.MAST_ENTITY.get(), context -> new MastRenderer());
            e.registerBlockEntityRenderer(PrismBlockTypes.ANCHOR_ENTITY.get(), context -> new AnchorRenderer());
        });
        modBus.addListener((EntityRenderersEvent.AddLayers e) -> {
            for (PlayerSkin.Model skin : e.getSkins()) {
                EntityRenderer<? extends Player> found = e.getSkin(skin);
                if (found instanceof PlayerRenderer renderer) renderer.addLayer(new PrismHandLayer(renderer, e.getContext().getItemInHandRenderer()));
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            PrismManager.clear();
            RemotePrisms.reset();
            RemoteFiles.clear();
            ScreenEffects.clear();
            PrismShaders.leaveWorld();
        });
    }
}
