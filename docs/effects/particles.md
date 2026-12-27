# Particles (sprites)

Small squares or 3D models that are born, move and die. The default layer type. It also takes all the [common fields](common.md).

## Emission

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `rate` | number | `0` | 0 to 2000 | Particles per second. |
| `burst` | number | `0` | 0 to 2000 | Particles born all at once when a clip starts. A sprite layer needs `rate`, `burst` or `bursts`. |
| `bursts` | list of [second,count] | none | up to 32 pairs; count 1 to 2000 | Extra bursts at exact moments. |
| `life` | seconds | `1` | 0.05 to 30 | How long each particle lives. |
| `lifeMin` | seconds | `0` | 0 up to `life` | If set, each particle lives a random time between this and `life`. |
| `space` | choice | `local` | `local`, `world` | `local`: particles move with the effect. `world`: they stay where they were born, leaving a trail. |
| `minSpeed` | blocks/s | `0` | 0 to 100 | Only emits while the entity moves at least this fast. |
| `pushable` | true/false | `true` |  | Whether `force` layers can push these particles. |

</div>

## Where they are born

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `spread` | blocks | `0` | 0 to 32 | Random offset at birth on every axis. |
| `ring` | blocks | `0` | 0 to 32 | Born on a horizontal circle of this radius. |
| `from` | choice | `point` | `point`, `body`, `burn` | `body`: on the model of the entity. `burn`: on ground burnt by a `mark` with `cone` in the same effect. `body` and `burn` need `space: world`. |
| `shape` | object | none | see [Text and pictures](#text-and-pictures) | Born on the letters of a text or the opaque pixels of an image. |

</div>

## Movement

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `velocity` | [x,y,z] | `[0,0,0]` | blocks/s | Starting speed. |
| `velocityRandom` | number | `0` | 0 to 64 | Random speed added on each axis. |
| `acceleration` | [x,y,z] | `[0,0,0]` | blocks/s² | Gravity or wind. Always in world axes, even with `orient`. |
| `drag` | number | `0` | 0 to 20 | Air friction. Higher stops them sooner. |
| `radial` | blocks/s | `0` | -64 to 64 | Speed away from the centre of the ring. Negative goes inwards. |
| `orbit` | degrees/s | `0` | -1440 to 1440 | Turns around the origin. Only with `space: local`. |
| `turbulence` | number | `0` | 0 to 64 | Swirling noise, for smoke, embers and magic. |
| `turbulenceScale` | blocks | `1` | 0.1 to 16 | Size of the swirls. |
| `attract` | number | `0` | -64 to 64 | Pull towards the emitter. Negative pushes away. |

</div>

## Appearance

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `size` | [birth,death] | `[0.2,0]` | blocks | Size over the life. |
| `sizeRandom` | number | `0` | 0 to 1 | How different each particle's size is. |
| `colorRandom` | list of colors | none | 2 to 8 colors | Each particle takes one tint from this scale, multiplied over `color`. |
| `soft` | blocks | `0` | 0 to 4 | Fades the particle where it touches a surface. Not for models, `solid` or first person. |
| `solid` | true/false | `false` |  | Covers what is behind and uses world light, instead of glowing. |
| `frames` | [columns,rows] | `[1,1]` | up to 256 frames | The texture is a sprite sheet. |
| `fps` | number | `0` | 0 to 120 | Frames per second. 0 plays the sheet once over the life. |
| `randomFrame` | true/false | `false` |  | Each particle starts on a different frame. |

</div>

## 3D models

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `model` | `modid:name` | none | `sword`, `rune`, `plane`, `rock`, `crystal`, `cube` or your `.obj` | Draws each particle as a model. Own models go in `prisms/<modid>/models/<name>.obj` (max. 20,000 triangles). |
| `face` | choice | `none` | `none`, `velocity`, `look` | Where the model points. |
| `rotation` | [x,y,z] | `[0,0,0]` | degrees | Fixed rotation. |
| `tumble` | [x,y,z] | `[0,0,0]` | degrees/s | Spinning over time. |
| `randomRotation` | degrees | `0` | 0 to 180 | Random starting angle per particle. |

</div>

## Collisions and events (need space: world)

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `collide` | choice | `none` (`die` if `onHit` is set) | `none`, `bounce`, `stop`, `die` | What happens on touching a block. |
| `bounce` | number | `0.5` | 0 to 1 | Speed kept after bouncing. |
| `onHit` | `modid:name` | none |  | Effect started where a particle first touches a block. |
| `onDeath` | `modid:name` | none |  | Effect started where a particle disappears. |

</div>

## Text and pictures

`shape` makes particles be born on letters or on an image, standing upright and facing the caster.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `text` | text | none | up to 32 characters | Words written with the game font. Use this or `image`. |
| `image` | `modid:name` | none |  | A PNG; its opaque pixels are the shape. |
| `width` | blocks | `4` | 0.1 to 32 | Width of the whole shape. |
| `write` | seconds | `0` | 0 to 30 | Time to write it from left to right. |

</div>

## Example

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
      "type": "sprites",
      "space": "world",
      "rate": 900,
      "life": 0.8,
      "size": [
        0.07,
        0.01
      ],
      "position": [
        0,
        1.2,
        4
      ],
      "orient": "flat",
      "shape": {
        "text": "HELLO",
        "width": 5,
        "write": 1
      },
      "color": [
        "#FFFFFF",
        "#40A0FF00"
      ],
      "glow": 1
    }
  ]
}
```
