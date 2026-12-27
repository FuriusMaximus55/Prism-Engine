package com.furiusmax.prismengine.core.anim;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Changes to the JSON of animations and abilities, as made by the editor
 * <p>
 * A track is named by the key of a part, or {@link #HAND} for the first person hand
 */
public final class AnimationEdits {
    public static final String HAND = "offHand";
    /** Keys closer than this are the same key */
    private static final float SAME = 0.026f;

    private AnimationEdits() {}

    /** @return the number with at most three decimals, as written in the files */
    public static JsonPrimitive number(double value) {
        double rounded = Math.round(value * 1000) / 1000.0;
        return rounded == Math.rint(rounded) ? new JsonPrimitive((long) rounded) : new JsonPrimitive(rounded);
    }

    /** @return the track object, {@code null} if the animation does not have it */
    public static JsonObject track(JsonObject root, String track) {
        JsonObject parent = root.getAsJsonObject(track.equals(HAND) ? "firstPerson" : "parts");
        return parent == null ? null : parent.getAsJsonObject(track);
    }

    /** @return the keys of a track, empty if there are none */
    public static JsonArray keys(JsonObject root, String track) {
        JsonObject t = track(root, track);
        return t == null ? new JsonArray() : t.getAsJsonArray("keys");
    }

    /** @return the index of the key at that second, {@code -1} if there is none */
    public static int indexAt(JsonObject root, String track, double time) {
        JsonArray keys = keys(root, track);
        for (int i = 0; i < keys.size(); i++) {
            if (Math.abs(keys.get(i).getAsJsonObject().get("t").getAsDouble() - time) < SAME) return i;
        }
        return -1;
    }

    /**
     * Sets one value of the key at a second, creating the track and the key as needed
     *
     * @param channel {@code rotation} or {@code position}
     */
    public static void set(JsonObject root, String track, double time, String channel, double[] value) {
        JsonObject t = create(root, track);
        int index = indexAt(root, track, time);
        JsonObject key;
        if (index >= 0) {
            key = t.getAsJsonArray("keys").get(index).getAsJsonObject();
        } else {
            key = new JsonObject();
            key.add("t", number(time));
            t.getAsJsonArray("keys").add(key);
        }
        JsonArray array = new JsonArray();
        for (double v : value) array.add(number(v));
        key.add(channel, array);
        sort(t.getAsJsonArray("keys"), "t");
    }

    /** Removes a key, along with the track once it has none left */
    public static void remove(JsonObject root, String track, int index) {
        JsonArray keys = keys(root, track);
        if (index < 0 || index >= keys.size()) return;
        keys.remove(index);
        if (!keys.isEmpty()) return;
        String parent = track.equals(HAND) ? "firstPerson" : "parts";
        root.getAsJsonObject(parent).remove(track);
        if (parent.equals("firstPerson") && root.getAsJsonObject(parent).isEmpty()) root.remove(parent);
    }

    /**
     * @return the index the key has after moving it
     */
    public static int move(JsonObject root, String track, int index, double time) {
        JsonArray keys = keys(root, track);
        if (index < 0 || index >= keys.size()) return index;
        JsonObject key = keys.get(index).getAsJsonObject();
        double length = root.has("length") ? root.get("length").getAsDouble() : 1;
        key.add("t", number(Math.max(0, Math.min(length, time))));
        sort(keys, "t");
        for (int i = 0; i < keys.size(); i++) if (keys.get(i) == key) return i;
        return index;
    }

    /** Changes the length, pulling in the keys that would fall outside */
    public static void length(JsonObject root, double length) {
        root.add("length", number(length));
        for (String parent : new String[] {"parts", "firstPerson"}) {
            JsonObject tracks = root.getAsJsonObject(parent);
            if (tracks == null) continue;
            for (var entry : tracks.entrySet()) {
                for (JsonElement key : entry.getValue().getAsJsonObject().getAsJsonArray("keys")) {
                    JsonObject k = key.getAsJsonObject();
                    if (k.get("t").getAsDouble() > length) k.add("t", number(length));
                }
            }
        }
    }

    /** @return the index of the added action */
    public static int addAction(JsonObject ability, double at, String type) {
        JsonObject action = new JsonObject();
        action.add("at", number(at));
        action.addProperty("type", type);
        if (type.equals("event")) action.addProperty("name", "release");
        else if (!type.equals("push")) action.addProperty("prism", "prismengine:igni");
        if (!ability.has("actions")) ability.add("actions", new JsonArray());
        ability.getAsJsonArray("actions").add(action);
        return ability.getAsJsonArray("actions").size() - 1;
    }

    private static JsonObject create(JsonObject root, String track) {
        String parent = track.equals(HAND) ? "firstPerson" : "parts";
        if (!root.has(parent)) root.add(parent, new JsonObject());
        JsonObject tracks = root.getAsJsonObject(parent);
        if (!tracks.has(track)) {
            JsonObject t = new JsonObject();
            t.add("keys", new JsonArray());
            tracks.add(track, t);
        }
        return tracks.getAsJsonObject(track);
    }

    private static void sort(JsonArray array, String key) {
        List<JsonElement> items = new ArrayList<>();
        array.forEach(items::add);
        items.sort(Comparator.comparingDouble(e -> e.getAsJsonObject().get(key).getAsDouble()));
        while (!array.isEmpty()) array.remove(array.size() - 1);
        items.forEach(array::add);
    }
}
