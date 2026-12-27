# Animations (.prismanim)

Keyframes that move the body of a player. Files go in `prisms/<modid>/<name>.prismanim` or, inside a mod, in `assets/<modid>/prism/`.
Play one with `/prism anim <id>` or from an [ability](abilities.md).

```json
{
  "format": 1,
  "length": 1.0,
  "fadeIn": 0.1,
  "fadeOut": 0.2,
  "parts": {
    "rightArm": { "keys": [
      { "t": 0,   "rotation": [0, 0, 0] },
      { "t": 0.3, "rotation": [-90, -10, 0], "ease": "out" },
      { "t": 1.0, "rotation": [0, 0, 0] }
    ] }
  }
}
```

## Root

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `format` | number | required | `1` | Format version. |
| `length` | seconds | `1` | 0.05 to 600 | Length of one cycle. |
| `loop` | true/false | `false` | | Repeats until stopped. |
| `fadeIn` | seconds | `0.1` | 0 to 10 | Blend from the normal pose. |
| `fadeOut` | seconds | `0.2` | 0 to 10 | Blend back to it. |
| `parts` | object | required | see below | Keyframes of each part of the body. |
| `firstPerson` | object | none | `{ "offHand": track }` | Path of the free hand in first person. Without it hands look as in vanilla. |

## Parts

| Name | Moves |
|---|---|
| `head` | Head |
| `torso` | Torso |
| `rightArm`, `leftArm` | Arms |
| `rightLeg`, `leftLeg` | Legs |
| `body` | The whole player |

Animations are written for right handed players and mirrored for left handed ones. There is no elbow or knee bending.

## Track

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `keys` | list | required | 1 to 256 | The keyframes. |
| `aim` | true/false | `false` | | The rotation also follows where the player looks. |

## Keyframe

| Field | Type | Default | Allowed | What it does |
|---|---|---|---|---|
| `t` | seconds | required | 0 to `length` | Moment of the key. |
| `rotation` | [x,y,z] | not set | degrees | On the right arm, negative `x` raises it forward (-90 is horizontal) and negative `y` brings it to the middle (positive on the left arm). |
| `position` | [x,y,z] | not set | model pixels, +y up | Moves the part. |
| `ease` | choice | `inout` | `linear`, `in`, `out`, `inout` | How this key is reached from the previous one. |

A key may set only `rotation` or only `position`. Outside the keys, the nearest one is held.

For `firstPerson.offHand` the values mean something else: `position` is the fist in blocks `[right, up, depth]` (-z is forward) and `rotation` is `[raise, turn to the middle, roll]`.
