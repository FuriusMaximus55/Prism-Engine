package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.client.PrismLibrary;
import com.furiusmax.prismengine.core.shader.ShaderGraph;
import com.furiusmax.prismengine.core.EditorDocument;
import com.furiusmax.prismengine.core.ModelMesh;
import com.furiusmax.prismengine.core.Gradient;
import com.google.gson.*;
import java.util.*;
import com.furiusmax.prismengine.client.shader.UserTextures;
import net.minecraft.resources.ResourceLocation;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Right panel: properties of the selection, grouped in collapsible sections
 */
final class InspectorPanel {
    private enum Kind { NUMBER, VECTOR, PAIR, CHOICE, MATERIAL, BOOL, TEXT }

    /**
     * One editable property
     *
     * @param options values of a choice as {@code value:description}, separated by {@code |}
     */
    private record Field(String path, String label, Kind kind, double def, double step, String options, String help) {}

    private final PrismEditorScreen editor;
    private final EditorUi ui;
    /** Titles of the expanded sections, everything starts collapsed */
    final Set<String> open = new LinkedHashSet<>();
    private int scroll, maxScroll;

    InspectorPanel(PrismEditorScreen editor, EditorUi ui) {
        this.editor = editor;
        this.ui = ui;
    }

    void selectionChanged() {
        scroll = 0;
    }

    void scroll(double amount) {
        scroll = Math.max(0, Math.min(maxScroll, scroll - (int) (amount * ROW * 2)));
    }

    void draw(int panel, int top, int width, int bottom, double zoom) {
        ui.g.fill(panel, top, panel + width, bottom, PANEL);
        int y = top + 4 - scroll;
        ui.g.enableScissor((int) (panel * zoom), (int) (top * zoom), (int) Math.ceil((panel + width) * zoom),
                (int) (bottom * zoom));
        int first = ui.zones.size();
        y = !editor.group().isEmpty() ? group(panel, y)
                : editor.selected() < 0 ? effect(panel, y, width) : layer(panel, y, width);
        ui.g.disableScissor();

        int visible = bottom - top, content = y + scroll - top + 4;
        maxScroll = Math.max(0, content - visible);
        scroll = Math.min(scroll, maxScroll);
        if (maxScroll > 0) {
            int thumb = Math.max(12, visible * visible / content);
            int at = top + (visible - thumb) * scroll / maxScroll;
            ui.g.fill(panel + width - 3, at, panel + width - 1, at + thumb, HOVER);
        }
        ui.clip(first, panel, top, panel + width, bottom);
    }

    private int group(int panel, int y) {
        ui.text(editor.group().size() + " layers selected", panel + 6, y + 3, ACCENT);
        y += ROW + 4;
        for (String line : new String[] {"W and drag: move them", "R and drag: scale them", "Ctrl+click: add or remove"}) {
            ui.text(line, panel + 8, y, DIM);
            y += 11;
        }
        return y;
    }

    /** Draws a section header and returns whether its content is visible */
    private boolean section(String title, int panel, int y, int width) {
        boolean expanded = open.contains(title);
        ui.g.fill(panel + 3, y, panel + width - 5, y + ROW - 1, ui.hover(panel + 3, y, width - 8, ROW - 1) ? HOVER : BOX);
        ui.chevron(panel + 8, y + 4, expanded, ACCENT);
        ui.text(title, panel + 18, y + 3, TEXT);
        ui.zone(panel + 3, y, width - 8, ROW - 1, () -> {
            if (!open.remove(title)) open.add(title);
        });
        return expanded;
    }

    private int group(String title, int panel, int y, int width, Field... fields) {
        boolean expanded = section(title, panel, y, width);
        y += ROW + 1;
        if (!expanded) return y;
        for (Field field : fields) y = row(field, panel, y, width);
        return y + 4;
    }

    private static Field number(String path, String label, double def, double step, String help) {
        return new Field(path, label, Kind.NUMBER, def, step, null, help);
    }

    private static Field vector(String path, String label, String help) {
        return new Field(path, label, Kind.VECTOR, 0, 0.02, null, help);
    }

