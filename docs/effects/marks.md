# Ground marks and holes

These layers also take the [common fields](common.md).

## mark

Sticks to the blocks below it, wrapping slabs, stairs and walls. It can outlive the effect. The floor is read once, when it appears.

<div class="fields" markdown>

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `radius` | [start,end] | `[1.5,1.5]` | 0 to 16 | Radius when it appears and once grown. |
| `grow` | seconds | `0.15` | 0 to 10 | Time to reach the second radius. |
| `life` | seconds | `8` | 0.05 to 30 | How long it stays. |
| `fade` | seconds | `2` | 0 to 30 | Time to disappear at the end. |
| `blend` | choice | `normal` | `normal`, `add` | `normal` covers the floor. `add` adds light; `glow` only works with it. |
| `spin` | degrees/s | `0` | -1440 to 1440 | Turns it. |
| `randomRotation` | degrees | `0` | 0 to 180 | Random starting angle. |
| `cone` | [length,half angle] | none | blocks, degrees | Fan shaped mark only where a cone from the hand reaches the floor. |
| `on` | text or list | everywhere | `water`, `lava`, block ids, `#tags` | Only paints on these blocks. |
| `except` | text or list | none | same | Paints on everything except these. |
| `depth` | blocks | `0` | 0 to 16 | Turns the picture into a hole with walls. It breaks no blocks. |
| `inside` | choice | `void` | `void`, `lava`, `water` | What is at the bottom of the hole. |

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
      "type": "mark",
      "at": "feet",
      "material": "prismengine:chasm",
      "radius": [
        3,
        3
      ],
      "depth": 1.6,
      "inside": "lava",
      "color": [
        "#FF7020"
      ]
    }
  ]
}
```
