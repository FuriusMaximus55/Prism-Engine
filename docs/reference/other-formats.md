# Animations, abilities, triggers

## Animations (`.prismanim`)

| field | value |
|---|---|
| `format` | `1` |
| `length` | seconds of one cycle |
| `loop` | repeats until `anim stop` |
| `fadeIn`, `fadeOut` | seconds of blending with the normal pose (0.1 and 0.2) |
| `firstPerson` | `{ "offHand": { "keys": [...] } }`: path of the free hand in first person, fixed to the camera. `position` is the fist in blocks `[right, up, depth]` (-z forward) and `rotation` is `[raise, turn towards the middle, roll]` in degrees. Without it, hands look as in vanilla |
| `parts` | `head`, `torso`, `rightArm`, `leftArm`, `rightLeg`, `leftLeg`, `body` (the whole player) |

Each part: `{ "aim": false, "keys": [ { "t": 0.3, "rotation": [x,y,z], "position": [x,y,z], "ease": "inout" } ] }`.
Rotation in degrees, position in model pixels (+y up), `ease`: `linear`, `in`, `out`, `inout`.
Right arm: negative `x` raises it forward (-90 = horizontal), negative `y` brings it towards the middle
(positive on the left one). With `aim: true` it follows the look. They are written for right handed players; they are mirrored for left handed ones.
There is no elbow or knee bending.

## Abilities (`.prismability`)

`{ "format": 1, "animation": "mod:name", "cooldown": 1.2, "actions": [ ... ] }`

Every action has `at` (seconds since the cast) and `type`:

- `prism`: `prism`, `target` (`hand` by default, `self`, `front` = 3 blocks ahead, `look` = where you look, `enemy` = on the enemy, `beam` = from the hand to the enemy, `chain` = and jumps to others, `area` = everyone around), `range` (1 to 48, default 16), `jumps` (1 to 16, default 3), `radius` (1 to 32, default 5), `scale`, `color`, `hand` (`main` = weapon hand, `off` = free hand; overrides `anchor.side` of the `.prism`).
- `projectile`: `prism`, `impact`, `speed`, `gravity`, `seek`.
- `event`: `name`. Notifies your code with `PrismAbilityEvent.Action`.
- `push`: `range` (7), `angle` (32, half angle of the cone), `strength` (1.4), `lift` (0.35). Instantly pushes creatures, items and projectiles the caster can see. Deals no damage: every creature reached fires `PrismAbilityEvent.Reach`, where your mod can add it.

Full example: `igni.prismability` and `igni_cast.prismanim` in the mod resources.


## Triggers (`.prismtrigger`)

One trigger per file:

`{ "format": 1, "on": "hit", "item": "#minecraft:swords", "prism": "mod:name", "target": "enemy" }`

- `on`: `hit`, `shoot_hit`, `use`, `hurt`, `kill`, `jump`, `fall`, `sneak`, `holding`, `wearing`, `potion`.
- `item`: id or `#tag`; without it any item counts. Required for `holding` and `wearing`.
- `effect`: potion effect, only and required with `potion`. `min`: blocks of fall with `fall` (3).
- What it does, one of the two: `ability`, or `prism` with `target`, `range`, `jumps`, `radius`, `scale`, `color`.
- `cooldown` (0.5 s), `chance` (0 to 1), `enabled` (true).
- `if`: up to 8 conditions `{ "is": "has_tag", "value": "fire_perk", "not": false }`; all must hold. The list is in [Targets and Triggers](commands.md); those of other mods are written `modid:name`.

## Animations and abilities

Uses playerAnimator (by KosmX, no longer actively maintained), included inside the jar: nothing to install.

    /prism cast <ability> [targets]
    /prism anim <animation> [players]  |  anim stop [players]