    private static Field pair(String path, String label, double def, String help) {
        return new Field(path, label, Kind.PAIR, def, 0.01, null, help);
    }

    private static Field choice(String path, String label, String options, String help) {
        return new Field(path, label, Kind.CHOICE, 0, 0, options, help);
    }

    private static Field text(String path, String label, String help) {
        return new Field(path, label, Kind.TEXT, 0, 0, null, help);
    }

    private int effect(int panel, int y, int width) {
        ui.text("Effect settings", panel + 6, y + 3, ACCENT);
        y += ROW + 2;
        y = group("Timeline", panel, y, width,
                number("duration", "duration", 1, 0.05, "Seconds of one cycle"),
                new Field("loop", "loop", Kind.BOOL, 0, 0, null, "Start over after the duration"));
        y = group("Anchor", panel, y, width,
                choice("anchor.type", "anchor", "world:fixed place|entity:follows it|hand:follows the hand", "What the effect is attached to"),
                choice("anchor.side", "side", "main|off", "Which hand"),
                vector("anchor.offset", "offset", "Offset in blocks"),
                vector("anchor.motion", "motion", "Blocks per second, world anchor only"),
                number("anchor.firstPersonScale", "1st p. scale", 0.4, 0.01, "Size multiplier in first person"));
        JsonObject root = editor.document().root();
        if (!root.has("anchor") || !"hand".equals(string(root.getAsJsonObject("anchor"), "type", "world"))) return y;
        boolean expanded = section("Held item", panel, y, width);
        y += ROW + 1;
        return expanded ? bind(panel, y, width) : y;
    }

