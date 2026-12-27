package com.furiusmax.prismengine.core.shader;

import com.furiusmax.prismengine.core.shader.NodeType.Input;
import com.furiusmax.prismengine.core.shader.NodeType.Scope;
import com.furiusmax.prismengine.core.shader.NodeType.Type;
import java.util.*;

/**
 * Every block available in the graph
 */
public final class NodeTypes {
    private static final Map<String, NodeType> ALL = new LinkedHashMap<>();

    private NodeTypes() {}

    public static NodeType get(String id) {
        return ALL.get(id);
    }

    public static Collection<NodeType> all() {
        return ALL.values();
    }

    private static Input num(String name, String label, double def, double min, double max) {
        return new Input(name, label, Type.NUMBER, Double.toString(def), (float) min, (float) max, List.of());
    }

    private static Input color(String name, String label, String def) {
        return new Input(name, label, Type.COLOR, def, 0, 1, List.of());
    }

    private static Input coords() {
        return new Input("coords", "position", Type.COORDS, "", 0, 0, List.of("uv"));
    }

    private static Input source(String name, String label, String fallback) {
        return new Input(name, label, Type.SOURCE, "", 0, 0, List.of(fallback));
    }

    private static Input choice(String name, String label, String... options) {
        return new Input(name, label, Type.CHOICE, options[0], 0, 0, List.of(options));
    }

    private static void add(String id, String title, String category, Scope scope, String help, String code,
                            Input... inputs) {
        if (ALL.put(id, new NodeType(id, title, category, help, scope, List.of(inputs), code)) != null) {
            throw new IllegalStateException("Two blocks are called " + id);
        }
    }

    private static Input code(String def) {
        return new Input("code", "code", Type.CODE, def, 0, 0, List.of());
    }

    /** An input only shown in advanced mode */
    private static Input more(String name, String label, double def, double min, double max) {
        return num(name, label, def, min, max).hidden();
    }

    private static Input label(String def) {
        return new Input("name", "name", Type.NAME, def, 0, 0, List.of());
    }

    private static Input value(String name, String label, double def) {
        return source(name, label, "vec4(vec3(" + def + "), 1.0)");
    }

    private static final String GREY = "vec4(vec3(%s), 1.0)";

    private static String grey(String expression) {
        return String.format(GREY, expression);
    }

