# Your first effect

## Play the included ones

Press ++t++ to open the chat and try these. While you type the name, the game suggests the rest.

```
/prism play prismengine:nova
/prism play prismengine:dragon
/prism play prismengine:domain
/prism play prismengine:hand_fire
```

Press ++f5++ to see yourself. Some effects repeat forever; this removes them all:

```
/prism remove all
```

## Write your own

<div class="steps" markdown>

### Create the file
In your `.minecraft` folder (or `run` if you use the source code) create `prisms/myeffects/spark.prism` and open it with Notepad.

### Paste this

```json
{
  "format": 1,
  "duration": 2,
  "loop": true,
  "anchor": {"type": "world"},
  "layers": [
    {
      "type": "sprites",
      "rate": 80,
      "life": 1,
      "velocity": [0, 1.5, 0],
      "velocityRandom": 0.5,
      "size": [0.2, 0],
      "color": ["#FFFFFF", "#40A0FF", "#2000A000"],
      "glow": 1.5
    }
  ]
}
```

### Play it

```
/prism play myeffects:spark
```

### Change something
Turn `"rate": 80` into `400` and save. The effect updates without restarting.

</div>

## What each line means

| Line | In plain words |
|---|---|
| `duration` | How long one cycle lasts, in seconds |
| `loop` | Start again when it ends |
| `anchor` | What it sticks to: `world`, `entity` or `hand` |
| `rate` | New particles per second |
| `life` | Seconds each particle lives |
| `velocity` | Where they go: `[sideways, up, forward]` |
| `velocityRandom` | How messy that movement is |
| `size` | `[at birth, at death]` in blocks |
| `color` | From birth to death. The last two digits are transparency: `00` is invisible |
| `glow` | How much it shines |

!!! tip "If it does not load"
    A mistake in the file shows an error that names the field. The usual ones: a missing comma, or a comma after the last item.
