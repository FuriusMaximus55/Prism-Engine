# Triggers (.prismtrigger)

"When this happens to a player, do that." One trigger per file, in `prisms/<modid>/<name>.prismtrigger` or `assets/<modid>/prism/`.
The server reads them. You can also edit them in game with `/prism triggers`.

```json
{ "format": 1, "on": "hit", "item": "#minecraft:swords", "prism": "prismengine:sword_impact",
  "target": "enemy", "chance": 0.5 }
```

## Fields

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `format` | number | required | `1` | Format version. |
| `on` | choice | required | see Events | What has to happen. |
| `item` | `modid:name` or `#tag` | any | | Item involved. Required for `holding` and `wearing`. |
| `effect` | `modid:name` | | | Potion effect. Required for `potion`. |
| `min` | blocks | `3` | 0 to 256 | Height of the fall, for `fall`. |
| `ability` | `modid:name` | | | Cast an ability. Use this or `prism`. |
| `prism` | `modid:name` | | | Show an effect. |
| `target` | choice | `hand` | same as [abilities](abilities.md#prism) | Where the effect goes. |
| `scale` | number | `1` | 0.1 to 8 | Size. |
| `color` | `RRGGBB` | | | Hue. |
| `range` | blocks | `16` | 1 to 48 | How far the enemy may be. |
| `jumps` | number | `3` | 1 to 16 | For `chain`. |
| `radius` | blocks | `5` | 1 to 32 | For `area`. |
| `cooldown` | seconds | `0.5` | 0 to 3600 | Per player. |
| `chance` | number | `1` | 0 to 1 | 0.5 is half the times. |
| `enabled` | true/false | `true` | | A disabled trigger is kept but never runs. |
| `if` | list | none | up to 8 | Extra conditions, all must hold. |

## Events

| `on` | Happens when the player |
|---|---|
| `hit` | lands a melee hit |
| `shoot_hit` | hits with something thrown or shot |
| `use` | right clicks with an item |
| `hurt` | takes damage |
| `kill` | kills something |
| `jump` | jumps |
| `fall` | lands after falling `min` blocks |
| `sneak` | crouches |
| `holding` | holds the item in either hand (lasts) |
| `wearing` | wears the item (lasts) |
| `potion` | has the potion effect (lasts) |

With the lasting ones, a looping effect stays on and is removed by itself. A trigger never interrupts an ability already being cast. Triggers apply to players, not mobs.

## Conditions

```json
"if": [ { "is": "has_tag", "value": "fire_perk" }, { "is": "health_below", "value": "30", "not": false } ]
```

| Field | Default | What it does |
|---|---|---|
| `is` | required | Condition name. Those of other mods are written `modid:name`. |
| `value` | empty | What it compares with. |
| `not` | `false` | The condition must be false. |

| Condition | `value` | True when |
|---|---|---|
| `has_tag` | tag | the player has that `/tag` |
| `health_below`, `health_above` | percent | the player's health is below or above it |
| `enemy_health_below` | percent | the enemy's health is below it |
| `enemy_is` | entity id | the enemy is that mob |
| `has_effect` | effect id | the player has the potion effect |
| `holding` | item id | it is in either hand |
| `wearing` | item id | it is worn |
| `sneaking`, `sprinting`, `on_ground`, `in_water` | | the player is so |
| `night`, `raining` | | the world is so |
| `dimension` | dimension id | the player is in it |

Without an enemy, the enemy conditions are false. A condition that does not exist, or fails with an error, stops the trigger and logs one warning.