    private int layer(int panel, int y, int width) {
        String type = editor.layerType(editor.selected());
        ui.text("Layer " + (editor.selected() + 1), panel + 6, y + 3, ACCENT);
        y += ROW + 2;
        y = row(choice("type", "type", "sprites:particles|trail:ribbon|beam:lightning|mesh:3D shape|scan:block wave"
                        + "|sound:plays a sound|shake:shakes the camera|flash:screen flash|light:lights up blocks|distort:bends what is behind|blade:weapon trail|ghost:afterimages|fog:volumetric fog",
                "Kind of layer, changing it resets its settings"), panel, y, width) + 3;

        y = group("Transform", panel, y, width,
                choice("at", "emit from", "anchor:hand or anchor|feet|body|target:the enemy", "Point of the entity it comes out of"),
                vector("position", "position", "Offset from that point"),
                choice("orient", "orient", "none:world axes|look:where you look|flat:heading only", "With look or flat, z points forward"));

        Field material = new Field("material", "material", Kind.MATERIAL, 0, 0, null, "Texture or shader graph of the layer");
        Field glow = number("glow", "glow", 0, 0.05, "Bloom strength, 0 disables it");
        Field radius = choice("glowRadius", "glow radius", "tight|normal|wide", "How far the bloom spreads");

        switch (type) {
            case "sprites" -> {
                y = group("Look", panel, y, width, material, glow, radius,
                        pair("size", "size", 0.2, "Start and end size in blocks"));
                y = group("Emission", panel, y, width,
                        choice("space", "space", "local:moves with it|world:leaves a wake", "Whether particles stay behind when the effect moves"),
                        number("rate", "rate", 0, 1, "Particles per second"),
                        number("burst", "burst", 0, 1, "Particles spawned when each clip starts"),
                        number("life", "life", 1, 0.02, "Seconds each particle lasts"),
                        number("lifeMin", "shortest life", 0, 0.02, "Each particle lasts between this and life, 0 for all the same"),
                        number("sizeRandom", "random size", 0, 0.01, "How much each particle differs in size, from 0 to 1"),
                        number("spread", "spread", 0, 0.01, "Random offset at birth"),
                        number("ring", "ring", 0, 0.02, "Spawn on a circle of this radius"));
                y = group("Motion", panel, y, width,
                        vector("velocity", "velocity", "Initial speed, blocks per second"),
                        number("velocityRandom", "random vel.", 0, 0.05, "Random speed added to each particle"),
                        vector("acceleration", "acceleration", "Gravity or wind, always in world axes"),
                        number("drag", "drag", 0, 0.05, "Air friction, particles slow down"),
                        number("radial", "radial", 0, 0.05, "Speed away from the center of the ring"),
                        number("orbit", "orbit", 0, 2, "Degrees per second around the origin, local space only"));
                y = group("Entity and forces", panel, y, width,
                        choice("from", "born on", "point:the emitter|body:the model of the entity", "Body needs space world"),
                        number("turbulence", "turbulence", 0, 0.05, "Swirling noise, for smoke, embers and magic"),
                        number("turbulenceScale", "swirl size", 1, 0.02, "Size of the swirls in blocks"),
                        number("attract", "attract", 0, 0.05, "Pull towards the emitter, negative pushes away"),
                        number("minSpeed", "min speed", 0, 0.1, "Only emits while the entity moves this fast, blocks per second"),
                        number("soft", "soft edges", 0, 0.02, "Blocks over which particles fade where they meet a surface"));
                boolean shown = section("Model and frames", panel, y, width);
                y += ROW + 1;
                if (shown) y = art(panel, y, width);
                y = group("Collision", panel, y, width,
                        choice("collide", "collide", "none:go through blocks|bounce|stop:stick where they land|die:disappear",
                                "What particles do on blocks, needs space world"),
                        number("bounce", "bounce", 0.5, 0.01, "Speed kept after bouncing"),
                        text("onHit", "on hit", "Prism started where a particle touches a block"),
                        text("onDeath", "on death", "Prism started where a particle disappears"));
            }
            case "trail" -> {
                y = group("Look", panel, y, width, material, glow, radius,
                        pair("width", "width", 0.15, "Width at the head and at the tail"));
                y = group("Trail", panel, y, width,
                        number("life", "life", 1, 0.02, "Seconds the ribbon lasts, longer means a longer tail"));
            }
            case "blade" -> {
                y = group("Look", panel, y, width, material, glow, radius);
                y = group("Blade", panel, y, width,
                        number("life", "life", 0.25, 0.01, "Seconds the slash lasts"),
                        pair("base", "base", 5, "Start of the blade, in pixels of the item texture"),
                        pair("tip", "tip", 15, "Tip of the blade, in pixels of the item texture"),
                        new Field("swing", "only swings", Kind.BOOL, 1, 0, null, "No leaves a trail all the time"));
            }
            case "ghost" -> {
                y = group("Look", panel, y, width, material, glow, radius);
                y = group("Afterimage", panel, y, width,
                        number("life", "life", 0.4, 0.01, "Seconds each image lasts"),
                        number("interval", "interval", 0.08, 0.005, "Seconds between images"),
                        number("minSpeed", "min speed", 1, 0.1, "Blocks per second needed, 0 for always"),
                        number("rim", "rim", 0.6, 0.01, "Higher shows mostly the outline"));
            }
            case "mark" -> {
                y = group("Look", panel, y, width, material, glow, radius,
                        choice("blend", "blend", "normal:covers the ground|add:adds light, for circles", "How it mixes with the blocks"));
                y = group("Mark", panel, y, width,
                        pair("radius", "radius", 1.5, "Radius when it appears and once grown, up to 16"),
                        number("grow", "grow", 0.15, 0.01, "Seconds to reach the second radius"),
                        number("life", "life", 8, 0.1, "Seconds it stays on the ground"),
                        number("fade", "fade", 2, 0.05, "Seconds to disappear at the end"),
                        number("spin", "spin", 0, 2, "Degrees per second"),
                        number("randomRotation", "random turn", 0, 2, "Degrees it may start turned"));
                y = group("Depth", panel, y, width,
                        number("depth", "depth", 0, 0.05, "Blocks the hole seems to go down, 0 is flat"),
                        choice("inside", "inside", "void:void|lava:lava|water:water", "What is at the bottom"));
            }
            case "shatter" -> y = group("Shatter", panel, y, width,
                    text("entity", "entity", "target, self or any mob id"),
                    text("obj", "obj model", "modid:name of an OBJ, instead of an entity"),
                    choice("style", "style", "ice:ice|skin:skin|ash:ash", "What the pieces are"),
                    number("hold", "hold", 0.8, 0.02, "Seconds whole before it gives way"),
                    number("life", "life", 3.5, 0.05, "Seconds in all"),
                    number("speed", "speed", 5, 0.1, "Force of the burst"),
                    number("distance", "distance", 3, 0.05, "In front of the caster, if it is not a real entity"),
                    new Field("hide", "hide real", Kind.BOOL, 0, 0, null, "Do not draw the real entity meanwhile"),
                    text("onEnd", "on end", "Effect started when it is over"));
            case "time" -> y = group("Time", panel, y, width,
                    pair("radius", "radius", 6, "Size of the zone, the first value is used"),
                    number("factor", "speed", 0, 0.01, "0 stands still, 1 is normal"),
                    number("life", "life", 4, 0.05, "Seconds it lasts"));
            case "screen" -> y = group("Screen", panel, y, width,
                    text("shader", "shader", "modid:name of a screen shader"),
                    number("life", "life", 0.5, 0.02, "Seconds it stays on"),
                    number("range", "range", 16, 0.2, "Who sees it, in blocks"));
            case "camera" -> {
                y = group("Camera", panel, y, width,
                        number("fov", "fov", 0, 0.2, "Degrees of zoom, negative zooms in"),
                        number("roll", "roll", 0, 0.1, "Degrees the view leans"),
                        number("hitstop", "hitstop", 0, 0.002, "Seconds the picture stops, only for the caster"),
                        number("life", "life", 0.35, 0.01, "Seconds the zoom and lean last"),
                        choice("who", "who", "self:only the caster|near:everyone close", "Who sees the camera move"),
                        number("range", "range", 16, 0.2, "Distance for everyone close"));
            }
            case "domain" -> y = group("Domain", panel, y, width,
                    pair("radius", "radius", 12, "Size of the dome, the first value is used"),
                    number("life", "life", 10, 0.05, "Seconds it stands"),
                    number("grow", "grow", 0.8, 0.02, "Seconds to open"),
                    number("fade", "shatter", 1.2, 0.02, "Seconds breaking apart at the end"),
                    text("onEnd", "on burst", "Effect started when it shatters"));
            case "debris" -> y = group("Debris", panel, y, width,
                    number("count", "blocks", 40, 1, "Amount of blocks lifted"),
                    pair("radius", "radius", 3, "Nearest and farthest block taken"),
                    number("height", "height", 2.5, 0.05, "How high they float"),
                    number("life", "life", 5, 0.05, "Seconds in all"),
                    number("gather", "rise", 1, 0.02, "Seconds to lift off"),
                    text("onHit", "on landing", "Effect started when the blocks arrive"),
                    number("drop", "let go at", 3.6, 0.05, "Second they are released"),
                    choice("release", "release", "fall:fall|slam:slam|throw:throw|burst:burst", "How they are let go"),
                    number("spin", "orbit", 45, 1, "Degrees per second around the center"),
                    number("speed", "speed", 18, 0.2, "Of thrown and bursting blocks"),
                    pair("size", "size", 0.5, "Smallest and largest lump, 1 is a whole block"));
            case "creature" -> y = group("Creature", panel, y, width,
                    text("entity", "entity", "Any mob id, also of other mods, or self or target"),
                    text("obj", "obj model", "modid:name of an OBJ, instead of an entity"),
                    new Field("skin", "skin colors", Kind.BOOL, 0, 0, null, "Take the colors of the texture of the mob"),
                    choice("path", "path", "forward:forward|circle:circle|stay:stay", "How it moves"),
                    number("count", "particles", 1400, 10, "More reads sharper and costs more"),
                    number("scale", "scale", 1, 0.02, "Size of the creature"),
                    number("life", "life", 7, 0.05, "Seconds in all"),
                    number("gather", "gather", 1.2, 0.02, "Seconds to take shape"),
                    text("onHit", "on hit", "Effect started where it strikes a block or creature"),
                    text("onEnd", "on end", "Effect started when it is over"),
                    number("disperse", "disperse", 1.2, 0.02, "Seconds to come apart"),
                    number("speed", "speed", 7, 0.1, "Blocks per second"),
                    pair("radius", "circle", 5, "Radius of the circle path"),
                    number("height", "height", 2.5, 0.05, "Above the ground"),
                    pair("size", "spark", 0.16, "Size of each particle"));
            case "fog" -> {
                y = group("Volume", panel, y, width,
                        choice("fill", "shape", "sphere|box|cylinder", "Space the fog fills"),
                        pair("radius", "radius", 3, "Radius at the start and end of its clip"),
                        number("height", "height", 3, 0.05, "Box and cylinder only"),
                        number("fade", "fade", 0.6, 0.02, "Seconds to appear and to clear"));
                y = group("Fog", panel, y, width,
                        number("density", "density", 0.8, 0.01, "How much it hides"),
                        number("softness", "soft edge", 0.5, 0.01, "From 0, a hard surface, to 1"),
                        number("noise", "wisps", 0.6, 0.01, "How broken up it is, from 0 to 1"),
                        number("noiseScale", "wisp size", 1.5, 0.02, "In blocks"),
                        vector("drift", "drift", "Blocks per second the wisps move"),
                        number("emission", "emission", 0, 0.01, "0 is as dark as the surroundings, 1 shines"));
            }
            case "beam" -> {
                y = group("Look", panel, y, width, material, glow, radius,
                        pair("width", "width", 0.15, "Width at the start and end of its clip"));
                y = group("Beam", panel, y, width,
                        choice("aim", "aim", "offset:uses 'to'|look:you look, or the enemy", "Where it points"),
                        vector("to", "to", "End point relative to the start"),
                        number("length", "length", 12, 0.2, "Reach when aiming where you look"),
                        number("segments", "segments", 16, 0.3, "Pieces, more means finer zigzag"),
                        number("jitter", "jitter", 0.25, 0.01, "Zigzag amount"),
                        number("flicker", "flicker", 20, 0.5, "Shape changes per second"),
                        number("strands", "strands", 1, 0.05, "Parallel bolts"));
            }
            case "scan" -> {
                // Needs the Scene button of the viewport to be seen in the preview
                y = group("Wave", panel, y, width, glow,
                        number("life", "life", 1, 0.02, "Seconds the wave takes to reach its full size"),
                        pair("radius", "radius", 1, "Radius at the start and at the end, in blocks"),
                        pair("width", "trail", 3, "Length of the lit area behind the front, at the start and at the end"),
                        number("grid", "grid", 1, 0.02, "Strength of the block outlines, 0 for a plain wave"));
            }
            case "force" -> y = group("Force", panel, y, width,
                    number("range", "range", 7, 0.1, "Blocks the wave reaches"),
                    number("angle", "angle", 32, 1, "Half angle of the cone, in degrees"),
                    number("speed", "speed", 30, 0.5, "Blocks per second the wave advances"),
                    number("strength", "strength", 1.8, 0.05, "Blocks that particles and fog of other effects are pushed aside"),
                    number("lift", "lift", 0.3, 0.02, "Blocks they are raised"),
                    number("hold", "hold", 0.9, 0.01, "Seconds the way stays open"),
                    number("recover", "recover", 3.5, 0.05, "Seconds it takes to close again"));
            case "sound" -> y = group("Sound", panel, y, width,
                    number("pitchRandom", "random pitch", 0, 0.005, "Each play is this much higher or lower, 0 to 0.5"),
                    text("sound", "sound", "Sound event, such as minecraft:entity.blaze.shoot"),
                    number("volume", "volume", 1, 0.02, "Loudness next to the source"),
                    number("pitch", "pitch", 1, 0.01, "Lower is deeper"),
                    number("range", "range", 24, 0.5, "Blocks at which it can no longer be heard"));
            case "shake" -> y = group("Shake", panel, y, width,
                    number("strength", "strength", 1.5, 0.05, "Degrees the camera moves"),
                    number("frequency", "frequency", 14, 0.2, "Oscillations per second"),
                    number("life", "life", 0.4, 0.01, "Seconds until it dies down"),
                    number("range", "range", 16, 0.5, "Blocks at which it is no longer felt"));
            case "flash" -> y = group("Flash", panel, y, width,
                    number("life", "life", 0.3, 0.01, "Seconds the flash lasts"),
                    number("range", "range", 16, 0.5, "Blocks at which it is no longer seen"));
            case "distort" -> y = group("Distortion", panel, y, width,
                    choice("mode", "mode", "wave:expanding shockwave|heat:wavy hot air|lens:magnifies or swallows", "Kind of distortion"),
                    pair("radius", "radius", 0.5, "Radius at the start and at the end, in blocks"),
                    number("strength", "strength", 0.6, 0.01, "How much the image bends"),
                    number("thickness", "thickness", 0.35, 0.01, "Width of the ring of a wave, from 0 to 1"),
                    number("life", "life", 0.6, 0.01, "Seconds a wave takes to reach its full size"));
            case "light" -> y = group("Light", panel, y, width,
                    pair("radius", "radius", 6, "Reach at the start and end of its clip, in blocks"),
                    number("intensity", "intensity", 1, 0.02, "Brightness"),
                    number("flicker", "flicker", 0, 0.2, "Flickering like fire, 0 for a steady light"),
                    number("follow", "follow", -1, 0.05, "Particle layer that carries the light, counting from 0, -1 for none"));
            default -> {
                y = group("Look", panel, y, width, material, glow, radius,
                        number("scroll", "scroll", 0, 0.02, "Texture movement"),
                        number("tile", "tile", 2, 0.1, "Texture repetitions"));
                y = group("Shape", panel, y, width,
                        choice("shape", "shape", "ring|sphere|cylinder|disc|lens|band", "Geometry"),
                        choice("facing", "facing", "fixed|upright|camera", "Disc, lens and band: turn towards the viewer"),
                        pair("radius", "radius", 1, "Radius at the start and end of its clip"),
                        number("height", "height", 2, 0.02, "Cylinder, and depth of a lens or band"),
                        pair("width", "ring width", 0.15, "Ring. Lens: where it closes. Band: its size, 0 to 1"),
                        number("spin", "spin", 0, 2, "Degrees per second"));
            }
        }
        return visuals(panel, y, width, type);
    }

