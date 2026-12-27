# All blocks

The 78 blocks of the shader editor, taken from the engine. The name in code is what you write as `type` in a `.prismshader`.

## Effects

### Flames { #flames }

`flames`. Complete fire in one block, wire it into the result color. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `speed` | speed | number | `1.4` | 0 to 5 |
| `turbulence` | wildness | number | `0.45` | 0 to 1.2 |
| `size` | size | number | `0.85` | 0.2 to 1.5 |
| `dark` | outer (advanced) | color | `#801000` |  |
| `middle` | middle | color | `#FF6A00` |  |
| `light` | core (advanced) | color | `#FFF2A0` |  |

</div>

### Electricity { #electricity }

`electricity`. Crackling lightning from top to bottom. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `color` | color | color | `#66CCFF` |  |
| `speed` | speed | number | `6` | 0 to 30 |
| `jitter` | zigzag | number | `0.6` | 0 to 1.5 |
| `thickness` | thickness (advanced) | number | `0.012` | 0.002 to 0.08 |
| `strands` | bolts | number | `2` | 1 to 6 |

</div>

### Vortex { #vortex }

`vortex`. A spinning magic portal. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `inner` | center | color | `#D9C2FF` |  |
| `outer` | edge | color | `#7A2BFF` |  |
| `speed` | speed | number | `2` | -8 to 8 |
| `twist` | twist | number | `8` | -20 to 20 |

</div>

### Hex shield { #shield }

`shield`. Honeycomb force field. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `color` | color | color | `#46C8FF` |  |
| `scale` | cells | number | `7` | 2 to 30 |
| `speed` | pulse | number | `2` | 0 to 10 |

</div>

### Light rays { #rays }

`rays`. Beams bursting from the center. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `color` | color | color | `#FFE9A8` |  |
| `count` | rays | number | `9` | 2 to 40 |
| `speed` | speed | number | `0.6` | -5 to 5 |

</div>

### Dissolve { #dissolve }

`dissolve`. Eats a picture away with a burning edge, wire age into amount. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `amount` | amount | number | `0.5` | 0 to 1 |
| `edge` | edge color | color | `#FF7A00` |  |
| `scale` | grain | number | `6` | 1 to 30 |
| `width` | edge size (advanced) | number | `0.08` | 0 to 0.4 |
| `coords` | position (advanced) | position (wire) | the surface position |  |

</div>

### Wobble { #wobble }

`wobble`. Wire into 'move points' of the result: the shape trembles. Material shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `amount` | amount | number | `0.6` | 0 to 3 |
| `scale` | scale | number | `4` | 0.5 to 20 |
| `speed` | speed | number | `2` | 0 to 10 |

</div>

### Shape wave { #ripple }

`ripple`. Wire into 'push points out' of the result: a ripple along the shape. Material shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `waves` | waves | number | `6` | 1 to 30 |
| `height` | height | number | `0.4` | 0 to 2 |
| `speed` | speed | number | `4` | -20 to 20 |

</div>

## Basics

### Particle age { #age }

`age`. 0 when a sprite is born, 1 when it dies. Material shaders only.

No inputs.

### Particle random { #random }

`random`. A different number for every sprite. Material shaders only.

No inputs.

### Unique position { #unique }

`unique`. Wire into noise so no two sprites look the same. Material shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |

</div>

### Random number { #random_range }

`random_range`. A random number between min and max. Per cell: wire World position into 'where' to get one per block. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `each` | one for | choice | `particle` | `particle`, `cell` |
| `where` | where | wire | built in |  |
| `min` | min | number | `0` | -10 to 10 |
| `max` | max | number | `1` | -10 to 10 |
| `every` | new every (s) | number | `0` | 0 to 10 |
| `seed` | seed (advanced) | number | `0` | 0 to 100 |

</div>

### Parameter { #parameter }

`parameter`. A number your mod code can change: ShaderParams.set(name, value). Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `name` | name | text |  |  |
| `value` | default | number | `1` | -10 to 10 |

</div>

### Color parameter { #color_parameter }

`color_parameter`. A color your mod code can change. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `name` | name | text |  |  |
| `color` | default | color | `#FF8800` |  |

</div>

### Color { #color }

`color`. A solid color. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | color | color | `#46C8FF` |  |

</div>

### Number { #number }

`number`. A single value you can wire into several inputs. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | number | `1` | 0 to 10 |

</div>

### Position { #position }

`position`. Where the pixel is: red grows to the right, green downwards. Material and screen shaders.

No inputs.

### Time { #time }

