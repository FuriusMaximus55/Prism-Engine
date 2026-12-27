# Set pieces

These layers also take the [common fields](common.md).

Set pieces are born when their clip starts, stay where they were cast and last `life` seconds even after the effect has ended. They are visual only.

## domain

A dome with its own sky inside and glowing cracks outside, which shatters like glass at the end.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `radius` | [start,end] | `[12,12]` | 0 to 48 | Size of the dome. The first number is used. |
| `life` | seconds | `10` | 0.05 to 30 | How long it stands. |
| `grow` | seconds | `0.8` | 0.05 to 10 | Time to open. |
| `fade` | seconds | `1.2` | 0.05 to 10 | Time of the shattering at the end. |
| `onEnd` | `modid:name` | none |  | Effect started when it shatters. |

</div>

```json
{
  "format": 1,
  "duration": 10,
  "loop": true,
  "anchor": {
    "type": "world"
  },
  "layers": [
    {
      "type": "domain",
      "at": "feet",
      "life": 10,
      "radius": [
        12,
        12
      ],
      "color": [
        "#9B5CFF"
      ]
    }
  ]
}
```

## debris

Copies of the floor blocks that rise and are then let go. Visual only.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `count` | number | `40` | 1 to 160 | Blocks lifted. |
| `radius` | [start,end] | `[1.5,5]` | 0 to 48 | Nearest and farthest block taken. |
| `height` | blocks | `2.5` | 0 to 64 | How high they rise. |
| `gather` | seconds | `1` | 0.05 to 10 | Time to rise. |
| `drop` | seconds | `life` minus 1.4 | 0 to 30 | Second at which they are let go. |
| `release` | choice | `fall` | `fall`, `slam`, `throw`, `burst` | Fall, slam down, fly forward or fly apart. |
| `speed` | blocks/s | `18` | 0 to 64 | Speed for `throw` and `burst`. |
| `spin` | degrees/s | `45` | -1440 to 1440 | Orbit while floating. |
| `size` | [min,max] | `[0.35,0.9]` | 1 is a whole block | Size of the pieces. |
| `life` | seconds | `5` | 0.05 to 30 | Total duration. |
| `onHit` | `modid:name` | none |  | Effect started when the blocks arrive. |
| `onEnd` | `modid:name` | none |  | Effect started when it is over. |

</div>

```json
{
  "format": 1,
  "duration": 5,
  "loop": true,
  "anchor": {
    "type": "world"
  },
  "layers": [
    {
      "type": "debris",
      "at": "feet",
      "life": 5,
      "count": 40,
      "radius": [
        1.5,
        5
      ],
      "release": "slam"
    }
  ]
}
```

## creature

Particles that gather into the shape of a mob or a model and move.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `entity` | text | `minecraft:wolf` | any mob id, `self`, `target` | Figure to copy. |
| `obj` | `modid:name` | none |  | An OBJ model instead of `entity`. |
| `skin` | true/false | `false` |  | Use the colors of the mob's texture instead of `color`. |
| `color` | list of colors | warm white to red | 1 to 8 | From top to bottom. |
| `colorStops` | list of numbers | evenly spread | 0 to 1, ascending, one per color | Where each color sits along the life. |
| `path` | choice | `forward` | `forward`, `circle`, `stay` | How it moves. |
| `count` | number | `1400` | 100 to 4000 | Number of sparks. |
| `scale` | number | `1` | 0.05 to 6 | Size compared with the real one. |
| `size` | [start,end] | `[0.16,0.16]` | blocks | Size of each spark. |
| `speed` | blocks/s | `7` | 0 to 64 | Movement speed. |
| `height` | blocks | `2.5` | 0 to 64 | Flight height. 0 runs along the floor. |
| `radius` | [start,end] | `[5,5]` | 0 to 48 | Radius of the circle. |
| `gather` | seconds | `1.2` | 0.05 to 10 | Time to form. |
| `disperse` | seconds | `1.2` | 0.05 to 10 | Time to fall apart. |
| `life` | seconds | `7` | 0.05 to 30 | Total duration. |
| `glow` | number | `0` | 0 to 4 | Bloom strength. 0 turns bloom off. |
| `material` | `modid:name` | depends on the type |  | Texture or shader that paints the layer. Your own PNG goes in `prisms/<modid>/textures/<name>.png`. |
| `shader` | `modid:name` | none |  | A `.prismshader` of kind `material`. |
| `glowRadius` | choice | `normal` | `tight`, `normal`, `wide` | How far the bloom spreads. Each different value on screen costs one more blur pass. |
| `onHit` | `modid:name` | none |  | Effect started when it crashes into a block or creature. It disappears there. |
| `onEnd` | `modid:name` | none |  | Effect started when it is over. |

</div>

```json
{
  "format": 1,
  "duration": 7,
  "loop": true,
  "anchor": {
    "type": "world"
  },
  "layers": [
    {
      "type": "creature",
      "at": "feet",
      "orient": "flat",
      "entity": "minecraft:wolf",
      "life": 7
    }
  ]
}
```

## shatter

Breaks the shape of a mob into pieces. It does not hurt or kill anything.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `entity` | text | `target` | `target`, `self`, any mob id | What breaks. |
| `obj` | `modid:name` | none |  | An OBJ model instead. |
| `style` | choice | `ice` | `ice`, `skin`, `ash` | Ice shell that bursts, the mob itself falling apart, or crumbling to ash. |
| `hold` | seconds | `0.8` | 0 to 10 | Time whole before breaking. |
| `life` | seconds | `3.5` | 0.05 to 30 | Total duration. |
| `speed` | number | `5` | 0 to 32 | Force of the burst. |
| `scale` | number | `1` | 0.05 to 6 | Size. |
| `distance` | blocks | `3` | 0 to 32 | How far in front of you, when it is not a real entity. |
| `hide` | true/false | `false` |  | Do not draw the real entity meanwhile. |
| `onEnd` | `modid:name` | none |  | Effect started when it is over. |

</div>

```json
{
  "format": 1,
  "duration": 3.5,
  "loop": true,
  "anchor": {
    "type": "world"
  },
  "layers": [
    {
      "type": "shatter",
      "at": "feet",
      "entity": "minecraft:zombie",
      "style": "ice",
      "life": 3.5
    }
  ]
}
```
