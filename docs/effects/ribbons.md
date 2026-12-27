# Trails, beams and shapes

These layers also take the [common fields](common.md).

## trail

A ribbon left behind by the effect, such as the arc of a swing.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `life` | seconds | `1` | 0.05 to 30 | How long each point of the ribbon lasts. Longer means a longer tail. |
| `width` | [start,end] | `[0.15,0]` | blocks | Width at the head and at the tail. |

</div>

```json
{
  "format": 1,
  "duration": 2,
  "loop": true,
  "anchor": {
    "type": "hand"
  },
  "layers": [
    {
      "type": "trail",
      "life": 0.45,
      "width": [
        0.45,
        0
      ],
      "color": [
        "#FFFFFF",
        "#FF4FD800"
      ],
      "glow": 1.5
    }
  ]
}
```

## beam

A straight or jagged line between two points: lightning, lasers, chains.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `aim` | choice | `offset` | `offset`, `look` | `offset`: ends at `to`. `look`: ends where you look, or on the target. |
| `to` | [x,y,z] | `[0,3,0]` | blocks | End point for `aim: offset`. |
| `length` | blocks | `12` | 0.1 to 64 | Reach for `aim: look`. |
| `width` | [start,end] | `[0.15,0]` | blocks | Width at the start and at the end. |
| `segments` | number | `16` | 2 to 64 | Pieces the line is made of. |
| `jitter` | blocks | `0.25` | 0 to 8 | How far each piece strays. 0 is a straight line. |
| `flicker` | per second | `20` | 0 to 60 | How often the zigzag changes. |
| `strands` | number | `1` | 1 to 6 | Separate lines drawn at once. |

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
      "type": "beam",
      "aim": "look",
      "length": 16,
      "jitter": 0.3,
      "strands": 3,
      "width": [
        0.14,
        0.02
      ],
      "color": [
        "#FFFFFF",
        "#8FD0FF00"
      ],
      "glow": 2
    }
  ]
}
```

## mesh

A simple 3D shape: ring, sphere, cylinder or a flat disc.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `shape` | choice | `ring` | `ring`, `sphere`, `cylinder`, `disc`, `lens`, `band` | `disc` is a vertical plane. `lens` is a disc with volume. `band` is a hoop around the edge of a lens. |
| `radius` | [start,end] | `[1,1]` | blocks | Radius at start and end. |
| `height` | blocks | `2` | 0 to 64 | Height of a cylinder, thickness of a lens, depth of a band. |
| `width` | [start,end] | `[0.15,0]` | blocks; `lens` `[1,1]`, `band` `[0.75,0.75]` | Thickness of a ring. In `lens`, where front and back meet (0 to 1). In `band`, size relative to the radius. |
| `spin` | degrees/s | `0` | -1440 to 1440 | Turns the shape. |
| `scroll` | turns/s | `0` | -16 to 16 | Slides the texture. |
| `tile` | number | `2` | 1 to 32 | Times the texture repeats around. |
| `facing` | choice | `fixed` | `fixed`, `upright`, `camera` | For discs: stays put, turns around the vertical axis, or always faces you. |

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
      "type": "mesh",
      "shape": "ring",
      "radius": [
        1.5,
        1.5
      ],
      "width": [
        0.3,
        0.3
      ],
      "spin": 90,
      "color": [
        "#B48CFF"
      ],
      "glow": 1
    }
  ]
}
```