From your mod, on the server (main thread):

    PrismAbilities.cast(player, ResourceLocation.parse("witcher:igni"));   // animation + timeline
    PrismAbilities.cancel(player);                                          // if interrupted
    PrismAnimations.play(player, id);  PrismAnimations.stop(player);       // animation only

`cast` returns false if it does not exist, is on cooldown or someone cancelled the event. To apply damage at
the right moment, listen on NeoForge.EVENT_BUS:

    @SubscribeEvent
    public static void onAbility(PrismAbilityEvent.Action event) {
        if (event.getName().equals("igni_release")) { /* cone damage from event.getCaster() */ }
    }

PrismAbilityEvent.Cast can be cancelled (no energy, silenced...). The `.prismability` and `.prismanim`
formats are described in [Animations, Abilities, Triggers](other-formats.md). They go in `assets/<modid>/prism/` or in `prisms/<modid>/`.

To ship Prism inside your mod (jar in jar), add it with `jarJar(implementation(...))` in its build.gradle;
playerAnimator travels inside.

## Ability editor

**Abilities** button of the effect editor. An ability (`.prismability`) is an animation plus a list of things that happen at certain moments.

1. Pick an ability on the left or press **+ New ability**.
2. On the right set its cooldown and animation. **Create / Edit its animation** opens the animation editor.
3. Below, **+ Effect**, **+ Projectile** and **+ Event** add an action on the red line. Each action has its row; drag its block to change when it happens.
4. With an action selected, configure it on the right.
5. **Save** stores it and **Test** casts it in the world (needs operator permissions).

## Animation editor

**Animations** button of the effect editor.

1. Pick the body part by clicking on the model or in the list.
2. Drag a ring to rotate it (**E**) or an arrow to move it (**W**). Red is X, green Y and blue Z, like the fields on the right. Shift is finer. Dragging outside them turns the camera.
3. Move to another moment on the timeline and pose again: keyframes are created automatically. Drag them, right click to delete them or change their curve, double click to add them.
4. **First person hand** switches to first person to pose the free hand.
5. **Test** plays it on your player.

In **Held item and arms** (last icon of the toolbar) you choose the item in hand and whether the arms are wide, slim or like your skin. The latter only affects the preview; in game each player's skin decides.

Shortcuts: Space plays, K adds a keyframe, Del deletes, Ctrl+Z / Ctrl+Y, Ctrl+S, F resets the camera.

Projectiles only fly in game. On a dedicated server, saving leaves the files on your computer and you have to copy them to the server's `prisms/` folder.

## Chargeable abilities

Example `prismengine:charged_orb`: bind the "Charge orb" key in Controls, hold it to charge the orb and release it to shoot. The longer you charge, the bigger it is. The `charge` fields are below.

## Chargeable abilities (`charge`)

Optional block of a `.prismability`. Without it the ability is cast instantly, as always.

```json
"charge": { "min": 0.25, "max": 2, "prism": "prismengine:orb_charge", "fullPrism": "prismengine:orb_full",
            "animation": "prismengine:charge_hold", "scale": [0.7, 1.9], "strength": [0.7, 1.6], "auto": false }
```

| Field | What it does |
|---|---|
| `min` | minimum seconds held; releasing earlier does nothing and causes no cooldown (0.25) |
| `max` | seconds until fully charged (2) |
| `prism`, `fullPrism` | effect in the hand while charging and the one that replaces it when full |
| `animation` | animation while held |
| `scale` | size multiplier of effects and projectiles, at minimum and maximum charge |
| `strength` | push multiplier, same way |
| `auto` | casts by itself when full |

From another mod, on the server: `PrismAbilities.startCharge(player, id)` on press and `PrismAbilities.release(player)` on release. `charge(player)` gives the current charge (0 to 1) and the events have `getPower()` to scale damage. `cast(...)` still casts instantly, with the size written in the file.

## Effects with a target

In an ability or a trigger, the **Where** field (`target`) also accepts:

