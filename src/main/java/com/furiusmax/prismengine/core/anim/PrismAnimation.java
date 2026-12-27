package com.furiusmax.prismengine.core.anim;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable, validated contents of a {@code .prismanim} file: keyframes moving the parts of a player
 * <p>
 * Rotations are in degrees, positions in pixels of the model with {@code +y} upwards
 *
 * @param length seconds of one cycle
 * @param loop whether it repeats until stopped
 * @param fadeIn seconds blending from the normal pose
 * @param fadeOut seconds blending back to it
 * @param offHand first person path of the free hand in camera space, {@code null} to leave it as vanilla draws it.
 *                positions are blocks of the fist, rotations are pitch, yaw and roll of the arm
 * @param parts keyframes of every animated part
 */
public record PrismAnimation(float length, boolean loop, float fadeIn, float fadeOut, Track offHand,
                             Map<Part, Track> parts) {

    /** Parts of the player, {@code BODY} moving the whole model. Written for right handed players */
    public enum Part {
        HEAD("head"), TORSO("torso"), RIGHT_ARM("rightArm"), LEFT_ARM("leftArm"), RIGHT_LEG("rightLeg"),
        LEFT_LEG("leftLeg"), BODY("body");

        /** Name used by the file and by the animation library */
        public final String key;

        Part(String key) {
            this.key = key;
        }

        /** @return the part with that name, {@code null} if there is none */
        public static Part byKey(String key) {
            for (Part part : values()) {
                if (part.key.equals(key)) return part;
            }
            return null;
        }

        /** @return the part on the other side of the body */
        public Part mirrored() {
            return switch (this) {
                case RIGHT_ARM -> LEFT_ARM;
                case LEFT_ARM -> RIGHT_ARM;
                case RIGHT_LEG -> LEFT_LEG;
                case LEFT_LEG -> RIGHT_LEG;
                default -> this;
            };
        }
    }

    /** How a keyframe is reached from the previous one */
    public enum Ease { LINEAR, IN, OUT, INOUT }

    /** Values a keyframe can set */
    public enum Channel { ROTATION, POSITION }

    /**
     * @param time seconds from the start
     * @param rotation degrees, {@code null} if this key does not set it
     * @param position pixels, {@code null} if this key does not set it
     * @param ease how the key is reached
     */
    public record Key(float time, float[] rotation, float[] position, Ease ease) {
        float[] get(Channel channel) {
            return channel == Channel.ROTATION ? rotation : position;
        }
    }

    /**
     * @param aim whether the rotation follows where the player is looking
     * @param keys keyframes sorted by time
     */
    public record Track(boolean aim, List<Key> keys) {
        /**
         * @param out receives the value at that time
         * @return {@code false} if no key of this track sets the channel
         */
        public boolean sample(Channel channel, float time, float[] out) {
            Key before = null, after = null;
            for (Key key : keys) {
                if (key.get(channel) == null) continue;
                if (key.time <= time) before = key;
                else {
                    after = key;
                    break;
                }
            }
            if (before == null && after == null) return false;
            // Outside the keys the nearest one is held
            Key from = before != null ? before : after, to = after != null ? after : before;
            float t = 0;
            if (from != to) {
                t = (time - from.time) / (to.time - from.time);
                t = switch (to.ease) {
                    case LINEAR -> t;
                    case IN -> t * t;
                    case OUT -> 1 - (1 - t) * (1 - t);
                    case INOUT -> t * t * (3 - 2 * t);
                };
            }
            float[] a = from.get(channel), b = to.get(channel);
            for (int i = 0; i < 3; i++) out[i] = a[i] + (b[i] - a[i]) * t;
            return true;
        }
    }

    /**
     * @param time seconds since it started
     * @param stopped second at which it was told to stop, negative if it was not
     * @return how much of the pose applies, from {@code 0} to {@code 1}
     */
    public float weight(float time, float stopped) {
        float weight = fadeIn > 0 ? clamp(time / fadeIn) : 1;
        if (!loop && fadeOut > 0) weight = Math.min(weight, clamp((length - time) / fadeOut));
        if (stopped >= 0) weight = Math.min(weight, fadeOut > 0 ? clamp(1 - (time - stopped) / fadeOut) : 0);
        return weight;
    }

    /** @return whether nothing is left to play */
    public boolean finished(float time, float stopped) {
        return !loop && time >= length || stopped >= 0 && time >= stopped + fadeOut;
    }

    /** @return the second of the cycle to sample */
    public float cycle(float time) {
        return loop ? time % length : Math.min(time, length);
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }

    /**
     * @param text raw JSON of the file
     * @return the validated animation
     * @throws IllegalArgumentException if the JSON is malformed or a field is invalid
     */
    public static PrismAnimation parse(String text) {
        JsonObject o = Json.root(text);
        Json.keys(o, "root", "format", "length", "loop", "fadeIn", "fadeOut", "firstPerson", "parts");
        if (Json.number(o, "format", 0, 1, 1, "") != 1) Json.fail("format", "is required and must currently be 1");
        float length = Json.number(o, "length", 1, 0.05f, 600, "");
        JsonObject view = o.has("firstPerson") ? Json.object(o.get("firstPerson"), "firstPerson") : new JsonObject();
        Json.keys(view, "firstPerson", "offHand");
        Track offHand = view.has("offHand")
                ? track(Json.object(view.get("offHand"), "firstPerson.offHand"), "firstPerson.offHand", length) : null;

        Map<Part, Track> parts = new EnumMap<>(Part.class);
        for (var entry : Json.object(o.get("parts"), "parts").entrySet()) {
            String path = "parts." + entry.getKey();
            Part part = Part.byKey(entry.getKey());
            if (part == null) Json.fail(path, "unknown part, use head, torso, rightArm, leftArm, rightLeg, leftLeg or body");
            parts.put(part, track(Json.object(entry.getValue(), path), path, length));
        }
        return new PrismAnimation(length, Json.flag(o, "loop", false, ""),
                Json.number(o, "fadeIn", 0.1f, 0, 10, ""), Json.number(o, "fadeOut", 0.2f, 0, 10, ""),
                offHand, Map.copyOf(parts));
    }

    private static Track track(JsonObject o, String path, float length) {
        Json.keys(o, path, "aim", "keys");
        if (!o.has("keys") || !o.get("keys").isJsonArray()) Json.fail(path + ".keys", "missing list of keyframes");
        JsonArray array = o.getAsJsonArray("keys");
        if (array.isEmpty() || array.size() > 256) Json.fail(path + ".keys", "must have between 1 and 256 keyframes");
        List<Key> keys = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            String at = path + ".keys[" + i + "].";
            JsonObject k = Json.object(array.get(i), at);
            Json.keys(k, at, "t", "rotation", "position", "ease");
            if (!k.has("t")) Json.fail(at + "t", "is required");
            keys.add(new Key(Json.number(k, "t", 0, 0, length, at), Json.vector(k, "rotation", at),
                    Json.vector(k, "position", at), Json.choice(k, "ease", Ease.INOUT, at)));
        }
        keys.sort((a, b) -> Float.compare(a.time(), b.time()));
        return new Track(Json.flag(o, "aim", false, path + "."), List.copyOf(keys));
    }
}
