# Abilities (.prismability)

A timeline: an animation plus things that happen at given moments. Files go in `prisms/<modid>/<name>.prismability` or `assets/<modid>/prism/`.
Cast one with `/prism cast <id>`, with a [trigger](triggers.md) or from [Java](../reference/java-api.md).

```json
{
  "format": 1,
  "cooldown": 1.2,
  "actions": [
    { "at": 0.0, "type": "prism", "prism": "prismengine:nova", "target": "self" },
    { "at": 0.4, "type": "projectile", "prism": "prismengine:orb_shot", "impact": "prismengine:orb_impact", "speed": 26 },
    { "at": 0.4, "type": "push", "range": 6, "strength": 1.4 }
  ]
}
```

## Root

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `format` | number | required | `1` | Format version. |
| `animation` | `modid:name` | none | a `.prismanim` | Played by the caster. |
| `cooldown` | seconds | `0` | 0 to 3600 | Wait before the same caster can use it again. |
| `actions` | list | empty | up to 64 | What happens. |
| `charge` | object | none | see below | Hold and release. |

## Every action

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `at` | seconds | `0` | 0 to 60 | Time after the cast. |
| `type` | choice | `prism` | `prism`, `projectile`, `event`, `push` | What kind of action. |

## prism

Plays an effect.

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `prism` | `modid:name` | required | | Effect. |
| `target` | choice | `hand` | see below | Where it starts. |
| `scale` | number | `1` | 0.1 to 8 | Size of this cast. |
| `color` | `RRGGBB` | keeps its own | | Changes the hue; whites and brightness stay. |
| `hand` | choice | from the file | `main`, `off` | Overrides `anchor.side`. |
| `range` | blocks | `16` | 1 to 48 | How far the enemy may be. |
| `jumps` | number | `3` | 1 to 16 | Extra enemies of `chain`. |
| `radius` | blocks | `5` | 1 to 32 | Reach of `area`. |

| `target` | Where the effect goes |
|---|---|
| `hand` | The caster's hand |
| `self` | The caster |
| `front` | 3 blocks ahead |
| `look` | Where the caster looks |
| `enemy` | On the enemy |
| `beam` | From the hand to the enemy |
| `chain` | From the hand to the enemy, then jumps to others |
| `area` | On every creature around |

The enemy is the one that fired the trigger. Otherwise it is the visible creature you look at. Allies, your pets and armor stands are never picked.

## projectile

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `prism` | `modid:name` | required | | Effect that flies. |
| `impact` | `modid:name` | none | | Effect where it ends. |
| `speed` | blocks/s | `20` | 1 to 200 | Speed. |
| `gravity` | blocks/s² | `0` | -50 to 50 | Downward pull. |
| `seek` | true/false | `false` | | Chases the entity in front of the caster. |

## event

Tells your code that the moment has come. It fires `PrismAbilityEvent.Action`.

| Field | Type | Default | What it does |
|---|---|---|---|
| `name` | text | required | The name your mod checks. |

## push

Shoves creatures, items and projectiles the caster can see. It deals no damage; every creature reached fires `PrismAbilityEvent.Reach`.

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `range` | blocks | `7` | 1 to 48 | Length of the cone. |
| `angle` | degrees | `32` | 1 to 180 | Half angle. |
| `strength` | number | `1.4` | 0 to 8 | Force. |
| `lift` | number | `0.35` | -4 to 4 | Upward part. |

## charge

With this block the ability is held and released. `/prism cast` still casts it at once.

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `min` | seconds | `0.25` | 0 to 30 | Released sooner, nothing happens and there is no cooldown. |
| `max` | seconds | `2` | 0.1 to 30, not below `min` | Time to full power. |
| `prism` | `modid:name` | none | | Effect held while charging. |
| `fullPrism` | `modid:name` | none | | Replaces it when full. |
| `animation` | `modid:name` | none | | Animation while holding. |
| `scale` | [least, full] | `[1,1]` | 0.1 to 8 | Size of effects and projectiles. |
| `strength` | [least, full] | `[1,1]` | 0.1 to 8 | Push force. |
| `auto` | true/false | `false` | | Goes off by itself when full. |

```json
"charge": { "min": 0.25, "max": 2, "prism": "prismengine:orb_charge", "fullPrism": "prismengine:orb_full",
            "scale": [0.7, 1.9], "strength": [0.7, 1.6] }
```
