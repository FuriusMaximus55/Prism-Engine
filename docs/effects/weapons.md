# Blade and afterimages

These layers also take the [common fields](common.md).

## blade

The slash drawn by the weapon in the hand. In first person the effect needs `anchor.type: hand`.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `life` | seconds | `0.25` | 0.05 to 30 | How long the slash lasts. |
| `base` | [x,y] | `[5,5]` | item texture pixels | Where the blade starts on the item. |
| `tip` | [x,y] | `[15,15]` | item texture pixels | Where it ends. |
| `swing` | true/false | `true` |  | `true`: only while attacking. |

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
      "type": "blade",
      "life": 0.25,
      "color": [
        "#FFFFFF",
        "#46C8FF00"
      ],
      "glow": 1
    }
  ]
}
```

## ghost

Afterimages of the entity, cut out with its textures. You do not see your own in first person. A custom `shader` loses the cutout.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `life` | seconds | `0.4` | 0.05 to 30 | How long each image lasts. |
| `interval` | seconds | `0.08` | 0.03 to 2 | Time between images. |
| `minSpeed` | blocks/s | `1` | 0 to 100 | Speed needed to leave images. 0 means always. |
| `rim` | number | `0.6` | 0 to 1 | Higher shows mostly the outline. |

</div>

```json
{
  "format": 1,
  "duration": 2,
  "loop": true,
  "anchor": {
    "type": "entity"
  },
  "layers": [
    {
      "type": "ghost",
      "life": 0.4,
      "interval": 0.08,
      "color": [
        "#6FB8FF90",
        "#7040FF00"
      ],
      "glow": 0.6
    }
  ]
}
```
