package com.furiusmax.prismengine.client;

import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.client.editor.PrismEditorScreen;
import com.furiusmax.prismengine.client.editor.ShaderEditorScreen;
import com.furiusmax.prismengine.client.editor.TriggerEditorScreen;
import com.furiusmax.prismengine.client.shader.PrismShaders;
import com.furiusmax.prismengine.client.shader.ScreenEffects;
import com.furiusmax.prismengine.core.Quality;
import com.furiusmax.prismengine.core.shader.ShaderParams;
import com.furiusmax.prismengine.network.PrismPayloads;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * The part of the {@code /prism} command that only the game of a player can carry out
 */
public final class ClientActions {
    private ClientActions() {}

    public static void run(PrismPayloads.Action action) {
        Minecraft mc = Minecraft.getInstance();
        String first = action.first();
        switch (action.action()) {
            case "editor", "shaders", "triggers" -> {
                if (!PrismConfig.EDITOR_ENABLED.get()) {
                    say("The editor is disabled: enable it in config/prismengine-common.toml");
                } else {
                    mc.setScreen(switch (action.action()) {
                        case "editor" -> new PrismEditorScreen(null);
                        case "triggers" -> new TriggerEditorScreen(null);
                        default -> new ShaderEditorScreen(null);
                    });
                }
            }
            case "screen" -> {
                ResourceLocation shader = ResourceLocation.tryParse(first);
                if (first.isEmpty() || shader == null) ScreenEffects.clear();
                else ScreenEffects.set(shader);
            }
            case "bind" -> {
                // The key looks like "item:minecraft:diamond_sword"
                String[] parts = first.split(":", 2);
                ResourceLocation id = parts.length == 2 ? ResourceLocation.tryParse(parts[1]) : null;
                if (id == null) return;
                for (PrismShaders.Target target : PrismShaders.Target.values()) {
                    if (!target.name().equalsIgnoreCase(parts[0])) continue;
                    ResourceLocation shader = ResourceLocation.tryParse(action.second());
                    if (action.second().isEmpty() || shader == null) {
                        // Off also removes what the player put there from the shader editor
                        PrismShaders.bind(target, id, null);
                        PrismShaders.serverBind(target, id, null);
                    } else {
                        PrismShaders.serverBind(target, id, shader);
                    }
                }
            }
            case "unbind_all" -> PrismShaders.removeAll();
            case "param" -> ShaderParams.set(first, action.value());
            case "quality" -> quality(first);
            case "bloom" -> {
                PrismBloom.active = first.equals("on");
                say("Bloom: " + first);
            }
            case "stats" -> say(PrismManager.ACTIVE.size() + " effects, " + PrismManager.spriteCount() + " sprites, "
                    + mc.getFps() + " FPS");
            case "profile" -> {
                PrismProfiler.start(ClientActions::say);
                say("Profiling the next " + PrismProfiler.FRAMES + " frames, keep the effects on screen");
            }
            default -> {}
        }
    }

    /** Saved in the configuration of the player */
    private static void quality(String level) {
        for (Quality quality : Quality.values()) {
            if (!quality.name().equalsIgnoreCase(level)) continue;
            PrismConfig.QUALITY.set(quality);
            PrismConfig.QUALITY.save();
            say("Effect quality: " + level.toLowerCase(Locale.ROOT));
            return;
        }
        say("Use low, medium or high");
    }

    private static void say(String text) {
        var player = Minecraft.getInstance().player;
        if (player != null) player.displayClientMessage(Component.literal(text), false);
    }
}