| Value | What it does |
| --- | --- |
| `enemy` | The effect appears on the enemy |
| `beam` | Leaves your hand and reaches the enemy |
| `chain` | Like `beam`, and jumps to others nearby (`jumps`, `radius`) |
| `area` | Appears on every creature around (`radius`) |

The enemy is the one that fired the trigger. Without one, it is the visible creature you are looking at, up to `range` blocks. Allies, your own pets and armor stands are never picked.

For an effect to aim well:

- Beams with `"aim": "look"` end on the target and follow it.
- Layers with `"at": "target"` appear on it.
- Layers with `orient` (like Igni's fire) turn towards it.

`prismengine:arc` is an example beam, and `/prism cast prismengine:chain_lightning` the chain. To try any effect: `/prism link <target> <prism> [jumps]`.

Effects deal no damage by themselves. From your mod, listen to `PrismAbilityEvent.Reach`, which arrives once per creature reached:

```java
NeoForge.EVENT_BUS.addListener((PrismAbilityEvent.Reach e) ->
        e.getTarget().hurt(e.getCaster().damageSources().magic(), 6 - e.getIndex()));
```

You can also use it from code: `PrismEffects.link`, `PrismEffects.chain` and `PrismTargets`.

## Triggers without code

**Triggers** button of the effect editor, or `/prism triggers`. Each trigger is a sentence: *when this happens, do that*.

- **When:** hitting, landing a projectile, right click, taking damage, killing, jumping, falling, sneaking, or while you hold an item, wear an armor or have a potion effect.
- **Item:** a specific one, a tag (`#minecraft:swords`) or any. **Pick** opens the list and **My hand** takes the one you are holding.
- **What:** cast an ability or show an effect.
- **Limits:** cooldown, chance, and enabled or not.

Pressing **Save** stores it in `prisms/<namespace>/<name>.prismtrigger` and it works in under a second. Three **disabled** examples are included (`example_chain`, `example_hit`, `example_aura`): open them, press **Disabled** to enable them and save.

```json
{"format":1,"on":"use","item":"minecraft:blaze_rod","ability":"prismengine:chain_lightning","cooldown":1.5}
```

```json
{"format":1,"on":"hit","item":"#minecraft:swords","prism":"prismengine:sword_impact","target":"enemy","chance":0.5}
```

- They apply to players, not mobs.
- A trigger does not interrupt an ability already being cast.
- With lasting conditions (`holding`, `wearing`, `potion`), a looping effect stays and is removed by itself.
- The server reads the triggers. On a dedicated server they go in its `prisms/` folder.
- A mod can ship its own in `assets/<modid>/prism/`, and they just work. To turn one off, save another with the same name and `"enabled": false`.

### Extra conditions

The **Only if** section asks for things besides the moment. All of them must hold, and each can be negated (**is / not**).

```json
{"format":1,"on":"hit","prism":"prismengine:sword_impact","target":"enemy",
 "if":[{"is":"has_tag","value":"fire_perk"},{"is":"health_below","value":"30"}]}
```

Included: `has_tag`, `health_below`, `health_above`, `enemy_health_below` (percentages), `enemy_is`, `has_effect`, `holding`, `wearing`, `sneaking`, `sprinting`, `on_ground`, `in_water`, `night`, `raining` and `dimension`. Enemy conditions fail when there is no enemy, as with lasting conditions.

With `has_tag` you can make perks without code: `/tag @p add fire_perk`.

**Your own, from your mod.** Register them on load, on client and server, and they appear in the editor list:

```java
PrismConditions.register(ResourceLocation.fromNamespaceAndPath("witcher", "perk"), "perk name",
        context -> MyPerks.isEquipped(context.player(), context.value()));
```

```json
"if":[{"is":"witcher:perk","value":"igni_master"}]
```

`context` carries the player, the enemy (or `null`) and the text written next to it. If a condition does not exist or throws, the trigger does not fire and a warning is logged once.

Client and server need the same version.