`time`. Seconds passing, wire it into anything that should move. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `speed` | speed | number | `1` | -5 to 5 |

</div>

### Image { #image }

`image`. A picture from textures/prism. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | image | image | `prismengine:glow` |  |
| `coords` | position | position (wire) | the surface position |  |

</div>

### Particle color { #particle }

`particle`. The color set on the layer that uses this material. Material shaders only.

No inputs.

## Shapes

### Soft circle { #circle }

`circle`. A round glow, the base of most particles. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `size` | size | number | `0.9` | 0 to 1.5 |
| `softness` | softness | number | `0.7` | 0 to 1.5 |
| `x` | center x (advanced) | number | `0.5` | 0 to 1 |
| `y` | center y (advanced) | number | `0.5` | 0 to 1 |
| `wide` | width (advanced) | number | `1` | 0.05 to 3 |
| `tall` | height (advanced) | number | `1` | 0.05 to 3 |

</div>

### Ring { #ring }

`ring`. A hollow circle, good for shockwaves and portals. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `size` | size | number | `0.65` | 0 to 1.5 |
| `thickness` | thickness | number | `0.04` | 0 to 0.5 |
| `softness` | softness | number | `0.2` | 0 to 1 |
| `x` | center x (advanced) | number | `0.5` | 0 to 1 |
| `y` | center y (advanced) | number | `0.5` | 0 to 1 |

</div>

### Fade { #gradient }

`gradient`. Goes from dark to light in one direction. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `towards` | bright at | choice | `top` | `top`, `bottom`, `left`, `right`, `center`, `edges` |

</div>

### Stripes { #stripes }

`stripes`. Repeating bars. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `count` | count | number | `6` | 1 to 40 |
| `softness` | softness | number | `0.3` | 0 to 0.5 |

</div>

### Star { #star }

`star`. A pointed sparkle. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `points` | points | number | `4` | 2 to 12 |
| `size` | size | number | `0.9` | 0 to 1.5 |
| `softness` | softness | number | `0.5` | 0.01 to 1 |

</div>

### Borders { #edges }

`edges`. Bright around the border, for damage or frost on screen. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `size` | size | number | `0.6` | 0.01 to 1.5 |

</div>

## Noise

### Clouds { #clouds }

`clouds`. Soft random blobs: smoke, fire, water. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `scale` | scale | number | `4` | 0.5 to 30 |
| `detail` | detail (advanced) | number | `4` | 1 to 8 |
| `roughness` | roughness (advanced) | number | `0.5` | 0 to 1 |
| `flow` | flow (advanced) | number | `0` | -5 to 5 |
| `seed` | variation (advanced) | number | `0` | 0 to 100 |

</div>

### Cells { #cells }

`cells`. Cracked pattern: energy, ice, caustics. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `scale` | scale | number | `5` | 0.5 to 30 |
| `speed` | speed | number | `1` | 0 to 5 |

</div>

### Sparkles { #sparkles }

`sparkles`. Little points that twinkle. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `scale` | scale | number | `8` | 1 to 60 |
| `amount` | amount | number | `0.3` | 0 to 1 |
| `speed` | speed | number | `2` | 0 to 10 |

</div>

## Movement

### Scroll { #scroll }

`scroll`. Slides whatever you wire it into. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `x` | sideways | number | `0` | -3 to 3 |
| `y` | downwards | number | `-0.5` | -3 to 3 |
| `offset_x` | start x (advanced) | number | `0` | -1 to 1 |
| `offset_y` | start y (advanced) | number | `0` | -1 to 1 |

</div>

### Distort { #distort }

`distort`. Bends the shape with another pattern, the key to fire. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `by` | using | wire | built in |  |
| `amount` | amount | number | `0.2` | 0 to 1 |
| `sideways` | sideways (advanced) | number | `1` | -2 to 2 |
| `downwards` | downwards (advanced) | number | `1` | -2 to 2 |

</div>

### Swirl { #swirl }

`swirl`. Twists around the center. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `twist` | twist | number | `3` | -12 to 12 |
| `speed` | spin | number | `1` | -8 to 8 |
| `x` | center x (advanced) | number | `0.5` | 0 to 1 |
| `y` | center y (advanced) | number | `0.5` | 0 to 1 |

</div>

### Wave { #wave }

`wave`. Ripples like water or heat. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `amount` | amount | number | `0.02` | 0 to 0.3 |
| `waves` | waves | number | `4` | 0.5 to 30 |
| `speed` | speed | number | `2` | -10 to 10 |

</div>

### Zoom { #zoom }

