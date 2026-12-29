package com.furiusmax.prismengine;

import java.util.List;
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

    public static final ModConfigSpec.IntValue STRUCTURE_BUILD_RADIUS;
    public static final ModConfigSpec.IntValue STRUCTURE_BUILD_HEIGHT;
    public static final ModConfigSpec.IntValue MAX_STRUCTURES;
    public static final ModConfigSpec.IntValue RAISE_MAX_RADIUS;
    public static final ModConfigSpec.IntValue RAISE_MAX_HEIGHT;
    public static final ModConfigSpec.BooleanValue STRUCTURE_DAMAGE;
    public static final ModConfigSpec.IntValue SHIP_MAX_RANGE;
    public static final ModConfigSpec.IntValue SHIP_MAX_BLOCKS;
    public static final ModConfigSpec.BooleanValue VILLAGERS_SAIL;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BLOCK_WEIGHTS;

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
        builder.comment("Moving block structures. The server's values are the ones that count").push("structures");
        STRUCTURE_BUILD_RADIUS = builder
                .comment("How far players can build sideways from the center of a structure, in blocks")
                .defineInRange("buildRadius", 64, 1, 512);
        STRUCTURE_BUILD_HEIGHT = builder
                .comment("How high players can build above the bottom of a structure, in blocks")
                .defineInRange("buildHeight", 128, 1, 255);
        MAX_STRUCTURES = builder
                .comment("Structures that can be moving at once in a dimension")
                .defineInRange("maxStructures", 12, 1, 256);
        RAISE_MAX_RADIUS = builder
                .comment("Widest piece of terrain /prism raise can lift, in blocks from its center")
                .defineInRange("maxRaiseRadius", 8, 0, 32);
        RAISE_MAX_HEIGHT = builder
                .comment("Highest /prism raise can lift, in blocks")
                .defineInRange("maxRaiseHeight", 64, 1, 200);
        STRUCTURE_DAMAGE = builder
                .comment("Whether thrown rocks and meteors hurt whoever they hit")
                .define("damageEntities", true);
        SHIP_MAX_RANGE = builder
                .comment("Farthest an assembly core can reach to each side, in blocks")
                .defineInRange("maxShipRange", 32, 1, 128);
        SHIP_MAX_BLOCKS = builder
                .comment("Most blocks an assembly core can take. Big structures cost frames")
                .defineInRange("maxShipBlocks", 4096, 16, 100000);
        VILLAGERS_SAIL = builder
                .comment("Villagers near the helm of a ship take it and sail around")
                .define("villagersSail", true);
        BLOCK_WEIGHTS = builder
                .comment("Weights of blocks, as \"modid:block=weight\". A block of water weighs 1")
                .defineListAllowEmpty("blockWeights", List.of(), () -> "minecraft:iron_block=7",
                        entry -> entry instanceof String text && text.contains("="));
        builder.pop();
        SPEC = builder.build();
    }
}