    /** Preview of the gradient and the doors to the gradient and curve windows */
    private int visuals(int panel, int y, int width, String type) {
        int x = panel + 8, span = width - 16;
        y += 4;
        if (GradientWindow.colored(type)) {
            JsonObject layer = editor.document().layers().get(editor.selected()).getAsJsonObject();
            List<Integer> colors = new ArrayList<>();
            if (layer.has("color")) layer.getAsJsonArray("color").forEach(c -> colors.add(argb(c.getAsString())));
            else colors.addAll(List.of(0xFFFFFFFF, 0x00FFFFFF));
            int[] stops = colors.stream().mapToInt(Integer::intValue).toArray();
            float[] at = Gradient.even(stops.length);
            JsonArray positions = layer.getAsJsonArray("colorStops");
            for (int i = 0; positions != null && i < at.length; i++) at[i] = positions.get(i).getAsFloat();
            for (int i = 0; i < span; i += 2) {
                ui.g.fill(x + i, y, x + Math.min(span, i + 2), y + 10, Gradient.sample(stops, at, i / (float) span));
            }
            ui.zone(x, y, span, 10, editor::openGradient);
            y += 13;
            ui.button(x, y, span, "Edit gradient", false, editor::openGradient);
            y += ROW;
        }
        ui.button(x, y, span, "Edit curves", false, () -> editor.openCurves(null));
        return y + ROW + 4;
    }

