package com.furiusmax.prismengine.core;

import com.google.gson.*;
import com.furiusmax.prismengine.core.PrismDefinition.*;
import java.util.*;

/**
 * Strict {@code .prism} reader
 * <p>
 * Every error names the offending field, so a file can be fixed (by hand or by a model) without guessing
 */
public final class PrismParser {
    private PrismParser() {}

    /**
     * Parses and validates the contents of a file
     *
     * @param text raw JSON of the {@code .prism} file
     * @return the validated definition
     * @throws IllegalArgumentException if the JSON is malformed or a field is invalid
     */
    public static PrismDefinition parse(String text) {
        JsonElement root;
        try {
            root = JsonParser.parseString(text);
        } catch (JsonParseException e) {
            throw new IllegalArgumentException("Malformed JSON: " + e.getMessage());
        }
        JsonObject o = object(root, "root");
        keys(o, "root", "format", "duration", "loop", "anchor", "layers", "bind", "hit", "react");
        if (number(o, "format", 0, 1, 1, "") != 1) fail("format", "is required and must currently be 1");
        float duration = number(o, "duration", 1, 0.05f, 600, "");
        boolean loop = false;
        if (o.has("loop")) {
            JsonElement l = o.get("loop");
            if (!l.isJsonPrimitive() || !l.getAsJsonPrimitive().isBoolean()) fail("loop", "must be true or false");
            loop = l.getAsBoolean();
        }

        JsonObject a = o.has("anchor") ? object(o.get("anchor"), "anchor") : new JsonObject();
        keys(a, "anchor", "type", "side", "offset", "motion", "firstPersonOffset", "firstPersonScale", "lock");
        Anchor anchor = new Anchor(
                choice(a, "type", AnchorType.WORLD, "anchor."),
                choice(a, "side", Side.MAIN, "anchor."),
                vector(a, "offset", "anchor.", 0, 0, 0),
                vector(a, "motion", "anchor.", 0, 0, 0),
                vector(a, "firstPersonOffset", "anchor.", 0.36f, -0.28f, -0.65f),
                number(a, "firstPersonScale", 0.4f, 0.01f, 4, "anchor."),
                flag(a, "lock", "anchor."));

        if (!o.has("layers") || !o.get("layers").isJsonArray()) fail("layers", "missing list of layers");
        JsonArray array = o.getAsJsonArray("layers");
        if (array.isEmpty() || array.size() > 24) fail("layers", "must have between 1 and 24 layers");
        List<Layer> layers = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) layers.add(layer(array.get(i), "layers[" + i + "]"));
        return new PrismDefinition(duration, loop, anchor, List.copyOf(layers), bind(o, anchor), hit(o), react(o));
    }

    private static Layer layer(JsonElement element, String path) {
        JsonObject o = object(element, path);
        String p = path + ".";
        Type type = choice(o, "type", Type.SPRITES, p);
        String common = type == Type.SOUND || type == Type.SHAKE || type == Type.FLASH || type == Type.LIGHT
                || type == Type.DISTORT || type == Type.CAMERA || type == Type.FORCE
                ? "type at start stop clips curves position orient ground "
                : type == Type.DOMAIN ? "type at start stop clips curves color colorStops position orient ground "
                : type == Type.DEBRIS ? "type at start stop clips curves position orient ground "
                : type == Type.FOG ? "type at start stop clips curves color colorStops position orient ground "
                : type == Type.SCREEN ? "type shader start stop clips life range "
                : type == Type.TIME ? "type at start stop clips life position orient ground "
                : type == Type.SHATTER ? "type at start stop clips curves color colorStops position orient ground "
                : "type material shader at start stop clips curves color colorStops glow glowRadius position orient ground ";
        String own = switch (type) {
            case SPRITES -> "space rate burst bursts life spread velocity velocityRandom acceleration size ring radial orbit drag "
                    + "collide bounce onHit onDeath frames fps randomFrame model face rotation tumble randomRotation solid "
                    + "from turbulence turbulenceScale attract minSpeed soft lifeMin sizeRandom colorRandom pushable shape";
            case TRAIL -> "life width";
            case BEAM -> "width to aim length segments jitter flicker strands";
            case MESH -> "shape radius height width spin scroll tile facing";
            case SCAN -> "life radius width grid";
            case SOUND -> "sound volume pitch pitchRandom range";
            case SHAKE -> "strength frequency range life";
            case FLASH -> "color colorStops range life";
            case LIGHT -> "color colorStops radius intensity flicker follow";
            case DISTORT -> "mode radius life strength thickness";
            case BLADE -> "life base tip swing";
            case GHOST -> "life interval minSpeed rim";
            case FOG -> "fill radius height density softness noise noiseScale drift emission fade";
            case MARK -> "radius grow life fade blend spin randomRotation cone on except" + " depth inside";
            case CAMERA -> "fov roll hitstop who life range";
            case FORCE -> "range angle speed strength lift hold recover";
            case DOMAIN -> "radius grow life fade onEnd";
            case SCREEN -> "";
            case TIME -> "radius factor";
            case SHATTER -> "entity obj style hold life speed scale distance hide onEnd";
            case DEBRIS -> "onHit onEnd count radius height life gather drop release speed spin size";
            case CREATURE -> "onHit onEnd count entity obj skin path life gather disperse speed radius height scale size";
        };
        keys(o, path, (common + own).split(" "));
        String fallback = switch (type) {
            case SPRITES -> "prismengine:glow";
            case TRAIL, BEAM -> "prismengine:beam";
            case MESH -> "prismengine:energy";
            case BLADE -> "prismengine:beam";
            case GHOST -> "prismengine:white";
            case MARK -> "prismengine:burn";
            case DOMAIN, DEBRIS, CREATURE, SHATTER -> "prismengine:glow";
            case TIME, SCREEN, SCAN, SOUND, SHAKE, FLASH, LIGHT, DISTORT, FOG, CAMERA, FORCE -> "prismengine:glow";
        };
        // Models are drawn with their own shading unless a texture is given
        if (o.has("model")) fallback = "prismengine:white";
        String material = o.has("material") ? string(o, "material", p) : fallback;
        if (!material.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) fail(p + "material", "use the lowercase \"modid:name\" format");
        String shader = o.has("shader") ? string(o, "shader", p) : null;
        if (shader != null && !shader.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) fail(p + "shader", "use the lowercase \"modid:name\" format");
        if (type == Type.MARK && o.has("radius")) {
            for (float radius : numbers(o.get("radius"), p + "radius", 2)) {
                if (radius < 0 || radius > 16) fail(p + "radius", "must be between 0 and 16");
            }
        }
        float rate = number(o, "rate", 0, 0, 2000, p);
        int burst = (int) number(o, "burst", 0, 0, 2000, p);
        float[][] bursts = rows(o, "bursts", p, 32);
        for (float[] marker : bursts) {
            if (marker[0] < 0 || marker[0] > 600) fail(p + "bursts", "time must be between 0 and 600");
            if (marker[1] < 1 || marker[1] > 2000) fail(p + "bursts", "count must be between 1 and 2000");
        }
        if (type == Type.SPRITES && rate == 0 && burst == 0 && bursts.length == 0) {
            fail(path, "needs a rate, burst or bursts greater than 0");
        }
        if ((type == Type.DOMAIN || type == Type.DEBRIS || type == Type.CREATURE) && o.has("radius")) {
            for (float radius : numbers(o.get("radius"), p + "radius", 2)) {
                if (radius < 0 || radius > 48) fail(p + "radius", "must be between 0 and 48");
            }
        }
        float[] size = type == Type.CREATURE ? new float[] {0.16f, 0.16f}
                : type == Type.DEBRIS ? new float[] {0.35f, 0.9f} : new float[] {0.2f, 0};
        if (o.has("size")) size = numbers(o.get("size"), p + "size", 2);
        int[] colors = switch (type) {
            case FLASH -> new int[] {0xB0FFFFFF, 0x00FFFFFF};
            case LIGHT -> new int[] {0xFFFFA040};
            case FOG -> new int[] {0xFFC4CCD8};
            case MARK -> new int[] {0xE6140C08};
            case DOMAIN -> new int[] {0xFF9B5CFF};
            case SHATTER -> new int[] {0xFFA8E0FF};
            case CREATURE -> new int[] {0xFFFFF2C0, 0xFFFF8A20, 0xFFD02808};
            default -> new int[] {0xFFFFFFFF, 0x00FFFFFF};
        };
        if (o.has("color")) colors = colors(o.get("color"), p + "color");
        if (o.has("colorStops")) colors = Gradient.resample(colors, stops(o, p, colors.length));
        Space space = choice(o, "space", Space.LOCAL, p);
        float start = number(o, "start", 0, 0, 600, p);
        float stop = number(o, "stop", 600, 0, 600, p);
        if (stop <= start) fail(p + "stop", "must be greater than start");
        float orbit = number(o, "orbit", 0, -1440, 1440, p);
        if (orbit != 0 && space == Space.WORLD) fail(p + "orbit", "only works with space \"local\"");
        float life = type == Type.SHAKE ? 0.4f : type == Type.FLASH ? 0.3f : type == Type.DISTORT ? 0.6f
                : type == Type.BLADE ? 0.25f : type == Type.GHOST ? 0.4f : type == Type.MARK ? 8
                : type == Type.CAMERA ? 0.35f : type == Type.DOMAIN ? 10 : type == Type.DEBRIS ? 5
                : type == Type.CREATURE ? 7 : type == Type.SHATTER ? 3.5f : type == Type.TIME ? 4 : 1;
        life = number(o, "life", life, 0.05f, 30, p);
        return new Layer(material, shader, space, rate, burst, life,
                vector(o, "position", p, 0, 0, 0), number(o, "spread", 0, 0, 32, p),
                vector(o, "velocity", p, 0, 0, 0), number(o, "velocityRandom", 0, 0, 64, p),
                vector(o, "acceleration", p, 0, 0, 0), size, colors,
                choice(o, "at", type == Type.MARK ? At.FEET : At.ANCHOR, p), clips(o, p, start, stop), bursts, curves(o, p),
                number(o, "ring", 0, 0, 32, p), number(o, "radial", 0, -64, 64, p), orbit,
                type, number(o, "glow", 0, 0, 4, p), choice(o, "glowRadius", GlowRadius.NORMAL, p), extra(o, p, type),
                choice(o, "orient", Orient.NONE, p), number(o, "drag", 0, 0, 20, p), flag(o, "ground", p),
                type.summoned() ? fx(new JsonObject(), p, Type.SPRITES) : fx(o, p, type), type.summoned() ? physics(new JsonObject(), p, space) : physics(o, p, space), art(o, p),
                body(o, p, space, type), fog(o, p), impact(o, p, type), grand(o, p, type, life));
    }

    private static Grand grand(JsonObject o, String p, Type type, float life) {
        if (type == Type.SCREEN && !o.has("shader")) fail(p + "shader", "a screen layer needs a screen shader");
        String onHit = o.has("onHit") ? string(o, "onHit", p) : null, onEnd = o.has("onEnd") ? string(o, "onEnd", p) : null;
        if (onHit != null) requireId(onHit, p + "onHit");
        if (onEnd != null) requireId(onEnd, p + "onEnd");
        if (type == Type.DOMAIN) {
            return new Grand(0, null, false, false, Path.STAY, Release.FALL, 0, 0, 0, 1, null, onEnd, Style.ICE, false);
        }
        if (type == Type.TIME) {
            return new Grand(0, null, false, false, Path.STAY, Release.FALL, 0, 0,
                    number(o, "factor", 0, 0, 1, p), 1, null, null, Style.ICE, false);
        }
        if (type == Type.SHATTER) {
            boolean obj = o.has("obj");
            String source = obj ? string(o, "obj", p) : o.has("entity") ? string(o, "entity", p) : "target";
            if (obj || !source.equals("self") && !source.equals("target")) requireId(source, p + (obj ? "obj" : "entity"));
            return new Grand(0, source, obj, false, Path.STAY, Release.BURST, number(o, "hold", 0.8f, 0, 10, p),
                    number(o, "distance", 3, 0, 32, p), number(o, "speed", 5, 0, 32, p),
                    number(o, "scale", 1, 0.05f, 6, p), null, onEnd, choice(o, "style", Style.ICE, p), flag(o, "hide", p));
        }
        if (type != Type.CREATURE && type != Type.DEBRIS) return null;
        boolean creature = type == Type.CREATURE;
        int count = (int) number(o, "count", creature ? 1400 : 40, creature ? 100 : 1, creature ? 4000 : 160, p);
        float end = creature ? number(o, "disperse", 1.2f, 0.05f, 10, p)
                : number(o, "drop", Math.max(0, life - 1.4f), 0, 30, p);
        if (o.has("entity") && o.has("obj")) fail(p + "obj", "use either entity or obj");
        boolean obj = o.has("obj");
        String source = obj ? string(o, "obj", p) : o.has("entity") ? string(o, "entity", p) : "minecraft:wolf";
        if (obj || !source.equals("self") && !source.equals("target")) requireId(source, p + (obj ? "obj" : "entity"));
        return new Grand(count, source, obj, flag(o, "skin", p), choice(o, "path", Path.FORWARD, p),
                choice(o, "release", Release.FALL, p), number(o, "gather", creature ? 1.2f : 1, 0.05f, 10, p), end,
                number(o, "speed", creature ? 7 : 18, 0, 64, p), number(o, "scale", 1, 0.05f, 6, p), onHit, onEnd, Style.ICE, false);
    }

    /** @return whether "shape" names the geometry of a mesh, sprites take an object instead */
    private static boolean named(JsonObject o) {
        return o.has("shape") && o.get("shape").isJsonPrimitive();
    }

    private static Silhouette shape(JsonObject o, String p) {
        if (!o.has("shape") || !o.get("shape").isJsonObject()) return null;
        JsonObject shape = o.getAsJsonObject("shape");
        String at = p + "shape.";
        keys(shape, p + "shape", "text", "image", "width", "write");
        String text = shape.has("text") ? string(shape, "text", at) : null;
        String image = shape.has("image") ? string(shape, "image", at) : null;
        if (text == null == (image == null)) fail(p + "shape", "needs either text or image");
        if (image != null) requireId(image, at + "image");
        if (text != null && text.length() > 32) fail(at + "text", "up to 32 characters");
        return new Silhouette(text, image, number(shape, "width", 4, 0.1f, 32, at), number(shape, "write", 0, 0, 30, at));
    }

    private static Impact impact(JsonObject o, String p, Type type) {
        boolean near = false, additive = false;
        if (o.has("who")) {
            String who = string(o, "who", p);
            if (!who.equals("self") && !who.equals("near")) fail(p + "who", "use \"self\" or \"near\"");
            near = who.equals("near");
        }
        if (o.has("blend")) {
            String blend = string(o, "blend", p);
            if (!blend.equals("normal") && !blend.equals("add")) fail(p + "blend", "use \"normal\" or \"add\"");
            additive = blend.equals("add");
        }
        boolean mark = type == Type.MARK, domain = type == Type.DOMAIN;
        return new Impact(number(o, "fov", 0, -40, 40, p), number(o, "roll", 0, -15, 15, p),
                number(o, "hitstop", 0, 0, 0.25f, p), near,
                mark ? number(o, "grow", 0.15f, 0, 10, p) : domain ? number(o, "grow", 0.8f, 0.05f, 10, p) : 0,
                mark ? number(o, "fade", 2, 0, 30, p) : domain ? number(o, "fade", 1.2f, 0.05f, 10, p) : 0, additive,
                o.has("cone") ? numbers(o.get("cone"), p + "cone", 2) : null,
                mark ? surfaces(o, p) : List.of(), mark ? number(o, "depth", 0, 0, 16, p) : 0,
                mark ? choice(o, "inside", Inside.VOID, p) : Inside.VOID);
    }

    private static Body body(JsonObject o, String p, Space space, Type type) {
        boolean fromBody = false, fromBurn = false;
        if (o.has("from")) {
            String from = string(o, "from", p);
            if (!from.equals("point") && !from.equals("body") && !from.equals("burn")) {
                fail(p + "from", "use \"point\", \"body\" or \"burn\"");
            }
            fromBody = from.equals("body");
            fromBurn = from.equals("burn");
        }
        if ((fromBody || fromBurn) && space != Space.WORLD) fail(p + "from", "it needs space \"world\"");
        boolean swing = !o.has("swing") || flag(o, "swing", p);
        float[] base = o.has("base") ? numbers(o.get("base"), p + "base", 2) : new float[] {5, 5};
        float[] tip = o.has("tip") ? numbers(o.get("tip"), p + "tip", 2) : new float[] {15, 15};
        int[] tints = null;
        if (o.has("colorRandom")) {
            tints = colors(o.get("colorRandom"), p + "colorRandom");
            if (tints.length < 2) fail(p + "colorRandom", "needs at least 2 colors to pick between");
        }
        float life = number(o, "life", 1, 0.05f, 30, p);
        float lifeMin = number(o, "lifeMin", 0, 0, 30, p);
        if (lifeMin > life) fail(p + "lifeMin", "cannot be longer than life");
        return new Body(fromBody, number(o, "turbulence", 0, 0, 64, p), number(o, "turbulenceScale", 1, 0.1f, 16, p),
                number(o, "attract", 0, -64, 64, p), number(o, "interval", 0.08f, 0.03f, 2, p),
                number(o, "minSpeed", type == Type.GHOST ? 1 : 0, 0, 100, p), number(o, "rim", 0.6f, 0, 1, p), base, tip, swing,
                fromBurn, lifeMin, number(o, "sizeRandom", 0, 0, 1, p), tints,
                !o.has("pushable") || flag(o, "pushable", p), shape(o, p));
    }

    private static float[] stops(JsonObject o, String p, int count) {
        if (!o.has("color")) fail(p + "colorStops", "needs color");
        float[] stops = numbers(o.get("colorStops"), p + "colorStops", count);
        for (int i = 0; i < count; i++) {
            if (stops[i] < 0 || stops[i] > 1 || i > 0 && stops[i] < stops[i - 1]) {
                fail(p + "colorStops", "must go from 0 to 1 in order");
            }
        }
        return stops;
    }

    private static Fog fog(JsonObject o, String p) {
        return new Fog(choice(o, "fill", Volume.SPHERE, p), number(o, "density", 0.8f, 0, 8, p),
                number(o, "softness", 0.5f, 0, 1, p), number(o, "noise", 0.6f, 0, 1, p),
                number(o, "noiseScale", 1.5f, 0.1f, 32, p), vector(o, "drift", p, 0, 0.2f, 0),
                number(o, "emission", 0, 0, 1, p), number(o, "fade", 0.6f, 0, 10, p));
    }

    private static Art art(JsonObject o, String p) {
        int columns = 1, rows = 1;
        if (o.has("frames")) {
            float[] frames = numbers(o.get("frames"), p + "frames", 2);
            columns = (int) frames[0];
            rows = (int) frames[1];
            if (columns < 1 || rows < 1 || columns * rows > 256) {
                fail(p + "frames", "use [columns, rows] with up to 256 frames in total");
            }
        }
        String model = o.has("model") ? string(o, "model", p) : null;
        if (model != null) requireId(model, p + "model");
        return new Art(columns, rows, number(o, "fps", 0, 0, 120, p), flag(o, "randomFrame", p), model,
                choice(o, "face", Face.NONE, p), vector(o, "rotation", p, 0, 0, 0), vector(o, "tumble", p, 0, 0, 0),
                number(o, "randomRotation", 0, 0, 180, p), flag(o, "solid", p), number(o, "soft", 0, 0, 4, p));
    }

    private static Fx fx(JsonObject o, String p, Type type) {
        String sound = o.has("sound") ? string(o, "sound", p) : null;
        if (type == Type.SOUND && sound == null) fail(p + "sound", "is required, for example \"minecraft:entity.blaze.shoot\"");
        if (sound != null) requireId(sound, p + "sound");
        return new Fx(sound, number(o, "volume", 1, 0, 4, p), number(o, "pitch", 1, 0.5f, 2, p),
                number(o, "range", type == Type.SOUND ? 24 : type == Type.FORCE ? 7 : 16, 1, 256, p), strength(o, p, type),
                number(o, "frequency", 14, 1, 40, p), number(o, "intensity", 1, 0, 4, p),
                (int) number(o, "follow", -1, -1, 15, p), choice(o, "mode", Warp.WAVE, p), number(o, "pitchRandom", 0, 0, 0.5f, p), number(o, "angle", 32, 1, 180, p),
                number(o, "speed", 30, 1, 100, p), number(o, "lift", 0.3f, -4, 4, p),
                number(o, "hold", 0.9f, 0, 5, p), number(o, "recover", 3.5f, 0.1f, 10, p));
    }

    private static float strength(JsonObject o, String p, Type type) {
        return switch (type) {
            case DISTORT -> number(o, "strength", 0.6f, 0, 3, p);
            case FORCE -> number(o, "strength", 1.8f, 0, 8, p);
            default -> number(o, "strength", 1.5f, 0, 15, p);
        };
    }

    private static Physics physics(JsonObject o, String p, Space space) {
        String onHit = o.has("onHit") ? string(o, "onHit", p) : null;
        String onDeath = o.has("onDeath") ? string(o, "onDeath", p) : null;
        if (onHit != null) requireId(onHit, p + "onHit");
        if (onDeath != null) requireId(onDeath, p + "onDeath");
        Collide collide = choice(o, "collide", onHit != null ? Collide.DIE : Collide.NONE, p);
        if (onHit != null && collide == Collide.NONE) fail(p + "onHit", "needs collide \"bounce\", \"stop\" or \"die\"");
        Physics physics = new Physics(collide, number(o, "bounce", 0.5f, 0, 1, p), onHit, onDeath);
        if (physics.active() && space != Space.WORLD) fail(p + "collide", "collisions and events need space \"world\"");
        return physics;
    }

    private static void requireId(String id, String path) {
        if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) fail(path, "use the lowercase \"modid:name\" format");
    }

    private static Hit hit(JsonObject root) {
        if (!root.has("hit")) return null;
        JsonObject o = object(root.get("hit"), "hit");
        keys(o, "hit", "prism", "shader", "range", "angle", "speed", "time");
        if (!o.has("prism")) fail("hit.prism", "is required");
        String prism = string(o, "prism", "hit.");
        String shader = o.has("shader") ? string(o, "shader", "hit.") : null;
        for (String id : new String[] {prism, shader}) {
            if (id != null && !id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) fail("hit", "use the lowercase \"modid:name\" format");
        }
        return new Hit(prism, shader, number(o, "range", 7, 0.5f, 32, "hit."), number(o, "angle", 30, 1, 180, "hit."),
                number(o, "speed", 14, 1, 128, "hit."), number(o, "time", 3, 0.1f, 30, "hit."));
    }

    private static React react(JsonObject root) {
        if (!root.has("react")) return null;
        JsonObject o = object(root.get("react"), "react");
        keys(o, "react", "at", "range", "angle", "speed", "max", "rules");
        if (!o.has("rules") || !o.get("rules").isJsonArray()) fail("react.rules", "must be a list of rules");
        JsonArray array = o.getAsJsonArray("rules");
        if (array.isEmpty() || array.size() > 16) fail("react.rules", "needs between 1 and 16 rules");
        List<Rule> rules = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            String p = "react.rules[" + i + "].";
            JsonObject rule = object(array.get(i), "react.rules[" + i + "]");
            keys(rule, "react.rules[" + i + "]", "on", "prism", "sound", "volume", "pitch", "char", "gap");
            if (!rule.has("on")) fail(p + "on", "is required, for example \"water\" or \"#minecraft:snow\"");
            List<String> targets = targets(rule.get("on"), p + "on");
            if (!rule.has("prism")) fail(p + "prism", "is required");
            String prism = string(rule, "prism", p);
            requireId(prism, p + "prism");
            String sound = rule.has("sound") ? string(rule, "sound", p) : null;
            if (sound != null) requireId(sound, p + "sound");
            rules.add(new Rule(targets, prism, sound, number(rule, "volume", 0.7f, 0, 4, p),
                    number(rule, "pitch", 1, 0.5f, 2, p), number(rule, "char", 0, 0, 60, p), number(rule, "gap", 0, 0, 8, p)));
        }
        return new React(number(o, "at", 0, 0, 600, "react."), number(o, "range", 7, 0.5f, 24, "react."),
                number(o, "angle", 28, 1, 90, "react."), number(o, "speed", 14, 1, 128, "react."),
                (int) number(o, "max", 18, 1, 48, "react."), List.copyOf(rules));
    }

    /** @return the blocks a mark keeps to, those it avoids carrying a leading {@code !} */
    private static List<String> surfaces(JsonObject o, String p) {
        List<String> surfaces = new ArrayList<>();
        if (o.has("on")) surfaces.addAll(targets(o.get("on"), p + "on"));
        if (o.has("except")) for (String target : targets(o.get("except"), p + "except")) surfaces.add("!" + target);
        return List.copyOf(surfaces);
    }

    /** @return the blocks named by a text or a list of texts */
    private static List<String> targets(JsonElement element, String path) {
        JsonArray array = new JsonArray();
        if (element.isJsonArray()) array = element.getAsJsonArray();
        else array.add(element);
        List<String> targets = new ArrayList<>();
        for (JsonElement e : array) {
            String target = e.isJsonPrimitive() ? e.getAsString() : "";
            if (!target.matches("water|lava|#?[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                fail(path, "use \"water\", \"lava\", a block id or a #tag");
            }
            targets.add(target);
        }
        return List.copyOf(targets);
    }

    private static boolean flag(JsonObject o, String key, String prefix) {
        if (!o.has(key)) return false;
        JsonElement e = o.get(key);
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) fail(prefix + key, "must be true or false");
        return e.getAsBoolean();
    }

    private static Bind bind(JsonObject root, Anchor anchor) {
        if (!root.has("bind")) return null;
        JsonObject o = object(root.get("bind"), "bind");
        keys(o, "bind", "hold", "items", "auto");
        if (anchor.type() != AnchorType.HAND) fail("bind", "only works with anchor.type \"hand\"");
        List<String> items = new ArrayList<>();
        if (o.has("items")) {
            if (!o.get("items").isJsonArray()) fail("bind.items", "must be a list");
            for (JsonElement e : o.getAsJsonArray("items")) {
                String id = e.isJsonPrimitive() ? e.getAsString() : "";
                if (!id.matches("#?[a-z0-9_.-]+:[a-z0-9_./-]+")) fail("bind.items", "use \"modid:item\" or \"#modid:tag\"");
                items.add(id);
            }
        }
        boolean auto = true;
        if (o.has("auto")) {
            JsonElement e = o.get("auto");
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) fail("bind.auto", "must be true or false");
            auto = e.getAsBoolean();
        }
        return new Bind(choice(o, "hold", Hold.ALWAYS, "bind."), List.copyOf(items), auto);
    }

    private static float[][] rows(JsonObject o, String key, String prefix, int max) {
        if (!o.has(key)) return new float[0][];
        if (!o.get(key).isJsonArray() || o.getAsJsonArray(key).size() > max) {
            fail(prefix + key, "must be a list of up to " + max + " pairs");
        }
        JsonArray array = o.getAsJsonArray(key);
        float[][] out = new float[array.size()][];
        for (int i = 0; i < out.length; i++) out[i] = numbers(array.get(i), prefix + key + "[" + i + "]", 2);
        return out;
    }

    private static float[][] clips(JsonObject o, String p, float start, float stop) {
        if (!o.has("clips")) return new float[][] {{start, stop}};
        if (o.has("start") || o.has("stop")) fail(p + "clips", "use either clips or start/stop");
        float[][] clips = rows(o, "clips", p, 16);
        if (clips.length == 0) fail(p + "clips", "needs at least one clip");
        for (float[] clip : clips) {
            if (clip[0] < 0 || clip[1] <= clip[0]) fail(p + "clips", "each clip needs 0 <= start < stop");
        }
        return clips;
    }

    private static Map<Channel, Curve> curves(JsonObject o, String p) {
        Map<Channel, Curve> out = new EnumMap<>(Channel.class);
        if (!o.has("curves")) return out;
        JsonObject curves = object(o.get("curves"), p + "curves");
        keys(curves, p + "curves", "rate", "speed", "size", "alpha", "x", "y", "z");
        for (var entry : curves.entrySet()) {
            String path = p + "curves." + entry.getKey();
            Channel channel = Channel.valueOf(entry.getKey().toUpperCase(Locale.ROOT));
            if (!entry.getValue().isJsonArray()) fail(path, "must be a list of keys");
            JsonArray keys = entry.getValue().getAsJsonArray();
            if (keys.isEmpty() || keys.size() > 32) fail(path, "must have between 1 and 32 keys");
            float[] times = new float[keys.size()], values = new float[keys.size()];
            Curve.Ease[] eases = new Curve.Ease[keys.size()];
            for (int i = 0; i < keys.size(); i++) {
                String at = path + "[" + i + "]";
                if (!keys.get(i).isJsonArray() || keys.get(i).getAsJsonArray().size() < 2
                        || keys.get(i).getAsJsonArray().size() > 3) fail(at, "use [time, value] or [time, value, ease]");
                JsonArray key = keys.get(i).getAsJsonArray();
                times[i] = value(key.get(0), at);
                values[i] = value(key.get(1), at);
                eases[i] = Curve.Ease.LINEAR;
                if (key.size() == 3) {
                    String ease = key.get(2).isJsonPrimitive() ? key.get(2).getAsString() : "";
                    switch (ease) {
                        case "linear" -> eases[i] = Curve.Ease.LINEAR;
                        case "smooth" -> eases[i] = Curve.Ease.SMOOTH;
                        case "step" -> eases[i] = Curve.Ease.STEP;
                        default -> fail(at, "ease must be linear, smooth or step");
                    }
                }
                if (i > 0 && times[i] < times[i - 1]) fail(at, "keys must be sorted by time");
                boolean offset = channel.neutral() == 0;
                if (values[i] < (offset ? -64 : 0) || values[i] > (offset ? 64 : 10)) {
                    fail(at, offset ? "value must be between -64 and 64" : "value must be between 0 and 10");
                }
            }
            out.put(channel, new Curve(times, values, eases));
        }
        return out;
    }

    private static Extra extra(JsonObject o, String p, Type type) {
        boolean scan = type == Type.SCAN, light = type == Type.LIGHT, distort = type == Type.DISTORT;
        return new Extra(
                distort ? new float[] {number(o, "thickness", 0.35f, 0.05f, 1, p), 0}
                        : o.has("width") ? numbers(o.get("width"), p + "width", 2)
                        : scan ? new float[] {3, 6}
                        // A lens closes at the edge of its picture unless told otherwise
                        : named(o) && "lens".equals(o.get("shape").getAsString()) ? new float[] {1, 1}
                        : named(o) && "band".equals(o.get("shape").getAsString()) ? new float[] {0.75f, 0.75f}
                        : new float[] {0.15f, 0},
                vector(o, "to", p, 0, 3, 0), choice(o, "aim", Aim.OFFSET, p),
                number(o, "length", 12, 0.1f, 64, p),
                (int) number(o, "segments", 16, 2, 64, p),
                number(o, "jitter", 0.25f, 0, 8, p),
                number(o, "flicker", light ? 0 : 20, 0, 60, p),
                (int) number(o, "strands", 1, 1, 6, p),
                type == Type.SPRITES ? Shape.RING : choice(o, "shape", Shape.RING, p),
                o.has("radius") ? numbers(o.get("radius"), p + "radius", 2)
                        : scan ? new float[] {0.5f, 24} : light ? new float[] {6, 6}
                        : distort ? new float[] {0.5f, 6} : type == Type.DOMAIN ? new float[] {12, 12}
                        : type == Type.DEBRIS ? new float[] {1.5f, 5} : type == Type.CREATURE ? new float[] {5, 5}
                        : type == Type.TIME ? new float[] {6, 6}
                        : type == Type.MARK ? new float[] {1.5f, 1.5f} : type == Type.FOG ? new float[] {3, 3} : new float[] {1, 1},
                number(o, "height", type == Type.FOG ? 3 : type == Type.DEBRIS ? 2.5f
                        : type == Type.CREATURE ? 2.5f : 2, 0, 64, p),
                number(o, "spin", type == Type.DEBRIS ? 45 : 0, -1440, 1440, p),
                number(o, "scroll", 0, -16, 16, p),
                number(o, "tile", 2, 1, 32, p),
                number(o, "grid", 1, 0, 2, p),
                choice(o, "facing", Facing.FIXED, p));
    }

    private static int[] colors(JsonElement e, String path) {
        if (!e.isJsonArray() || e.getAsJsonArray().isEmpty() || e.getAsJsonArray().size() > 8)
            fail(path, "must be a list of 1 to 8 colors");
        JsonArray a = e.getAsJsonArray();
        int[] out = new int[a.size()];
        for (int i = 0; i < out.length; i++) {
            String s = a.get(i).isJsonPrimitive() ? a.get(i).getAsString() : "";
            if (!s.matches("#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})")) fail(path + "[" + i + "]", "use #RRGGBB or #RRGGBBAA");
            int rgb = Integer.parseInt(s.substring(1, 7), 16);
            int alpha = s.length() == 9 ? Integer.parseInt(s.substring(7), 16) : 255;
            out[i] = alpha << 24 | rgb;
        }
        return out;
    }

    private static void fail(String path, String message) {
        throw new IllegalArgumentException(path + ": " + message);
    }

    private static JsonObject object(JsonElement e, String path) {
        if (!e.isJsonObject()) fail(path, "must be an object { }");
        return e.getAsJsonObject();
    }

    private static void keys(JsonObject o, String path, String... allowed) {
        for (String key : o.keySet())
            if (!Arrays.asList(allowed).contains(key))
                fail(path, "unknown field \"" + key + "\". Valid: " + String.join(", ", allowed));
    }

    private static String string(JsonObject o, String key, String prefix) {
        JsonElement e = o.get(key);
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) fail(prefix + key, "must be a string");
        return e.getAsString();
    }

    private static float value(JsonElement e, String path) {
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) fail(path, "must be a number");
        float f = e.getAsFloat();
        if (!Float.isFinite(f)) fail(path, "number out of range");
        return f;
    }

    private static float number(JsonObject o, String key, float def, float min, float max, String prefix) {
        if (!o.has(key)) return def;
        float f = value(o.get(key), prefix + key);
        if (f < min || f > max) fail(prefix + key, "must be between " + min + " and " + max);
        return f;
    }

    private static float[] numbers(JsonElement e, String path, int length) {
        if (!e.isJsonArray() || e.getAsJsonArray().size() != length) fail(path, "must have " + length + " numbers");
        float[] out = new float[length];
        for (int i = 0; i < length; i++) out[i] = value(e.getAsJsonArray().get(i), path + "[" + i + "]");
        return out;
    }

    private static float[] vector(JsonObject o, String key, String prefix, float x, float y, float z) {
        return o.has(key) ? numbers(o.get(key), prefix + key, 3) : new float[] {x, y, z};
    }

    private static <E extends Enum<E>> E choice(JsonObject o, String key, E def, String prefix) {
        if (!o.has(key)) return def;
        String s = string(o, key, prefix);
        for (E e : def.getDeclaringClass().getEnumConstants())
            if (e.name().equalsIgnoreCase(s)) return e;
        fail(prefix + key, "invalid value \"" + s + "\"");
        return def;
    }
}
