# Distortion, fog, scan, wind and time

These layers also take the [common fields](common.md).

## distort

Bends the picture behind it. At most 8 at once.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `mode` | choice | `wave` | `wave`, `heat`, `lens` | Shockwave, hot air or magnifier. |
| `radius` | [start,end] | `[0.5,6]` | blocks | Size at start and end. |
| `strength` | number | `0.6` | 0 to 3 | How much it bends. |
| `thickness` | number | `0.35` | 0.05 to 1 | Width of the ring of a wave. |
| `life` | seconds | `0.6` | 0.05 to 30 | How long the wave takes. |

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
      "type": "distort",
      "mode": "wave",
      "life": 0.6,
      "radius": [
        0.5,
        7
      ],
      "strength": 0.8
    }
  ]
}
```

## fog

Real volumetric fog. `light` layers light it up.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `fill` | choice | `sphere` | `sphere`, `box`, `cylinder` | Shape of the cloud. |
| `radius` | [start,end] | `[3,3]` | blocks | Size at start and end. |
| `height` | blocks | `3` | 0 to 64 | Height of a box or cylinder. |
| `density` | number | `0.8` | 0 to 8 | How thick. |
| `softness` | number | `0.5` | 0 to 1 | Soft edges. |
| `noise` | number | `0.6` | 0 to 1 | How patchy. |
| `noiseScale` | blocks | `1.5` | 0.1 to 32 | Size of the patches. |
| `drift` | [x,y,z] | `[0,0.2,0]` | blocks/s | Movement of the patches. |
| `emission` | number | `0` | 0 to 1 | 0: only visible with light. 1: glows by itself. |
| `fade` | seconds | `0.6` | 0 to 10 | Time to appear and vanish. |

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
      "type": "fog",
      "radius": [
        3,
        3
      ],
      "density": 0.8,
      "color": [
        "#C4CCD8"
      ]
    }
  ]
}
```

## scan

A wave that lights up terrain and entities and outlines blocks.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `life` | seconds | `1` | 0.05 to 30 | Time to reach the final radius. |
| `radius` | [start,end] | `[0.5,24]` | blocks | From and to. |
| `width` | [start,end] | `[3,6]` | blocks | Length of the lit trail behind the front. |
| `grid` | number | `1` | 0 to 2 | Strength of the block outlines. 0 is a smooth wave. |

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
      "type": "scan",
      "at": "feet",
      "life": 1.5,
      "radius": [
        0.5,
        24
      ],
      "color": [
        "#40FFD0",
        "#2080FF00"
      ]
    }
  ]
}
```

## force

Invisible wind that opens a gap in fog, deflects particles of other effects and sways lights, then lets them return. Up to 4 at once. It does not move entities.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `range` | blocks | `7` | 1 to 256 | Reach of the gap. |
| `angle` | degrees | `32` | 1 to 180 | Half angle of the cone. |
| `speed` | blocks/s | `30` | 1 to 100 | Speed of the front. |
| `strength` | blocks | `1.8` | 0 to 8 | How far things move aside. |
| `lift` | blocks | `0.3` | -4 to 4 | How far they rise. |
| `hold` | seconds | `0.9` | 0 to 5 | How long the gap stays open. |
| `recover` | seconds | `3.5` | 0.1 to 10 | How long it takes to close. |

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
      "type": "force",
      "orient": "look",
      "range": 7
    }
  ]
}
```

## time

A zone where particles of any effect slow down or stop. Only `space: world` particles; mobs and blocks are not affected.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `radius` | [start,end] | `[6,6]` | blocks | Size of the zone. The first number is used. |
| `factor` | number | `0` | 0 to 1 | 0 stops, 0.25 is slow motion. |
| `life` | seconds | `4` | 0.05 to 30 | How long it lasts. |

</div>

```json
{
  "format": 1,
  "duration": 4,
  "loop": true,
  "anchor": {
    "type": "world"
  },
  "layers": [
    {
      "type": "time",
      "at": "body",
      "radius": [
        6,
        6
      ],
      "factor": 0.25,
      "life": 4
    }
  ]
}
```