    /** 3D model and sprite sheet of a particle layer */
    private int art(int panel, int y, int width) {
        int x = panel + 8, labels = labelWidth(width), box = x + labels, w = width - labels - 16;
        ui.text("model", x, y + 3, DIM);
        List<String> models = new ArrayList<>(List.of("none"));
        for (String name : ModelMesh.BUILT_IN) models.add("prismengine:" + name);
        JsonElement current = value("model");
        // A model of your own is typed in the .prism file and stays selected here
        if (current != null && !models.contains(current.getAsString())) models.add(current.getAsString());
        ui.dropdown(box, y, w, "model", current == null ? "none" : current.getAsString(), models,
                Collections.nCopies(models.size(), ""),
                v -> editor.set("model", v.equals("none") ? null : new JsonPrimitive(v)));
        y += ROW;
        if (current != null) {
            Field[] fields = {
                    choice("face", "face", "none:keep rotation|velocity:point where it flies|look:point where you look",
                            "Where the top of the model points"),
                    new Field("rotation", "rotation", Kind.VECTOR, 0, 1, null, "Pitch, yaw and roll in degrees"),
                    new Field("tumble", "tumble", Kind.VECTOR, 0, 2, null, "Rotation in degrees per second"),
                    number("randomRotation", "random rot.", 0, 1, "Random angle added to each particle"),
                    new Field("solid", "solid", Kind.BOOL, 0, 0, null, "Covers what is behind instead of glowing")};
            for (Field field : fields) y = row(field, panel, y, width);
        }
        for (Field field : new Field[] {
                new Field("frames", "frames", Kind.PAIR, 1, 0.05, null, "Columns and rows of a sprite sheet"),
                number("fps", "fps", 0, 0.2, "Frames per second, 0 plays it once per particle"),
                new Field("randomFrame", "random frame", Kind.BOOL, 0, 0, null, "Each particle starts on its own frame")}) {
            y = row(field, panel, y, width);
        }
        return y + 4;
    }