    static {
        Scope any = Scope.ANY, material = Scope.MATERIAL, screen = Scope.SCREEN;

        add("flames", "Flames", "Effects", any, "Complete fire in one block, wire it into the result color",
                "pFlames({coords}, Time * {speed}, {turbulence}, {size}, {dark}, {middle}, {light})",
                coords(), num("speed", "speed", 1.4, 0, 5), num("turbulence", "wildness", 0.45, 0, 1.2),
                num("size", "size", 0.85, 0.2, 1.5), color("dark", "outer", "#801000").hidden(),
                color("middle", "middle", "#FF6A00"), color("light", "core", "#FFF2A0").hidden());
        add("electricity", "Electricity", "Effects", any, "Crackling lightning from top to bottom",
                "pElectric({coords}, Time * {speed}, {jitter}, {thickness}, {strands}, {color})",
                coords(), color("color", "color", "#66CCFF"), num("speed", "speed", 6, 0, 30),
                num("jitter", "zigzag", 0.6, 0, 1.5), more("thickness", "thickness", 0.012, 0.002, 0.08),
                num("strands", "bolts", 2, 1, 6));
        add("vortex", "Vortex", "Effects", any, "A spinning magic portal",
                "pVortex({coords}, Time * {speed}, {twist}, {inner}, {outer})",
                coords(), color("inner", "center", "#D9C2FF"), color("outer", "edge", "#7A2BFF"),
                num("speed", "speed", 2, -8, 8), num("twist", "twist", 8, -20, 20));
        add("shield", "Hex shield", "Effects", any, "Honeycomb force field",
                "pShield({coords}, {scale}, Time * {speed}, {color})",
                coords(), color("color", "color", "#46C8FF"), num("scale", "cells", 7, 2, 30),
                num("speed", "pulse", 2, 0, 10));
        add("rays", "Light rays", "Effects", any, "Beams bursting from the center",
                "pRays({coords}, {count}, Time * {speed}, {color})",
                coords(), color("color", "color", "#FFE9A8"), num("count", "rays", 9, 2, 40),
                num("speed", "speed", 0.6, -5, 5));
        add("dissolve", "Dissolve", "Effects", any, "Eats a picture away with a burning edge, wire age into amount",
                "pDissolve({image}, pFbm({coords} * {scale}, 4.0, 0.5), {amount}, {edge}, {width})",
                source("image", "picture", "vec4(1.0)"), num("amount", "amount", 0.5, 0, 1),
                color("edge", "edge color", "#FF7A00"), num("scale", "grain", 6, 1, 30),
                more("width", "edge size", 0.08, 0, 0.4), coords().hidden());

        add("age", "Particle age", "Basics", material, "0 when a sprite is born, 1 when it dies",
                grey("particleAge"));
        add("random", "Particle random", "Basics", material, "A different number for every sprite", grey("particleRandom"));
        add("unique", "Unique position", "Basics", material, "Wire into noise so no two sprites look the same",
                "vec4({coords} + particleRandom * vec2(17.3, 9.1), 0.0, 1.0)", coords());

        add("random_range", "Random number", "Basics", any,
                "A random number between min and max. Per cell: wire World position into 'where' to get one per block",
                grey("mix({min}, {max}, pRandom(pCell({each}, {where}.rgb, particleRandom), {every}, {seed}))"),
                choice("each", "one for", "particle", "cell"),
                source("where", "where", "vec4(0.0)"), num("min", "min", 0, -10, 10), num("max", "max", 1, -10, 10),
                num("every", "new every (s)", 0, 0, 10), more("seed", "seed", 0, 0, 100));

        add("wobble", "Wobble", "Effects", material, "Wire into 'move points' of the result: the shape trembles",
                "vec4((vec3(pNoise(uv * {scale} + Time * {speed}), pNoise(uv * {scale} + 7.3 - Time * {speed}), "
                        + "pNoise(uv * {scale} + 3.1 + Time * {speed} * 0.7)) - 0.5) * {amount} * 2.0, 1.0)",
                num("amount", "amount", 0.6, 0, 3), num("scale", "scale", 4, 0.5, 20), num("speed", "speed", 2, 0, 10));
        add("ripple", "Shape wave", "Effects", material, "Wire into 'push points out' of the result: a ripple along the shape",
                grey("sin(uv.x * {waves} * 6.2832 + Time * {speed}) * {height}"),
                num("waves", "waves", 6, 1, 30), num("height", "height", 0.4, 0, 2), num("speed", "speed", 4, -20, 20));

        add("parameter", "Parameter", "Basics", any, "A number your mod code can change: ShaderParams.set(name, value)",
                grey("{value}"), label("power"), num("value", "default", 1, -10, 10));
        add("color_parameter", "Color parameter", "Basics", any, "A color your mod code can change",
                "{color}", label("tint"), color("color", "default", "#FF8800"));

        add("color", "Color", "Basics", any, "A solid color", "{value}", color("value", "color", "#46C8FF"));
        add("number", "Number", "Basics", any, "A single value you can wire into several inputs",
                grey("{value}"), num("value", "value", 1, 0, 10));
        add("position", "Position", "Basics", any, "Where the pixel is: red grows to the right, green downwards",
                "vec4(uv, 0.0, 1.0)");
        add("time", "Time", "Basics", any, "Seconds passing, wire it into anything that should move",
                grey("Time * {speed}"), num("speed", "speed", 1, -5, 5));
        add("image", "Image", "Basics", any, "A picture from textures/prism",
                "texture({image}, {coords})", new Input("image", "image", Type.TEXTURE, "prismengine:glow", 0, 0, List.of()),
                coords());
        add("particle", "Particle color", "Basics", material, "The color set on the layer that uses this material",
                "vertexColor");

        add("circle", "Soft circle", "Shapes", any, "A round glow, the base of most particles",
                grey("1.0 - smoothstep({size} - {softness}, {size} + 0.001, "
                        + "length(({coords} - vec2({x}, {y})) / vec2({wide}, {tall})) * 2.0)"),
                coords(), num("size", "size", 0.9, 0, 1.5), num("softness", "softness", 0.7, 0, 1.5),
                more("x", "center x", 0.5, 0, 1), more("y", "center y", 0.5, 0, 1),
                more("wide", "width", 1, 0.05, 3), more("tall", "height", 1, 0.05, 3));
        add("ring", "Ring", "Shapes", any, "A hollow circle, good for shockwaves and portals",
                grey("1.0 - smoothstep({thickness}, {thickness} + {softness} + 0.001, "
                        + "abs(length({coords} - vec2({x}, {y})) * 2.0 - {size}))"),
                coords(), num("size", "size", 0.65, 0, 1.5), num("thickness", "thickness", 0.04, 0, 0.5),
                num("softness", "softness", 0.2, 0, 1), more("x", "center x", 0.5, 0, 1),
                more("y", "center y", 0.5, 0, 1));
        add("gradient", "Fade", "Shapes", any, "Goes from dark to light in one direction",
                grey("clamp(pFade({coords}, {towards}), 0.0, 1.0)"),
                coords(), choice("towards", "bright at", "top", "bottom", "left", "right", "center", "edges"));
        add("stripes", "Stripes", "Shapes", any, "Repeating bars",
                grey("smoothstep(0.5 - {softness}, 0.5 + {softness} + 0.001, "
                        + "abs(fract({coords}.x * {count}) - 0.5) * 2.0)"),
                coords(), num("count", "count", 6, 1, 40), num("softness", "softness", 0.3, 0, 0.5));
        add("star", "Star", "Shapes", any, "A pointed sparkle",
                grey("pStar({coords}, {points}, {size}, {softness})"),
                coords(), num("points", "points", 4, 2, 12), num("size", "size", 0.9, 0, 1.5),
                num("softness", "softness", 0.5, 0.01, 1));
        add("edges", "Borders", "Shapes", any, "Bright around the border, for damage or frost on screen",
                grey("smoothstep(1.0 - {size}, 1.0, length(({coords} - 0.5) * 1.55))"),
                coords(), num("size", "size", 0.6, 0.01, 1.5));

        add("clouds", "Clouds", "Noise", any, "Soft random blobs: smoke, fire, water",
                grey("pFbm({coords} * {scale} + vec2({seed}, Time * {flow}), {detail}, {roughness})"), coords(),
                num("scale", "scale", 4, 0.5, 30), more("detail", "detail", 4, 1, 8),
                more("roughness", "roughness", 0.5, 0, 1), more("flow", "flow", 0, -5, 5),
                more("seed", "variation", 0, 0, 100));
        add("cells", "Cells", "Noise", any, "Cracked pattern: energy, ice, caustics",
                grey("pCells({coords} * {scale}, Time * {speed})"),
                coords(), num("scale", "scale", 5, 0.5, 30), num("speed", "speed", 1, 0, 5));
        add("sparkles", "Sparkles", "Noise", any, "Little points that twinkle",
                grey("pSparkles({coords} * {scale}, {amount}, Time * {speed})"),
                coords(), num("scale", "scale", 8, 1, 60), num("amount", "amount", 0.3, 0, 1),
                num("speed", "speed", 2, 0, 10));

        add("scroll", "Scroll", "Movement", any, "Slides whatever you wire it into",
                "vec4({coords} + vec2({x}, {y}) * Time + vec2({offset_x}, {offset_y}), 0.0, 1.0)",
                coords(), num("x", "sideways", 0, -3, 3), num("y", "downwards", -0.5, -3, 3),
                more("offset_x", "start x", 0, -1, 1), more("offset_y", "start y", 0, -1, 1));
        add("distort", "Distort", "Movement", any, "Bends the shape with another pattern, the key to fire",
                "vec4({coords} + ({by}.rg - 0.5) * {amount} * vec2({sideways}, {downwards}), 0.0, 1.0)",
                coords(), source("by", "using", "vec4(pClouds(uv * 4.0 + Time), pClouds(uv * 4.0 - Time + 7.0), 0.0, 1.0)"),
                num("amount", "amount", 0.2, 0, 1), more("sideways", "sideways", 1, -2, 2),
                more("downwards", "downwards", 1, -2, 2));
        add("swirl", "Swirl", "Movement", any, "Twists around the center",
                "vec4(pSwirl({coords} - vec2({x}, {y}) + 0.5, {twist}, Time * {speed}) + vec2({x}, {y}) - 0.5, 0.0, 1.0)",
                coords(), num("twist", "twist", 3, -12, 12), num("speed", "spin", 1, -8, 8),
                more("x", "center x", 0.5, 0, 1), more("y", "center y", 0.5, 0, 1));
        add("wave", "Wave", "Movement", any, "Ripples like water or heat",
                "vec4({coords} + sin({coords}.yx * {waves} * 6.2832 + Time * {speed}) * {amount}, 0.0, 1.0)",
                coords(), num("amount", "amount", 0.02, 0, 0.3), num("waves", "waves", 4, 0.5, 30),
                num("speed", "speed", 2, -10, 10));
        add("zoom", "Zoom", "Movement", any, "Makes things smaller and repeated, or bigger",
                "vec4(({coords} - 0.5) * {amount} + 0.5, 0.0, 1.0)", coords(), num("amount", "amount", 2, 0.1, 10));
        add("polar", "Around center", "Movement", any, "Wraps patterns in a circle",
                "vec4(pPolar({coords}), 0.0, 1.0)", coords());
        add("pixelate", "Pixelate", "Movement", any, "Blocky retro look",
                "vec4((floor({coords} * {pixels}) + 0.5) / {pixels}, 0.0, 1.0)", coords(),
                num("pixels", "pixels", 32, 4, 256));

        add("colorize", "Colorize", "Color", any, "Paints a black and white shape with three colors",
                "pRamp(pow(clamp({value}.r, 0.0, 1.0), {balance}), {dark}, {middle}, {light})",
                source("value", "shape", "vec4(uv.x)"),
                color("dark", "dark parts", "#200A40"), color("middle", "middle", "#7A4BFF"),
                color("light", "bright parts", "#E8DCFF"),
                more("balance", "balance", 1, 0.1, 4));
        add("brightness", "Brighter", "Color", any, "Makes it brighter or darker",
                "vec4({image}.rgb * {amount}, {image}.a)", source("image", "input", "vec4(1.0)"),
                num("amount", "amount", 1.5, 0, 5));
        add("sharpen", "Cut out", "Color", any, "Turns soft gradients into crisp shapes",
                grey("smoothstep({level} - {softness}, {level} + {softness} + 0.001, {value}.r)"),
                source("value", "shape", "vec4(uv.x)"), num("level", "level", 0.5, 0, 1),
                num("softness", "softness", 0.1, 0, 0.5));
        add("invert", "Invert", "Color", any, "Swaps light and dark",
                "vec4(1.0 - {image}.rgb, {image}.a)", source("image", "input", "vec4(0.0)"));
        add("grayscale", "Black and white", "Color", any, "Removes the color",
                "vec4(mix({image}.rgb, vec3(dot({image}.rgb, vec3(0.299, 0.587, 0.114))), {amount}), {image}.a)",
                source("image", "input", "vec4(1.0)"), num("amount", "amount", 1, 0, 1));
        add("hue", "Shift color", "Color", any, "Rotates the hue",
                "vec4(pHue({image}.rgb, {shift}), {image}.a)", source("image", "input", "vec4(1.0)"),
                num("shift", "shift", 0.5, 0, 1));

        add("multiply", "Multiply", "Combine", any, "Keeps only where both are bright, use it to mask",
                "({a} * {b})", source("a", "first", "vec4(1.0)"), source("b", "second", "vec4(1.0)"));
        add("add", "Add", "Combine", any, "Piles light on top of light", "({a} + {b})",
                source("a", "first", "vec4(0.0)"), source("b", "second", "vec4(0.0)"));
        add("subtract", "Subtract", "Combine", any, "Carves the second out of the first",
                "vec4(max({a}.rgb - {b}.rgb, 0.0), {a}.a)", source("a", "first", "vec4(1.0)"),
                source("b", "take away", "vec4(0.0)"));
        add("mix", "Mix", "Combine", any, "Blends two things, the amount can be a shape",
                "mix({a}, {b}, clamp({amount}, 0.0, 1.0))", source("a", "first", "vec4(0.0)"),
                source("b", "second", "vec4(1.0)"), num("amount", "amount", 0.5, 0, 1));
        add("pulse", "Pulse", "Combine", any, "A value that goes up and down on its own",
                grey("mix({low}, {high}, 0.5 + 0.5 * sin(Time * {speed} * 6.2832))"),
                num("speed", "times/sec", 1, 0, 10), num("low", "lowest", 0.3, 0, 3), num("high", "highest", 1, 0, 3));

        add("view", "Game view", "Screen", screen, "What the player sees, wire Wave or Pixelate into its position",
                "texture(Scene, pFlip({coords}))", coords());
        add("blur", "Blurred view", "Screen", screen, "The player view, out of focus",
                "pBlur({coords}, {amount})", coords(), num("amount", "amount", 0.006, 0, 0.03));
        add("split", "Color split", "Screen", screen, "Separates red and blue, a glitch or impact look",
                "vec4(texture(Scene, pFlip({coords} + vec2({amount}, 0.0))).r, texture(Scene, pFlip({coords})).g, "
                        + "texture(Scene, pFlip({coords} - vec2({amount}, 0.0))).b, 1.0)",
                coords(), num("amount", "amount", 0.008, 0, 0.05));

        add("vignette", "Vignette", "Screen", screen, "Tints the borders of the view",
                "vec4(mix({image}.rgb, {color}.rgb, smoothstep(1.0 - {size}, 1.0, length((uv - 0.5) * 1.55)) * {strength}), 1.0)",
                source("image", "picture", "texture(Scene, pFlip(uv))"), color("color", "color", "#000000"),
                num("size", "size", 0.7, 0.01, 1.5), num("strength", "strength", 1, 0, 1));
        add("film", "Old film", "Screen", screen, "Grain and scanlines",
                "vec4({image}.rgb * (1.0 - {lines} * step(0.5, fract(uv.y * 240.0))) "
                        + "+ (pHash(uv * 731.0 + fract(Time)) - 0.5) * {grain}, 1.0)",
                source("image", "picture", "texture(Scene, pFlip(uv))"), num("grain", "grain", 0.12, 0, 0.6),
                num("lines", "scanlines", 0.2, 0, 1));
        add("shake", "Shake", "Screen", screen, "Trembling view, wire it into the position of Game view",
                "vec4({coords} + (vec2(pNoise(vec2(Time * {speed}, 1.0)), pNoise(vec2(Time * {speed}, 9.0))) - 0.5) * {amount}, 0.0, 1.0)",
                coords(), num("amount", "amount", 0.03, 0, 0.2), num("speed", "speed", 20, 0, 60));
        add("zoom_blur", "Speed blur", "Screen", screen, "Streaks towards the center, for dashes and impacts",
                "pZoomBlur({coords}, {amount})", coords(), num("amount", "amount", 0.08, 0, 0.4));

        add("depth", "Distance to world", "World", screen, "0 next to you, 1 at the chosen distance",
                grey("clamp(pDistance({coords}) / {range}, 0.0, 1.0)"), coords(), num("range", "blocks", 32, 1, 256));
        add("outline", "Outlines", "World", screen, "Draws the edges of everything you see",
                "vec4(mix({image}.rgb, {color}.rgb, pOutline(uv, {width}) * step(pDistance(uv), {range})), 1.0)",
                source("image", "picture", "texture(Scene, pFlip(uv))"), color("color", "color", "#00E5FF"),
                num("width", "width", 1.5, 0.5, 6), more("range", "blocks", 64, 1, 512));
        add("distance_fog", "Distance fog", "World", screen, "Far things fade into a color",
                "vec4(mix({image}.rgb, {color}.rgb, smoothstep({near}, {far}, pDistance(uv))), 1.0)",
                source("image", "picture", "texture(Scene, pFlip(uv))"), color("color", "color", "#2A1040"),
                num("near", "starts at", 4, 0, 128), num("far", "full at", 32, 1, 256));
        add("scan", "Scan wave", "World", screen, "A ring of light travelling away from you over the terrain",
                "vec4({image}.rgb + {color}.rgb * (1.0 - smoothstep(0.0, {thick}, "
                        + "abs(pDistance(uv) - mod(Time * {speed}, {range})))), 1.0)",
                source("image", "picture", "texture(Scene, pFlip(uv))"), color("color", "color", "#30FFB0"),
                num("speed", "speed", 14, 0, 60), num("range", "blocks", 40, 4, 128), more("thick", "thickness", 1.2, 0.1, 8));
        add("world_position", "World position", "World", screen, "Block coordinates under each pixel, for patterns fixed to the ground",
                "vec4(pViewPoint({coords}) + CameraPos, 1.0)", coords());

        add("trails", "Motion trails", "Feedback", screen, "Moving things leave a fading trail (visible once applied in game)",
                "vec4(max({image}.rgb, texture(History, pFlip((uv - 0.5) * (1.0 - {zoom}) + 0.5)).rgb * {amount}), 1.0)",
                source("image", "picture", "texture(Scene, pFlip(uv))"), num("amount", "length", 0.85, 0, 0.98),
                num("zoom", "zoom", 0, -0.05, 0.05));
        add("previous", "Previous frame", "Feedback", screen, "What this effect drew last frame",
                "texture(History, pFlip({coords}))", coords());

        add("divide", "Divide", "Math", any, "a / b", "({a} / max({b}, vec4(0.0001)))",
                value("a", "a", 1), value("b", "b", 2));
        add("power", "Power", "Math", any, "Value raised to an exponent, changes contrast",
                "pow(max({value}, vec4(0.0)), vec4({exponent}))", value("value", "value", 0.5),
                num("exponent", "exponent", 2, 0, 16));
        add("minimum", "Minimum", "Math", any, "The darkest of both", "min({a}, {b})", value("a", "a", 1), value("b", "b", 1));
        add("maximum", "Maximum", "Math", any, "The brightest of both", "max({a}, {b})", value("a", "a", 0), value("b", "b", 0));
        add("remap", "Remap", "Math", any, "Moves a value from one range to another",
                "vec4({low} + ({high} - {low}) * ({value}.rgb - {from}) / max({to} - {from}, 0.0001), 1.0)",
                source("value", "value", "vec4(uv.x)"), num("from", "from low", 0, -10, 10), num("to", "from high", 1, -10, 10),
                num("low", "to low", 0, -10, 10), num("high", "to high", 1, -10, 10));
        add("clamp", "Clamp", "Math", any, "Keeps a value inside limits", "clamp({value}, vec4({low}), vec4({high}))",
                value("value", "value", 0), num("low", "lowest", 0, -10, 10), num("high", "highest", 1, -10, 10));
        add("math", "Function", "Math", any, "Sine, absolute value, rounding and more",
                "pMath({value}, {function})", value("value", "value", 0),
                choice("function", "function", "sin", "cos", "abs", "floor", "fract", "sqrt", "negate", "round"));
        add("step", "Threshold", "Math", any, "0 below the edge, 1 above", "step(vec4({edge}), {value})",
                value("value", "value", 0), num("edge", "edge", 0.5, -10, 10));
        add("modulo", "Modulo", "Math", any, "Remainder, makes repeating ramps", "mod({value}, vec4(max({by}, 0.0001)))",
                value("value", "value", 0), num("by", "by", 1, 0, 10));
        add("compare", "If greater", "Math", any, "Picks one of two depending on a comparison",
                "({a}.r > {b}.r ? {yes} : {no})", value("a", "if", 0), value("b", "above", 0.5),
                value("yes", "then", 1), value("no", "else", 0));
        add("distance", "Distance", "Math", any, "Distance to a point", grey("distance({coords}, vec2({x}, {y}))"),
                coords(), num("x", "x", 0.5, -1, 2), num("y", "y", 0.5, -1, 2));
        add("angle", "Angle", "Math", any, "Direction around the center, from 0 to 1",
                grey("atan({coords}.y - 0.5, {coords}.x - 0.5) / 6.2832 + 0.5"), coords());
        add("split_channel", "Take channel", "Math", any, "Extracts red, green, blue or alpha",
                "vec4(vec3({value}[{channel}]), 1.0)", value("value", "value", 0),
                choice("channel", "channel", "red", "green", "blue", "alpha"));
        add("combine", "Combine", "Math", any, "Builds a color or a position from four values",
                "vec4({r}, {g}, {b}, {a})", num("r", "red / x", 0, -10, 10), num("g", "green / y", 0, -10, 10),
                num("b", "blue", 0, -10, 10), num("a", "alpha", 1, 0, 1));

        add("code", "Code", "Code", any, "Write GLSL: anything a shader can do. Inputs a b c d, uv, Time",
                "{code}(uv, {a}, {b}, {c}, {d})",
                code("vec3(uv, 0.5 + 0.5 * sin(Time))"), value("a", "a", 0), value("b", "b", 0),
                value("c", "c", 0), value("d", "d", 0));

        add("material_output", "Result", "Output", material, "What the material looks like. Black is transparent",
                "vec4({color}.rgb * {brightness}, clamp({shape}, 0.0, 1.0) * {color}.a)",
                color("color", "color", "#FFFFFF"), num("shape", "shape", 1, 0, 1),
                num("brightness", "brightness", 1, 0, 5), choice("tint", "layer color", "yes", "no"),
                choice("blend", "look", "glow", "solid"),
                value("push", "push out", 0), value("offset", "move points", 0).hidden(),
                more("strength", "move amount", 0.5, 0, 4));
        add("screen_output", "Result", "Output", screen, "What the player ends up seeing",
                "vec4(mix(texture(Scene, pFlip(uv)).rgb, {image}.rgb, clamp({strength}, 0.0, 1.0)), 1.0)",
                source("image", "picture", "texture(Scene, pFlip(uv))"), num("strength", "strength", 1, 0, 1));
    }
}
