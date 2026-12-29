package com.furiusmax.prismengine.core.anim;

import com.furiusmax.prismengine.core.PrismDefinition.Side;
import com.furiusmax.prismengine.core.PrismCast;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Immutable, validated contents of a {@code .prismability} file: an animation and a timeline of what happens during it
 *
 * @param animation animation played by the caster, {@code null} for none
 * @param cooldown seconds before the same caster can use it again
 * @param actions what happens, sorted by time
 * @param charge how the ability is held before it is let go, {@code null} for one that is cast at once, the usual case
 */
public record PrismAbilityDefinition(String animation, float cooldown, List<Action> actions, Charge charge) {
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    /**
     * @param min least seconds held, letting go sooner does nothing
     * @param max seconds to full power
     * @param prism effect held while charging, {@code null} for none
     * @param fullPrism effect that replaces it once fully charged, {@code null} to keep it
     * @param animation animation while holding, {@code null} for none
     * @param scaleMin size multiplier of the effects at least power
     * @param scaleMax size multiplier at full power
     * @param strengthMin push multiplier at least power
     * @param strengthMax push multiplier at full power
     * @param auto whether it goes off by itself on reaching full power
     */
    public record Charge(float min, float max, String prism, String fullPrism, String animation, float scaleMin,
                         float scaleMax, float strengthMin, float strengthMax, boolean auto) {

        /** @return power from 0 to 1 after holding for that long */
        public float power(float seconds) {
            return max <= min ? 1 : Math.max(0, Math.min(1, (seconds - min) / (max - min)));
        }
    }

    public enum Kind { PRISM, PROJECTILE, EVENT, PUSH, BLOCKS }

    /** What a blocks action does with the terrain */
    public enum Move { RAISE, WALL, THROW, METEOR }

    /**
     * @param move what is done
     * @param radius size in blocks from the center
     * @param height blocks a platform rises, or how tall a wall is
     * @param seconds time a platform or wall stays up
     * @param speed blocks per second of what is thrown or falls
     * @param damage given to who is hit
     * @param bounces times a thrown piece bounces before it settles
     * @param hold seconds a thrown piece follows the view before it is let go
     * @param block what a meteor is made of
     */
    public record BlockMove(Move move, int radius, float height, float seconds, float speed, float damage,
                            int bounces, float hold, String block) {}

    /** Where a prism starts */
    public enum Target {
        HAND, SELF, FRONT, LOOK,
        /** On the enemy */
        ENEMY,
        /** From the hand to the enemy */
        BEAM,
        /** From the hand to the enemy and on to others near it */
        CHAIN,
        /** On every creature around the caster */
        AREA;

        /** @return whether it needs someone to be aimed at */
        public boolean needsEnemy() {
            return this == ENEMY || this == BEAM || this == CHAIN;
        }
    }

    /**
     * @param at seconds after the cast
     * @param kind what happens
     * @param prism effect of a prism or projectile action
     * @param target where a prism action starts
     * @param impact effect where a projectile ends, {@code null} for none
     * @param name name given to the code listening to an event action
     * @param speed blocks per second of a projectile
     * @param gravity downward pull of a projectile
     * @param seek whether a projectile follows the entity in front of the caster
     * @param cast color and size of a prism action
     * @param range how far the enemy of a targeted action may be
     * @param jumps enemies a chain reaches after the first
     * @param radius how far around the caster an area action reaches
     * @param blocks settings of a blocks action, {@code null} for the rest
     */
    public record Action(float at, Kind kind, String prism, Target target, String impact, String name, float speed,
                         float gravity, boolean seek, PrismCast cast, float range, int jumps, float radius,
                         float angle, float strength, float lift, BlockMove blocks) {}

    /** @return seconds until the last action */
    public float duration() {
        return actions.isEmpty() ? 0 : actions.get(actions.size() - 1).at();
    }

    /**
     * @param text raw JSON of the file
     * @return the validated ability
     * @throws IllegalArgumentException if the JSON is malformed or a field is invalid
     */
    public static PrismAbilityDefinition parse(String text) {
        JsonObject o = Json.root(text);
        Json.keys(o, "root", "format", "animation", "cooldown", "actions", "charge");
        if (Json.number(o, "format", 0, 1, 1, "") != 1) Json.fail("format", "is required and must currently be 1");
        String animation = id(o, "animation", "");
        List<Action> actions = new ArrayList<>();
        if (o.has("actions")) {
            if (!o.get("actions").isJsonArray()) Json.fail("actions", "must be a list");
            JsonArray array = o.getAsJsonArray("actions");
            if (array.size() > 64) Json.fail("actions", "at most 64 actions");
            for (int i = 0; i < array.size(); i++) {
                String path = "actions[" + i + "].";
                actions.add(action(Json.object(array.get(i), path), path));
            }
        }
        actions.sort((a, b) -> Float.compare(a.at(), b.at()));
        return new PrismAbilityDefinition(animation, Json.number(o, "cooldown", 0, 0, 3600, ""), List.copyOf(actions),
                charge(o));
    }