    private JsonElement value(String path) {
        JsonObject target = editor.selected() < 0 ? editor.document().root()
                : editor.document().layers().get(editor.selected()).getAsJsonObject();
        int dot = path.indexOf('.');
        if (dot < 0) return target.get(path);
        JsonObject child = target.getAsJsonObject(path.substring(0, dot));
        return child == null ? null : child.get(path.substring(dot + 1));
    }

    private int labelWidth(int width) {
        return Math.max(66, (int) (width * 0.36));
    }

    private int row(Field field, int panel, int y, int width) {
        int x = panel + 8, labels = labelWidth(width), box = x + labels, w = width - labels - 16;
        if (ui.hover(x, y, labels, ROW)) ui.tooltip = field.help();
        ui.text(ui.fit(field.label(), labels - 4), x, y + 3, DIM);
        JsonElement current = value(field.path());
        String key = editor.selected() + field.path();
        switch (field.kind()) {
            case NUMBER -> ui.numberBox(box, y, w, key, current == null ? field.def() : current.getAsDouble(),
                    field.step(), v -> editor.set(field.path(), EditorDocument.number(v)));
            case VECTOR, PAIR -> {
                int size = field.kind() == Kind.PAIR ? 2 : 3;
                double[] values = new double[size];
                for (int i = 0; i < size; i++) {
                    // The default of a pair only applies to its first value
                    values[i] = current != null ? current.getAsJsonArray().get(i).getAsDouble()
                            : i == 0 || Set.of("frames", "base", "tip").contains(field.path()) ? field.def() : 0;
                }
                for (int i = 0; i < size; i++) {
                    int axis = i;
                    ui.numberBox(box + i * (w / size), y, w / size - 2, key + i, values[i], field.step(), v -> {
                        JsonArray array = new JsonArray();
                        for (int k = 0; k < size; k++) array.add(EditorDocument.number(k == axis ? v : values[k]));
                        editor.set(field.path(), array);
                    });
                }
            }
            case CHOICE -> {
                List<String> values = new ArrayList<>(), hints = new ArrayList<>();
                for (String option : field.options().split("\\|")) {
                    String[] parts = option.split(":", 2);
                    values.add(parts[0]);
                    hints.add(parts.length > 1 ? parts[1] : "");
                }
                String fallback = field.path().equals("glowRadius") ? "normal"
                        : field.path().equals("collide") && value("onHit") != null ? "die" : values.get(0);
                ui.dropdown(box, y, w, key, current == null ? fallback : current.getAsString(), values, hints,
                        v -> editor.set(field.path(), new JsonPrimitive(v)));
            }
            case MATERIAL -> {
                return material(key, x, box, y, w);
            }
            case TEXT -> ui.textBox(box, y, w, key, current == null ? "" : current.getAsString(),
                    v -> editor.set(field.path(), v.isBlank() ? null : new JsonPrimitive(v.trim())));
            case BOOL -> {
                boolean now = current == null ? field.def() != 0 : current.getAsBoolean();
                ui.button(box, y, w, now ? "yes" : "no", now, () -> editor.set(field.path(), new JsonPrimitive(!now)));
            }
        }
        return y + ROW;
    }

