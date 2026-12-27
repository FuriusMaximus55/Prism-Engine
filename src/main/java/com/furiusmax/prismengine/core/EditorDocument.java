package com.furiusmax.prismengine.core;

import com.google.gson.*;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Editable {@code .prism} document with undo history
 * <p>
 * The JSON tree is the source of truth and every change is validated by {@link PrismParser},
 * so the document can never reach an invalid state
 */
public final class EditorDocument extends JsonDocument {
    public EditorDocument(String json) {
        super(json, PrismParser::parse);
    }

    /**
     * @return a new effect with a single sprite layer
     */
    public static EditorDocument blank() {
        return new EditorDocument("{\"format\":1,\"duration\":2,\"loop\":true,\"anchor\":{\"type\":\"world\"},"
                + "\"layers\":[" + template("sprites") + "]}");
    }

    private static String template(String type) {
        return switch (type) {
            case "trail" -> "{\"type\":\"trail\",\"life\":0.5,\"width\":[0.4,0],\"color\":[\"#FFFFFF\",\"#46C8FF00\"],\"glow\":1}";
            case "beam" -> "{\"type\":\"beam\",\"to\":[0,2,0],\"width\":[0.12,0.12],\"color\":[\"#BFE9FF\"],\"glow\":1}";
            case "scan" -> "{\"type\":\"scan\",\"at\":\"feet\",\"life\":1.5,\"radius\":[0.5,24],\"width\":[3,6],\"color\":[\"#40FFD0\",\"#2080FF00\"],\"glow\":1}";
            case "sound" -> "{\"type\":\"sound\",\"sound\":\"minecraft:entity.blaze.shoot\",\"range\":24}";
            case "shake" -> "{\"type\":\"shake\",\"strength\":1.5,\"life\":0.4,\"range\":16}";
            case "flash" -> "{\"type\":\"flash\",\"color\":[\"#FFFFFFB0\",\"#FFFFFF00\"],\"life\":0.3,\"range\":16}";
            case "distort" -> "{\"type\":\"distort\",\"mode\":\"wave\",\"life\":0.6,\"radius\":[0.5,6],\"strength\":0.6}";
            case "blade" -> "{\"type\":\"blade\",\"life\":0.25,\"color\":[\"#FFFFFF\",\"#46C8FF00\"],\"glow\":1}";
            case "ghost" -> "{\"type\":\"ghost\",\"life\":0.4,\"interval\":0.08,\"color\":[\"#6FB8FF90\",\"#7040FF00\"],\"glow\":0.6}";
            case "fog" -> "{\"type\":\"fog\",\"fill\":\"sphere\",\"radius\":[3,3],\"density\":0.8,\"color\":[\"#C4CCD8\"]}";
            case "mark" -> "{\"type\":\"mark\",\"at\":\"feet\",\"material\":\"prismengine:burn\",\"radius\":[1.5,1.5],\"life\":8,\"fade\":2,\"randomRotation\":180,\"color\":[\"#140C08E6\"]}";
            case "camera" -> "{\"type\":\"camera\",\"fov\":-6,\"hitstop\":0.06,\"life\":0.35}";
            case "force" -> "{\"type\":\"force\",\"orient\":\"look\",\"range\":7,\"angle\":32,\"speed\":30,\"strength\":1.8}";
            case "shatter" -> "{\"type\":\"shatter\",\"at\":\"feet\",\"entity\":\"minecraft:zombie\",\"style\":\"ice\",\"life\":3.5}";
            case "time" -> "{\"type\":\"time\",\"at\":\"body\",\"radius\":[6,6],\"factor\":0,\"life\":4}";
            case "screen" -> "{\"type\":\"screen\",\"shader\":\"prismengine:glitch\",\"life\":0.5,\"range\":16}";
            case "domain" -> "{\"type\":\"domain\",\"at\":\"feet\",\"life\":10,\"radius\":[12,12],\"color\":[\"#9B5CFF\"]}";
            case "debris" -> "{\"type\":\"debris\",\"at\":\"feet\",\"life\":5,\"count\":40,\"radius\":[1.5,5],\"height\":2.5}";
            case "creature" -> "{\"type\":\"creature\",\"at\":\"feet\",\"orient\":\"flat\",\"entity\":\"minecraft:wolf\",\"life\":7,\"color\":[\"#FFF2C0\",\"#FF8A20\",\"#D02808\"],\"glow\":1}";
            case "light" -> "{\"type\":\"light\",\"color\":[\"#FFA040\"],\"radius\":[6,6]}";
            case "mesh" -> "{\"type\":\"mesh\",\"shape\":\"ring\",\"radius\":[1,1],\"width\":[0.3,0.3],\"spin\":90,\"color\":[\"#B48CFF\"],\"glow\":1}";
            default -> "{\"type\":\"sprites\",\"space\":\"world\",\"rate\":40,\"life\":1,\"velocity\":[0,1,0],\"size\":[0.2,0],\"color\":[\"#FFFFFF\",\"#46C8FF00\"],\"glow\":1}";
        };
    }