`zoom`. Makes things smaller and repeated, or bigger. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `amount` | amount | number | `2` | 0.1 to 10 |

</div>

### Around center { #polar }

`polar`. Wraps patterns in a circle. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |

</div>

### Pixelate { #pixelate }

`pixelate`. Blocky retro look. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `pixels` | pixels | number | `32` | 4 to 256 |

</div>

## Color

### Colorize { #colorize }

`colorize`. Paints a black and white shape with three colors. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | shape | wire | built in |  |
| `dark` | dark parts | color | `#200A40` |  |
| `middle` | middle | color | `#7A4BFF` |  |
| `light` | bright parts | color | `#E8DCFF` |  |
| `balance` | balance (advanced) | number | `1` | 0.1 to 4 |

</div>

### Brighter { #brightness }

`brightness`. Makes it brighter or darker. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | input | wire | built in |  |
| `amount` | amount | number | `1.5` | 0 to 5 |

</div>

### Cut out { #sharpen }

`sharpen`. Turns soft gradients into crisp shapes. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | shape | wire | built in |  |
| `level` | level | number | `0.5` | 0 to 1 |
| `softness` | softness | number | `0.1` | 0 to 0.5 |

</div>

### Invert { #invert }

`invert`. Swaps light and dark. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | input | wire | built in |  |

</div>

### Black and white { #grayscale }

`grayscale`. Removes the color. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | input | wire | built in |  |
| `amount` | amount | number | `1` | 0 to 1 |

</div>

### Shift color { #hue }

`hue`. Rotates the hue. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | input | wire | built in |  |
| `shift` | shift | number | `0.5` | 0 to 1 |

</div>

## Combine

### Multiply { #multiply }

`multiply`. Keeps only where both are bright, use it to mask. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | first | wire | built in |  |
| `b` | second | wire | built in |  |

</div>

### Add { #add }

`add`. Piles light on top of light. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | first | wire | built in |  |
| `b` | second | wire | built in |  |

</div>

### Subtract { #subtract }

`subtract`. Carves the second out of the first. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | first | wire | built in |  |
| `b` | take away | wire | built in |  |

</div>

### Mix { #mix }

`mix`. Blends two things, the amount can be a shape. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | first | wire | built in |  |
| `b` | second | wire | built in |  |
| `amount` | amount | number | `0.5` | 0 to 1 |

</div>

### Pulse { #pulse }

`pulse`. A value that goes up and down on its own. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `speed` | times/sec | number | `1` | 0 to 10 |
| `low` | lowest | number | `0.3` | 0 to 3 |
| `high` | highest | number | `1` | 0 to 3 |

</div>

## Screen

### Game view { #view }

`view`. What the player sees, wire Wave or Pixelate into its position. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |

</div>

### Blurred view { #blur }

`blur`. The player view, out of focus. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `amount` | amount | number | `0.006` | 0 to 0.03 |

</div>

### Color split { #split }

`split`. Separates red and blue, a glitch or impact look. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `amount` | amount | number | `0.008` | 0 to 0.05 |

</div>

### Vignette { #vignette }

`vignette`. Tints the borders of the view. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `color` | color | color | `#000000` |  |
| `size` | size | number | `0.7` | 0.01 to 1.5 |
| `strength` | strength | number | `1` | 0 to 1 |

</div>

### Old film { #film }

`film`. Grain and scanlines. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `grain` | grain | number | `0.12` | 0 to 0.6 |
| `lines` | scanlines | number | `0.2` | 0 to 1 |

</div>

### Shake { #shake }

`shake`. Trembling view, wire it into the position of Game view. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `amount` | amount | number | `0.03` | 0 to 0.2 |
| `speed` | speed | number | `20` | 0 to 60 |

</div>

### Speed blur { #zoom_blur }

`zoom_blur`. Streaks towards the center, for dashes and impacts. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `amount` | amount | number | `0.08` | 0 to 0.4 |

</div>

## World

### Distance to world { #depth }

`depth`. 0 next to you, 1 at the chosen distance. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `range` | blocks | number | `32` | 1 to 256 |

</div>

### Outlines { #outline }

`outline`. Draws the edges of everything you see. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `color` | color | color | `#00E5FF` |  |
| `width` | width | number | `1.5` | 0.5 to 6 |
| `range` | blocks (advanced) | number | `64` | 1 to 512 |

</div>

### Distance fog { #distance_fog }

`distance_fog`. Far things fade into a color. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `color` | color | color | `#2A1040` |  |
| `near` | starts at | number | `4` | 0 to 128 |
| `far` | full at | number | `32` | 1 to 256 |

