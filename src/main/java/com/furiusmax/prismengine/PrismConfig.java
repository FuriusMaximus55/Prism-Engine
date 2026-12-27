package com.furiusmax.prismengine;

import com.furiusmax.prismengine.core.Quality;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Settings stored in {@code config/prismengine-common.toml}
 */
public final class PrismConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue EDITOR_ENABLED;

    public static final ModConfigSpec.DoubleValue CAMERA_SHAKE;
    public static final ModConfigSpec.DoubleValue SCREEN_FLASH;
    public static final ModConfigSpec.DoubleValue CAMERA_ZOOM;
    public static final ModConfigSpec.BooleanValue HITSTOP;
    public static final ModConfigSpec.IntValue DYNAMIC_LIGHTS;

    public static final ModConfigSpec.BooleanValue SERVER_FILES;
    public static final ModConfigSpec.BooleanValue EXAMPLE_ABILITY;
    public static final ModConfigSpec.EnumValue<Quality> QUALITY;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        EDITOR_ENABLED = builder
                .comment("Enables the effect editor: title screen button and /prism editor")
                .define("editorEnabled", false);
        CAMERA_SHAKE = builder
                .comment("Strength of the camera shake of effects, 0 turns it off")
                .defineInRange("cameraShake", 1.0, 0, 2);
        SCREEN_FLASH = builder
                .comment("Strength of the screen flashes of effects, 0 turns them off")
                .defineInRange("screenFlash", 1.0, 0, 1);
        CAMERA_ZOOM = builder
                .comment("Strength of the zoom and lean that effects give the camera, 0 turns them off")
                .defineInRange("cameraZoom", 1.0, 0, 2);
        HITSTOP = builder
                .comment("Lets effects hold the picture for an instant when your blow lands")
                .define("hitstop", true);
        DYNAMIC_LIGHTS = builder
                .comment("Lights of effects shown at once, the nearest ones first. 0 turns them off")
                .defineInRange("dynamicLights", 4, 0, 8);
        QUALITY = builder
                .comment("How much of each effect is drawn: LOW, MEDIUM or HIGH. Also /prism quality")
                .defineEnum("quality", Quality.HIGH);
        SERVER_FILES = builder
                .comment("Use the effects, shaders, textures and models sent by the server")
                .define("acceptServerFiles", true);
        EXAMPLE_ABILITY = builder
                .comment("Lets players cast the example ability (prismengine:igni) with its key, unbound by default")
                .define("exampleAbility", true);
        SPEC = builder.build();
    }
}
