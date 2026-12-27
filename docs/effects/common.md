# Common layer fields

Every layer is an object inside `layers`. Its `type` is `sprites` when not written.

## Place and time

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `type` | text | `sprites` | see each page | Which kind of layer it is. |
| `at` | choice | `anchor` (`feet` for marks) | `anchor`, `feet`, `body`, `target` | Point the layer comes from. `anchor` is the hand or the anchor point, `target` is the enemy the effect is aimed at. |
| `position` | [x,y,z] | `[0,0,0]` | blocks | Offset from that point: sideways, up, forward. |
| `orient` | choice | `none` | `none`, `look`, `flat` | Which way x, y and z point. `none`: world axes. `look`: z is where you look. `flat`: z is your heading, ignoring up and down. |
| `ground` | true/false | `false` |  | Sticks the emission point to the floor (up to 1.5 blocks above, 6 below). With no floor nothing is emitted. |
| `start` | seconds | `0` | 0 to 600 | When the layer begins inside the cycle. |
| `stop` | seconds | `600` | 0 to 600, after `start` | When it ends. |
| `clips` | list of [start,stop] | one clip from `start`/`stop` | 1 to 16 | Several time windows. Use it instead of `start` and `stop`, never both. |
| `curves` | object | none | see [Curves](common.md#curves) | Values that change over the cycle. |

</div>

Sound, shake, flash, light, distort, camera and force layers only take these (plus their own fields).

## Appearance

For layers that draw something.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `material` | `modid:name` | depends on the type |  | Texture or shader that paints the layer. Your own PNG goes in `prisms/<modid>/textures/<name>.png`. |
| `shader` | `modid:name` | none |  | A `.prismshader` of kind `material`. |
| `color` | list of colors | white fading out | 1 to 8 of `#RRGGBB` or `#RRGGBBAA` | Colors in order, from birth to death. The last two digits are opacity. |
| `colorStops` | list of numbers | evenly spread | 0 to 1, ascending, one per color | Where each color sits along the life. |
| `glow` | number | `0` | 0 to 4 | Bloom strength. 0 turns bloom off. |
| `glowRadius` | choice | `normal` | `tight`, `normal`, `wide` | How far the bloom spreads. Each different value on screen costs one more blur pass. |

</div>

## Curves

A curve changes a value along the cycle. Each key is `[second, value]` or `[second, value, ease]`, sorted by time, up to 32 keys.
Ease is `linear` (default), `smooth` or `step`.

| Channel | Meaning | Allowed |
|---|---|---|
| `rate` | Multiplies particles per second (sprites only) | 0 to 10 |
| `speed` | Multiplies starting speed (sprites only) | 0 to 10 |
| `size` | Multiplies size | 0 to 10 |
| `alpha` | Multiplies opacity, or strength for shake and flash | 0 to 10 |
| `x`, `y`, `z` | Moves the layer, in blocks | -64 to 64 |

```json
"curves": { "rate": [[0, 0], [1, 2, "smooth"], [2, 0]], "y": [[0, 0], [2, 3]] }
```