</div>

### Scan wave { #scan }

`scan`. A ring of light travelling away from you over the terrain. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `color` | color | color | `#30FFB0` |  |
| `speed` | speed | number | `14` | 0 to 60 |
| `range` | blocks | number | `40` | 4 to 128 |
| `thick` | thickness (advanced) | number | `1.2` | 0.1 to 8 |

</div>

### World position { #world_position }

`world_position`. Block coordinates under each pixel, for patterns fixed to the ground. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |

</div>

## Feedback

### Motion trails { #trails }

`trails`. Moving things leave a fading trail (visible once applied in game). Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `amount` | length | number | `0.85` | 0 to 0.98 |
| `zoom` | zoom | number | `0` | -0.05 to 0.05 |

</div>

### Previous frame { #previous }

`previous`. What this effect drew last frame. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |

</div>

## Math

### Divide { #divide }

`divide`. a / b. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | a | wire | built in |  |
| `b` | b | wire | built in |  |

</div>

### Power { #power }

`power`. Value raised to an exponent, changes contrast. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `exponent` | exponent | number | `2` | 0 to 16 |

</div>

### Minimum { #minimum }

`minimum`. The darkest of both. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | a | wire | built in |  |
| `b` | b | wire | built in |  |

</div>

### Maximum { #maximum }

`maximum`. The brightest of both. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | a | wire | built in |  |
| `b` | b | wire | built in |  |

</div>

### Remap { #remap }

`remap`. Moves a value from one range to another. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `from` | from low | number | `0` | -10 to 10 |
| `to` | from high | number | `1` | -10 to 10 |
| `low` | to low | number | `0` | -10 to 10 |
| `high` | to high | number | `1` | -10 to 10 |

</div>

### Clamp { #clamp }

`clamp`. Keeps a value inside limits. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `low` | lowest | number | `0` | -10 to 10 |
| `high` | highest | number | `1` | -10 to 10 |

</div>

### Function { #math }

`math`. Sine, absolute value, rounding and more. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `function` | function | choice | `sin` | `sin`, `cos`, `abs`, `floor`, `fract`, `sqrt`, `negate`, `round` |

</div>

### Threshold { #step }

`step`. 0 below the edge, 1 above. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `edge` | edge | number | `0.5` | -10 to 10 |

</div>

### Modulo { #modulo }

`modulo`. Remainder, makes repeating ramps. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `by` | by | number | `1` | 0 to 10 |

</div>

### If greater { #compare }

`compare`. Picks one of two depending on a comparison. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | if | wire | built in |  |
| `b` | above | wire | built in |  |
| `yes` | then | wire | built in |  |
| `no` | else | wire | built in |  |

</div>

### Distance { #distance }

`distance`. Distance to a point. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `x` | x | number | `0.5` | -1 to 2 |
| `y` | y | number | `0.5` | -1 to 2 |

</div>

### Angle { #angle }

`angle`. Direction around the center, from 0 to 1. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |

</div>

### Take channel { #split_channel }

`split_channel`. Extracts red, green, blue or alpha. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `channel` | channel | choice | `red` | `red`, `green`, `blue`, `alpha` |

</div>

### Combine { #combine }

`combine`. Builds a color or a position from four values. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `r` | red / x | number | `0` | -10 to 10 |
| `g` | green / y | number | `0` | -10 to 10 |
| `b` | blue | number | `0` | -10 to 10 |
| `a` | alpha | number | `1` | 0 to 1 |

</div>

## Code

### Code { #code }

`code`. Write GLSL: anything a shader can do. Inputs a b c d, uv, Time. Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `code` | code | GLSL |  |  |
| `a` | a | wire | built in |  |
| `b` | b | wire | built in |  |
| `c` | c | wire | built in |  |
| `d` | d | wire | built in |  |

</div>

## Output

### Result { #material_output }

`material_output`. What the material looks like. Black is transparent. Material shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `color` | color | color | `#FFFFFF` |  |
| `shape` | shape | number | `1` | 0 to 1 |
| `brightness` | brightness | number | `1` | 0 to 5 |
| `tint` | layer color | choice | `yes` | `yes`, `no` |
| `blend` | look | choice | `glow` | `glow`, `solid` |
| `push` | push out | wire | built in |  |
| `offset` | move points (advanced) | wire | built in |  |
| `strength` | move amount (advanced) | number | `0.5` | 0 to 4 |

</div>

### Result { #screen_output }

`screen_output`. What the player ends up seeing. Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `strength` | strength | number | `1` | 0 to 1 |

</div>