    private static Charge charge(JsonObject root) {
        if (!root.has("charge")) return null;
        String path = "charge.";
        JsonObject o = Json.object(root.get("charge"), path);
        Json.keys(o, path, "min", "max", "prism", "fullPrism", "animation", "scale", "strength", "auto");
        float min = Json.number(o, "min", 0.25f, 0, 30, path), max = Json.number(o, "max", 2, 0.1f, 30, path);
        if (max < min) Json.fail(path + "max", "must not be less than min");
        float[] scale = range(o, "scale", path), strength = range(o, "strength", path);
        return new Charge(min, max, id(o, "prism", path), id(o, "fullPrism", path), id(o, "animation", path),
                scale[0], scale[1], strength[0], strength[1], Json.flag(o, "auto", false, path));
    }

    /** @return the multipliers at least and full power, both 1 if the field is absent */
    private static float[] range(JsonObject o, String key, String path) {
        if (!o.has(key)) return new float[] {1, 1};
        if (!o.get(key).isJsonArray() || o.getAsJsonArray(key).size() != 2) {
            Json.fail(path + key, "must be two numbers, at least and full power");
        }
        float[] out = new float[2];
        for (int i = 0; i < 2; i++) {
            var value = o.getAsJsonArray(key).get(i);
            float number = value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber() ? value.getAsFloat() : -1;
            if (number < 0.1f || number > 8) Json.fail(path + key, "numbers must be between 0.1 and 8");
            out[i] = number;
        }
        return out;
    }

    private static Action action(JsonObject o, String path) {
        Kind kind = Json.choice(o, "type", Kind.PRISM, path);
        switch (kind) {
            case PRISM -> Json.keys(o, path, "at", "type", "prism", "target", "scale", "color", "hand", "range", "jumps",
                    "radius");
            case PROJECTILE -> Json.keys(o, path, "at", "type", "prism", "impact", "speed", "gravity", "seek");
            case EVENT -> Json.keys(o, path, "at", "type", "name");
            case PUSH -> Json.keys(o, path, "at", "type", "range", "angle", "strength", "lift");
            case BLOCKS -> Json.keys(o, path, "at", "type", "move", "radius", "height", "seconds", "speed", "damage",
                    "bounces", "hold", "block", "range", "impact");
        }
        BlockMove blocks = kind == Kind.BLOCKS ? blockMove(o, path) : null;
        String prism = id(o, "prism", path);
        if ((kind == Kind.PRISM || kind == Kind.PROJECTILE) && prism == null) Json.fail(path + "prism", "is required");
        String name = Json.text(o, "name", null, path);
        if (kind == Kind.EVENT && (name == null || name.isEmpty())) Json.fail(path + "name", "is required");
        String color = Json.text(o, "color", null, path);
        PrismCast cast = new PrismCast(color == null ? -1 : PrismCast.parseColor(color),
                Json.number(o, "scale", 1, 0.1f, 8, path),
                o.has("hand") ? Json.choice(o, "hand", Side.MAIN, path) : null);
        return new Action(Json.number(o, "at", 0, 0, 60, path), kind, prism,
                Json.choice(o, "target", Target.HAND, path), id(o, "impact", path), name,
                Json.number(o, "speed", 20, 1, 200, path), Json.number(o, "gravity", 0, -50, 50, path),
                Json.flag(o, "seek", false, path), cast, Json.number(o, "range", kind == Kind.PUSH ? 7 : 16, 1, 48, path),
                Math.round(Json.number(o, "jumps", 3, 1, 16, path)), Json.number(o, "radius", 5, 1, 32, path),
                Json.number(o, "angle", 32, 1, 180, path), Json.number(o, "strength", 1.4f, 0, 8, path),
                Json.number(o, "lift", 0.35f, -4, 4, path), blocks);
    }

    private static BlockMove blockMove(JsonObject o, String path) {
        Move move = Json.choice(o, "move", Move.RAISE, path);
        String block = id(o, "block", path);
        return new BlockMove(move, Math.round(Json.number(o, "radius", move == Move.RAISE ? 2 : 1, 0, 8, path)),
                Json.number(o, "height", move == Move.WALL ? 3 : 6, 1, 64, path),
                Json.number(o, "seconds", 6, 0, 120, path), Json.number(o, "speed", 24, 1, 80, path),
                Json.number(o, "damage", move == Move.METEOR ? 14 : 8, 0, 1000, path),
                Math.round(Json.number(o, "bounces", 3, 0, 20, path)), Json.number(o, "hold", 0.6f, 0, 10, path),
                block == null ? "minecraft:magma_block" : block);
    }

    /** @return an identifier with its namespace, {@code null} if the field is absent */
    private static String id(JsonObject o, String key, String path) {
        String id = Json.text(o, key, null, path);
        if (id != null && !ID.matcher(id).matches()) Json.fail(path + key, "must look like modid:name");
        return id;
    }
}