    /** Texture or shader graph, followed by a button to edit the latter */
    private int material(String key, int x, int box, int y, int w) {
        JsonElement texture = value("material"), shader = value("shader");
        List<String> values = materials(), hints = new ArrayList<>(Collections.nCopies(values.size(), "image"));
        for (ResourceLocation id : PrismLibrary.INSTANCE.shaderIds()) {
            if (PrismLibrary.INSTANCE.shaderKind(id) != ShaderGraph.Kind.MATERIAL) continue;
            values.add(id.toString());
            hints.add("shader");
        }
        String current = shader != null ? shader.getAsString() : texture != null ? texture.getAsString() : "default";
        ui.dropdown(box, y, w, key, current, values, hints, picked -> {
            boolean graph = hints.get(values.indexOf(picked)).equals("shader");
            editor.editLayer(editor.selected(), null, json -> {
                json.remove("material");
                json.remove("shader");
                if (graph) json.addProperty("shader", picked);
                else if (!picked.equals("default")) json.addProperty("material", picked);
            });
        });
        y += ROW;
        ui.button(box, y, w, shader != null ? "edit shader" : "new shader", false,
                () -> editor.editShader(shader == null ? null : shader.getAsString()));
        return y + ROW;
    }

    private static List<String> materials() {
        List<String> out = new ArrayList<>();
        out.add("default");
        out.addAll(UserTextures.list());
        return out;
    }