    public JsonArray layers() {
        return root().getAsJsonArray("layers");
    }

    /**
     * Sets or removes a value
     *
     * @param layer index of the layer, {@code -1} for the effect itself
     * @param path key, optionally prefixed by its parent object such as {@code anchor.type}
     * @param value new value, {@code null} to remove the key
     * @return whether the resulting document is valid and the change was applied
     */
    public boolean set(int layer, String path, JsonElement value) {
        return change(layer + path, copy -> {
            JsonObject target = layer < 0 ? copy : copy.getAsJsonArray("layers").get(layer).getAsJsonObject();
            String key = path;
            int dot = path.indexOf('.');
            if (dot > 0) {
                String parent = path.substring(0, dot);
                key = path.substring(dot + 1);
                if (!target.has(parent)) target.add(parent, new JsonObject());
                target = target.getAsJsonObject(parent);
            }
            if (value == null) target.remove(key);
            else target.add(key, value);
            // The held item rule only makes sense on hand effects
            if (path.equals("anchor.type") && !"hand".equals(value.getAsString())) copy.remove("bind");
        });
    }

    /**
     * @return the value rounded to three decimals, written without a fraction when it has none
     */
    public static JsonPrimitive number(double value) {
        double rounded = Math.round(value * 1000) / 1000.0;
        if (rounded == Math.rint(rounded)) return new JsonPrimitive((long) rounded);
        return new JsonPrimitive(rounded);
    }

    /**
     * Replaces a layer with the default one of another type, keeping timing, placement and color
     */
    public boolean setType(int layer, String type) {
        return change(null, copy -> {
            JsonArray layers = copy.getAsJsonArray("layers");
            JsonObject old = layers.get(layer).getAsJsonObject();
            JsonObject next = JsonParser.parseString(template(type)).getAsJsonObject();
            // Only drawn types share material settings, and sounds and shakes have no color
            String keys = "at start stop clips curves position orient ";
            if (List.of("sprites", "trail", "beam", "mesh", "scan", "blade", "ghost", "mark", "creature").contains(type)) keys += "shader glow glowRadius color colorStops";
            else if (type.equals("flash") || type.equals("light") || type.equals("fog") || type.equals("domain")) keys += "color colorStops";
            for (String key : keys.split(" ")) {
                if (old.has(key)) next.add(key, old.get(key));
            }
            layers.set(layer, next);
        });
    }

    /** Applies the same change to several layers as a single undo step */
    public boolean editLayers(Iterable<Integer> indices, String group, BiConsumer<Integer, JsonObject> edit) {
        return change(group, copy -> {
            for (int i : indices) edit.accept(i, copy.getAsJsonArray("layers").get(i).getAsJsonObject());
        });
    }

    /** Removes several layers as a single undo step */
    public boolean removeLayers(Collection<Integer> indices) {
        return change(null, copy -> {
            JsonArray layers = copy.getAsJsonArray("layers");
            indices.stream().sorted(Comparator.reverseOrder()).forEach(i -> layers.remove((int) i));
        });
    }

    /**
     * Applies an arbitrary change to a layer
     *
     * @param group changes sharing a group collapse into one undo step, {@code null} to never collapse
     * @return whether the change was applied
     */
    public boolean editLayer(int layer, String group, Consumer<JsonObject> edit) {
        return change(group == null ? null : layer + group,
                copy -> edit.accept(copy.getAsJsonArray("layers").get(layer).getAsJsonObject()));
    }

    public boolean addLayer(String type) {
        return change(null, copy -> copy.getAsJsonArray("layers").add(JsonParser.parseString(template(type))));
    }

    /**
     * @param indices layers to copy
     * @return them as text that {@link #pasteLayers} accepts
     */
    public String copyLayers(Iterable<Integer> indices) {
        JsonArray copy = new JsonArray();
        for (int i : indices) copy.add(layers().get(i).deepCopy());
        return copy.toString();
    }

    /**
     * @param text a layer or a list of layers as JSON
     * @return whether they were added
     */
    public boolean pasteLayers(String text) {
        return change(null, copy -> {
            JsonElement pasted = JsonParser.parseString(text);
            JsonArray layers = copy.getAsJsonArray("layers");
            if (pasted.isJsonArray()) layers.addAll(pasted.getAsJsonArray());
            else layers.add(pasted.getAsJsonObject());
        });
    }

    public boolean duplicateLayer(int layer) {
        return change(null, copy -> {
            JsonArray layers = copy.getAsJsonArray("layers");
            layers.add(layers.get(layer).deepCopy());
        });
    }

    public boolean removeLayer(int layer) {
        return change(null, copy -> copy.getAsJsonArray("layers").remove(layer));
    }
}
