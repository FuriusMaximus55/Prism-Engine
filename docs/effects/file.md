# File structure

An effect is a `.prism` file written in JSON. Put it in `prisms/<modid>/<name>.prism` and its id is `<modid>:<name>`.
It reloads when saved. Comments and trailing commas are not allowed, and an unknown field is an error that lists the valid ones.

Distances are in blocks, times in seconds, angles in degrees. `[x,y,z]` means sideways, up, forward.

## Root

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `format` | number | required | `1` | Format version. |
| `duration` | seconds | `1` | 0.05 to 600 | Length of one cycle. |
| `loop` | true/false | `false` |  | Start again when it ends. |
| `anchor` | object | world | see below | What the effect is attached to. |
| `layers` | list | required | 1 to 24 | The ingredients, see the layer pages. |
| `bind` | object | none | see below | Plays by itself on an item in hand. |
| `hit` | object | none | see below | Effect on mobs it reaches. |
| `react` | object | none | see below | Effects on the surfaces it reaches. |

</div>

## anchor

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `type` | choice | `world` | `world`, `entity`, `hand` | Fixed place, follows an entity, or follows its hand. |
| `side` | choice | `main` | `main`, `off` | Which hand. |
| `offset` | [x,y,z] | `[0,0,0]` | blocks | Offset from the anchor in third person and in the world. |
| `motion` | [x,y,z] | `[0,0,0]` | blocks/s | The whole effect drifts. World anchor only. |
| `firstPersonOffset` | [right,up,depth] | `[0.36,-0.28,-0.65]` | -z is forward | Place in first person when the hand is not drawn. |
| `firstPersonScale` | number | `0.4` | 0.01 to 4 | Size in first person. |
| `lock` | true/false | `false` |  | Fixes the direction at cast time: turning the camera no longer bends it. |

</div>

## bind

Only with `anchor.type: hand`. It plays on every player you see who meets the condition.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `hold` | choice | `always` | `always`, `empty`, `item`, `block`, `any` | What must be in the hand. `item` excludes blocks. |
| `items` | list | any | item ids or `#tags` | Which items. |
| `auto` | true/false | `true` |  | `false`: only filters the effects you launch yourself. |

</div>

```json
"bind": { "hold": "item", "items": ["#minecraft:swords"] }
```

## hit

Living beings inside a cone receive another effect as the front reaches them. No damage.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `prism` | `modid:name` | required |  | Effect played on them. |
| `shader` | `modid:name` | none | material shader | Painted over their model meanwhile. |
| `range` | blocks | `7` | 0.5 to 32 | Length of the cone. |
| `angle` | degrees | `30` | 1 to 180 | Half angle. |
| `speed` | blocks/s | `14` | 1 to 128 | Speed of the front. |
| `time` | seconds | `3` | 0.1 to 30 | How long the shader stays. |

</div>

## react

Looks at what is under the cone and plays effects on matching surfaces. No block changes.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `at` | seconds | `0` | 0 to 600 | Delay after the cast. |
| `range` | blocks | `7` | 0.5 to 24 | Reach. |
| `angle` | degrees | `28` | 1 to 90 | Half angle. |
| `speed` | blocks/s | `14` | 1 to 128 | Far surfaces react later. |
| `max` | number | `18` | 1 to 48 | Most reactions per cast. |
| `rules` | list | required | 1 to 16 | First match wins. |

</div>

Each rule:

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `on` | text or list | required | `water`, `lava`, block id, `#tag` | Surfaces that match. |
| `prism` | `modid:name` | required |  | Effect that appears. |
| `sound` | `modid:name` | none |  | Played once per cast. |
| `volume` | number | `0.7` | 0 to 4 |  |
| `pitch` | number | `1` | 0.5 to 2 |  |
| `char` | seconds | `0` | 0 to 60 | The block looks burning, then charred. |
| `gap` | blocks | `0` | 0 to 8 | Minimum distance between two reactions of this rule. |

</div>

```json
"react": {
  "range": 7,
  "rules": [
    { "on": "water", "prism": "prismengine:react_steam" },
    { "on": ["#minecraft:snow", "#minecraft:ice"], "prism": "prismengine:react_melt" }
  ]
}
```
