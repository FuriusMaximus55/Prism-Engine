package com.furiusmax.prismengine.core.anim;

import com.furiusmax.prismengine.core.PrismCast;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Immutable, validated contents of a {@code .prismtrigger} file: when something happens to a player,
 * cast an ability or show an effect
 *
 * @param on what has to happen
 * @param item identifier of the item involved, {@code #} followed by a tag, {@code null} for any
 * @param effect potion effect of {@code potion} triggers
 * @param min blocks of a {@code fall} trigger
 * @param ability ability to cast, {@code null} if it shows an effect instead
 * @param action how to show the effect, {@code null} if it casts an ability
 * @param cooldown seconds before it can happen again for the same player
 * @param chance from {@code 0} to {@code 1}
 * @param enabled disabled triggers are kept but never happen
 * @param checks extra requirements, all of them have to hold
 */
public record PrismTriggerDefinition(Event on, String item, String effect, float min, String ability,
                                     PrismAbilityDefinition.Action action, float cooldown, float chance,
                                     boolean enabled, List<Check> checks) {
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    /**
     * @param id name of the condition
     * @param value what it compares with, empty if it takes nothing
     * @param not whether the condition has to be false
     */
    public record Check(String id, String value, boolean not) {}

    public enum Event {
        /** A melee hit */
        HIT,
        /** A hit with anything thrown or shot */
        SHOOT_HIT,
        /** Right click with an item */
        USE,
        HURT, KILL, JUMP, FALL, SNEAK,
        /** While an item is in either hand */
        HOLDING,
        /** While an item is worn */
        WEARING,
        /** While a potion effect lasts */
        POTION;

        /** @return whether it is a condition that lasts, rather than something that happens once */
        public boolean lasting() {
            return this == HOLDING || this == WEARING || this == POTION;
        }
    }

    /**
     * @param text raw JSON of the file
     * @return the validated trigger
     * @throws IllegalArgumentException if the JSON is malformed or a field is invalid
     */
    public static PrismTriggerDefinition parse(String text) {
        JsonObject o = Json.root(text);
        Json.keys(o, "root", "format", "on", "item", "effect", "min", "ability", "prism", "target", "scale", "color",
                "range", "jumps", "radius", "cooldown", "chance", "enabled", "if");
        if (Json.number(o, "format", 0, 1, 1, "") != 1) Json.fail("format", "is required and must currently be 1");
        if (!o.has("on")) Json.fail("on", "is required");
        Event on = Json.choice(o, "on", Event.HIT, "");

        String item = Json.text(o, "item", null, "");
        if (item != null && !ID.matcher(item.startsWith("#") ? item.substring(1) : item).matches()) {
            Json.fail("item", "must look like modid:name or #modid:tag");
        }
        String effect = id(o, "effect");
        if (on == Event.POTION && effect == null) Json.fail("effect", "is required, for example minecraft:speed");
        if ((on == Event.HOLDING || on == Event.WEARING) && item == null) Json.fail("item", "is required");

        String ability = id(o, "ability"), prism = id(o, "prism");
        if ((ability == null) == (prism == null)) Json.fail("root", "needs either an ability or a prism");
        PrismAbilityDefinition.Action action = null;
        if (prism != null) {
            String color = Json.text(o, "color", null, "");
            PrismCast cast = new PrismCast(color == null ? -1 : PrismCast.parseColor(color),
                    Json.number(o, "scale", 1, 0.1f, 8, ""), null);
            action = new PrismAbilityDefinition.Action(0, PrismAbilityDefinition.Kind.PRISM, prism,
                    Json.choice(o, "target", PrismAbilityDefinition.Target.HAND, ""), null, null, 20, 0, false, cast,
                    Json.number(o, "range", 16, 1, 48, ""), Math.round(Json.number(o, "jumps", 3, 1, 16, "")),
                    Json.number(o, "radius", 5, 1, 32, ""), 32, 0, 0, null);
        }
        return new PrismTriggerDefinition(on, item, effect, Json.number(o, "min", 3, 0, 256, ""), ability, action,
                Json.number(o, "cooldown", 0.5f, 0, 3600, ""), Json.number(o, "chance", 1, 0, 1, ""),
                Json.flag(o, "enabled", true, ""), checks(o));
    }

    private static List<Check> checks(JsonObject o) {
        if (!o.has("if")) return List.of();
        if (!o.get("if").isJsonArray() || o.getAsJsonArray("if").size() > 8) {
            Json.fail("if", "must be a list of at most 8 conditions");
        }
        List<Check> checks = new ArrayList<>();
        for (int i = 0; i < o.getAsJsonArray("if").size(); i++) {
            String path = "if[" + i + "].";
            JsonObject c = Json.object(o.getAsJsonArray("if").get(i), path);
            Json.keys(c, path, "is", "value", "not");
            String name = Json.text(c, "is", "", path);
            // Without a namespace it is one of ours
            if (!name.contains(":")) name = "prismengine:" + name;
            if (!ID.matcher(name).matches()) Json.fail(path + "is", "is required, like has_tag or modid:name");
            checks.add(new Check(name, Json.text(c, "value", "", path), Json.flag(c, "not", false, path)));
        }
        return List.copyOf(checks);
    }

    private static String id(JsonObject o, String key) {
        String id = Json.text(o, key, null, "");
        if (id != null && !ID.matcher(id).matches()) Json.fail(key, "must look like modid:name");
        return id;
    }
}
