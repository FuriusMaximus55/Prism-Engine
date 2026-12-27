# Shaders

A shader decides how something is painted. Here you build it by joining blocks, without programming.

Open it with `/prism shaders`.

| Source | Modify | Color | Result |
|---|---|---|---|
| clouds, circle, image | distort, swirl, scroll | colorize, brightness | what you see |

## Two kinds

- **Material**: paints particles, trails, beams and meshes. Black is transparent.
- **Screen**: changes what the player sees, like night vision or a damage effect.

## Your first one

<div class="steps" markdown>

### New
Press `New` and pick a template such as **fire** or **portal**.

### Play with it
Drag numbers and watch the preview. Click blocks on the left to add more.

### Connect
Drag from the dot of one block to another.

### Save and use
Save it, then choose it in the `material` field of a layer. A screen shader can be tried with `/prism screen mymod:name` and removed with `/prism screen off`.

</div>

Right click adds blocks, right click on an input removes the wire, ++del++ deletes, ++f++ frames everything.