    private int bind(int panel, int y, int width) {
        int x = panel + 8, labels = labelWidth(width), box = x + labels, w = width - labels - 16;
        JsonObject root = editor.document().root();
        boolean bound = root.has("bind");
        ui.text("auto bind", x, y + 3, DIM);
        ui.button(box, y, w, bound ? "yes" : "no", bound, () -> editor.set("bind", bound ? null : new JsonObject()));
        if (!bound) return y + ROW;
        JsonObject bind = root.getAsJsonObject("bind");
        y += ROW;
        ui.text("hold", x, y + 3, DIM);
        ui.dropdown(box, y, w, "hold", string(bind, "hold", "always"),
                List.of("always", "empty", "item", "block", "any"),
                List.of("", "empty hand", "items, not blocks", "block items", "item or block"),
                v -> editor.set("bind.hold", new JsonPrimitive(v)));
        y += ROW;
        StringJoiner items = new StringJoiner(",");
        if (bind.has("items")) bind.getAsJsonArray("items").forEach(i -> items.add(i.getAsString()));
        ui.text("items", x, y + 3, DIM);
        ui.textBox(box, y, w, "items", items.toString(), v -> {
            JsonArray array = new JsonArray();
            for (String item : v.split(",")) if (!item.isBlank()) array.add(item.trim());
            editor.set("bind.items", array);
        });
        return y + ROW;
    }

    private static int argb(String color) {
        int rgb = Integer.parseInt(color.substring(1, 7), 16);
        int alpha = color.length() == 9 ? Integer.parseInt(color.substring(7), 16) : 255;
        return alpha << 24 | rgb;
    }

    private static String string(JsonObject object, String key, String def) {
        return object.has(key) ? object.get(key).getAsString() : def;
    }
}
