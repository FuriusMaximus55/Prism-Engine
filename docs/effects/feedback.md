# Light, sound and camera

These layers also take the [common fields](common.md).

## light

Light painted on blocks and entities. It casts no shadows and does not change Minecraft lighting.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `color` | list of colors | `["#FFA040"]` | 1 to 8 | Color of the light over its clip. |
| `colorStops` | list of numbers | evenly spread | 0 to 1, ascending, one per color | Where each color sits along the life. |
| `radius` | [start,end] | `[6,6]` | blocks | Reach at start and end. |
| `intensity` | number | `1` | 0 to 4 | Brightness. |
| `flicker` | per second | `0` | 0 to 60 | 0 is steady. |
| `follow` | layer index | `-1` | -1 to 15 | Travels with the first particle of that layer (0 is the first layer, it needs `space: world`). |

</div>

```json
{
  "format": 1,
  "duration": 2,
  "loop": true,
  "anchor": {
    "type": "world"
  },
  "layers": [
    {
      "type": "light",
      "color": [
        "#FFA040"
      ],
      "radius": [
        6,
        6
      ],
      "flicker": 8
    }
  ]
}
```

## sound

Plays a sound at the start of each clip.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `sound` | `modid:name` | required | any sound id | Such as `minecraft:entity.blaze.shoot`. |
| `volume` | number | `1` | 0 to 4 | The game caps loudness at 1; higher values carry further. |
| `pitch` | number | `1` | 0.5 to 2 | Lower is deeper. |
| `pitchRandom` | number | `0` | 0 to 0.5 | Each play is a bit higher or lower. |
| `range` | blocks | `24` | 1 to 256 | Distance at which it is heard. |

</div>

```json
{
  "format": 1,
  "duration": 2,
  "loop": true,
  "anchor": {
    "type": "world"
  },
  "layers": [
    {
      "type": "sound",
      "sound": "minecraft:entity.generic.explode",
      "range": 32
    }
  ]
}
```

## shake

Shakes the camera of nearby players. `curves.alpha` changes its strength.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `strength` | degrees | `1.5` | 0 to 15 | How much it shakes. |
| `frequency` | per second | `14` | 1 to 40 | How fast. |
| `life` | seconds | `0.4` | 0.05 to 30 | How long. |
| `range` | blocks | `16` | 1 to 256 | Who feels it. Weaker with distance. |

</div>

```json
{
  "format": 1,
  "duration": 2,
  "loop": true,
  "anchor": {
    "type": "world"
  },
  "layers": [
    {
      "type": "shake",
      "strength": 3,
      "life": 0.5
    }
  ]
}
```

## flash

Tints the whole screen for a moment.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `color` | list of colors | `["#FFFFFFB0","#FFFFFF00"]` | 1 to 8 | The opacity is the intensity. |
| `colorStops` | list of numbers | evenly spread | 0 to 1, ascending, one per color | Where each color sits along the life. |
| `life` | seconds | `0.3` | 0.05 to 30 | How long. |
| `range` | blocks | `16` | 1 to 256 | Who sees it. |

</div>

```json
{
  "format": 1,
  "duration": 2,
  "loop": true,
  "anchor": {
    "type": "world"
  },
  "layers": [
    {
      "type": "flash",
      "life": 0.25,
      "range": 20
    }
  ]
}
```

## camera

Zoom, lean and freeze frame.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `fov` | degrees | `0` | -40 to 40 | Negative zooms in. |
| `roll` | degrees | `0` | -15 to 15 | Leans the view. |
| `hitstop` | seconds | `0` | 0 to 0.25 | Freezes the picture, only for the carrier of the effect. The game keeps running. |
| `life` | seconds | `0.35` | 0.05 to 30 | How long zoom and lean last. |
| `who` | choice | `self` | `self`, `near` | Only the carrier, or everyone close. |
| `range` | blocks | `16` | 1 to 256 | Distance for `near`. |

</div>

```json
{
  "format": 1,
  "duration": 2,
  "loop": true,
  "anchor": {
    "type": "world"
  },
  "layers": [
    {
      "type": "camera",
      "fov": -6,
      "hitstop": 0.06,
      "life": 0.35
    }
  ]
}
```

## screen

Applies a full screen shader while the layer plays.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `shader` | `modid:name` | required | a `screen` shader | Such as `prismengine:glitch`. |
| `life` | seconds | `1` | 0.05 to 30 | How long it stays on. |
| `range` | blocks | `16` | 1 to 256 | Who sees it. |

</div>

```json
{
  "format": 1,
  "duration": 2,
  "loop": true,
  "anchor": {
    "type": "world"
  },
  "layers": [
    {
      "type": "screen",
      "shader": "prismengine:glitch",
      "life": 0.5
    }
  ]
}
```
