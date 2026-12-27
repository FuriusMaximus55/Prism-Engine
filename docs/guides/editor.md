# The in-game editor

Build effects with buttons and a timeline, watching them live.

## Turn it on

Open `config/prismengine-common.toml`, set `editorEnabled = true` and restart. Then type `/prism editor`.

## Make something

<div class="steps" markdown>

### New
Press **New** and pick `empty` or a copy of an example. Copying an example is the easiest way to learn.

### Name it
Write its name in the box at the top.

### Add layers
Press **+ Add layer** and choose one.

### Tune it
Click a section on the right (Transform, Look, Emission, Motion, Color) and drag the numbers. ++shift++ makes dragging finer.

### Set the timing
On the timeline at the bottom, drag the bars to decide when each layer happens.

### Save
Press **Save** or ++ctrl+s++.

</div>

## Controls

| Action | How |
|---|---|
| Turn the camera | Drag with the left button |
| Move the camera | Drag with the right button |
| Zoom | Wheel |
| Move a layer | ++w++ |
| Resize | ++r++ |
| Center the view | ++f++ |
| Undo / redo | ++ctrl+z++ / ++ctrl+y++ |
| Pause | ++space++ |

The top bar also opens the **Shaders**, **Abilities**, **Animations** and **Triggers** editors.
