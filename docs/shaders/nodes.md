# All blocks

The 78 blocks of the shader editor, taken from the engine. The name in code is what you write as `type` in a `.prismshader`.

## Effects

<details class="block" id="flames" markdown>
<summary><b>Flames</b> <code>flames</code> <span>Complete fire in one block, wire it into the result color</span></summary>

Material and screen shaders.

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

</details>

<details class="block" id="electricity" markdown>
<summary><b>Electricity</b> <code>electricity</code> <span>Crackling lightning from top to bottom</span></summary>

Material and screen shaders.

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

</details>

<details class="block" id="vortex" markdown>
<summary><b>Vortex</b> <code>vortex</code> <span>A spinning magic portal</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `inner` | center | color | `#D9C2FF` |  |
| `outer` | edge | color | `#7A2BFF` |  |
| `speed` | speed | number | `2` | -8 to 8 |
| `twist` | twist | number | `8` | -20 to 20 |

</div>

</details>

<details class="block" id="shield" markdown>
<summary><b>Hex shield</b> <code>shield</code> <span>Honeycomb force field</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `color` | color | color | `#46C8FF` |  |
| `scale` | cells | number | `7` | 2 to 30 |
| `speed` | pulse | number | `2` | 0 to 10 |

</div>

</details>

<details class="block" id="rays" markdown>
<summary><b>Light rays</b> <code>rays</code> <span>Beams bursting from the center</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `color` | color | color | `#FFE9A8` |  |
| `count` | rays | number | `9` | 2 to 40 |
| `speed` | speed | number | `0.6` | -5 to 5 |

</div>

</details>

<details class="block" id="dissolve" markdown>
<summary><b>Dissolve</b> <code>dissolve</code> <span>Eats a picture away with a burning edge, wire age into amount</span></summary>

Material and screen shaders.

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

</details>

<details class="block" id="wobble" markdown>
<summary><b>Wobble</b> <code>wobble</code> <span>Wire into &#x27;move points&#x27; of the result: the shape trembles</span></summary>

Material shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `amount` | amount | number | `0.6` | 0 to 3 |
| `scale` | scale | number | `4` | 0.5 to 20 |
| `speed` | speed | number | `2` | 0 to 10 |

</div>

</details>

<details class="block" id="ripple" markdown>
<summary><b>Shape wave</b> <code>ripple</code> <span>Wire into &#x27;push points out&#x27; of the result: a ripple along the shape</span></summary>

Material shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `waves` | waves | number | `6` | 1 to 30 |
| `height` | height | number | `0.4` | 0 to 2 |
| `speed` | speed | number | `4` | -20 to 20 |

</div>

</details>

## Basics

<details class="block" id="age" markdown>
<summary><b>Particle age</b> <code>age</code> <span>0 when a sprite is born, 1 when it dies</span></summary>

Material shaders only.

No inputs.

</details>

<details class="block" id="random" markdown>
<summary><b>Particle random</b> <code>random</code> <span>A different number for every sprite</span></summary>

Material shaders only.

No inputs.

</details>

<details class="block" id="unique" markdown>
<summary><b>Unique position</b> <code>unique</code> <span>Wire into noise so no two sprites look the same</span></summary>

Material shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |

</div>

</details>

<details class="block" id="random_range" markdown>
<summary><b>Random number</b> <code>random_range</code> <span>A random number between min and max. Per cell: wire World position into &#x27;where&#x27; to get one per block</span></summary>

Material and screen shaders.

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

</details>

<details class="block" id="parameter" markdown>
<summary><b>Parameter</b> <code>parameter</code> <span>A number your mod code can change: ShaderParams.set(name, value)</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `name` | name | text |  |  |
| `value` | default | number | `1` | -10 to 10 |

</div>

</details>

<details class="block" id="color_parameter" markdown>
<summary><b>Color parameter</b> <code>color_parameter</code> <span>A color your mod code can change</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `name` | name | text |  |  |
| `color` | default | color | `#FF8800` |  |

</div>

</details>

<details class="block" id="color" markdown>
<summary><b>Color</b> <code>color</code> <span>A solid color</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | color | color | `#46C8FF` |  |

</div>

</details>

<details class="block" id="number" markdown>
<summary><b>Number</b> <code>number</code> <span>A single value you can wire into several inputs</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | number | `1` | 0 to 10 |

</div>

</details>

<details class="block" id="position" markdown>
<summary><b>Position</b> <code>position</code> <span>Where the pixel is: red grows to the right, green downwards</span></summary>

Material and screen shaders.

No inputs.

</details>

<details class="block" id="time" markdown>
<summary><b>Time</b> <code>time</code> <span>Seconds passing, wire it into anything that should move</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `speed` | speed | number | `1` | -5 to 5 |

</div>

</details>

<details class="block" id="image" markdown>
<summary><b>Image</b> <code>image</code> <span>A picture from textures/prism</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | image | image | `prismengine:glow` |  |
| `coords` | position | position (wire) | the surface position |  |

</div>

</details>

<details class="block" id="particle" markdown>
<summary><b>Particle color</b> <code>particle</code> <span>The color set on the layer that uses this material</span></summary>

Material shaders only.

No inputs.

</details>

## Shapes

<details class="block" id="circle" markdown>
<summary><b>Soft circle</b> <code>circle</code> <span>A round glow, the base of most particles</span></summary>

Material and screen shaders.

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

</details>

<details class="block" id="ring" markdown>
<summary><b>Ring</b> <code>ring</code> <span>A hollow circle, good for shockwaves and portals</span></summary>

Material and screen shaders.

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

</details>

<details class="block" id="gradient" markdown>
<summary><b>Fade</b> <code>gradient</code> <span>Goes from dark to light in one direction</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `towards` | bright at | choice | `top` | `top`, `bottom`, `left`, `right`, `center`, `edges` |

</div>

</details>

<details class="block" id="stripes" markdown>
<summary><b>Stripes</b> <code>stripes</code> <span>Repeating bars</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `count` | count | number | `6` | 1 to 40 |
| `softness` | softness | number | `0.3` | 0 to 0.5 |

</div>

</details>

<details class="block" id="star" markdown>
<summary><b>Star</b> <code>star</code> <span>A pointed sparkle</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `points` | points | number | `4` | 2 to 12 |
| `size` | size | number | `0.9` | 0 to 1.5 |
| `softness` | softness | number | `0.5` | 0.01 to 1 |

</div>

</details>

<details class="block" id="edges" markdown>
<summary><b>Borders</b> <code>edges</code> <span>Bright around the border, for damage or frost on screen</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `size` | size | number | `0.6` | 0.01 to 1.5 |

</div>

</details>

## Noise

<details class="block" id="clouds" markdown>
<summary><b>Clouds</b> <code>clouds</code> <span>Soft random blobs: smoke, fire, water</span></summary>

Material and screen shaders.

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

</details>

<details class="block" id="cells" markdown>
<summary><b>Cells</b> <code>cells</code> <span>Cracked pattern: energy, ice, caustics</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `scale` | scale | number | `5` | 0.5 to 30 |
| `speed` | speed | number | `1` | 0 to 5 |

</div>

</details>

<details class="block" id="sparkles" markdown>
<summary><b>Sparkles</b> <code>sparkles</code> <span>Little points that twinkle</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `scale` | scale | number | `8` | 1 to 60 |
| `amount` | amount | number | `0.3` | 0 to 1 |
| `speed` | speed | number | `2` | 0 to 10 |

</div>

</details>

## Movement

<details class="block" id="scroll" markdown>
<summary><b>Scroll</b> <code>scroll</code> <span>Slides whatever you wire it into</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `x` | sideways | number | `0` | -3 to 3 |
| `y` | downwards | number | `-0.5` | -3 to 3 |
| `offset_x` | start x (advanced) | number | `0` | -1 to 1 |
| `offset_y` | start y (advanced) | number | `0` | -1 to 1 |

</div>

</details>

<details class="block" id="distort" markdown>
<summary><b>Distort</b> <code>distort</code> <span>Bends the shape with another pattern, the key to fire</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `by` | using | wire | built in |  |
| `amount` | amount | number | `0.2` | 0 to 1 |
| `sideways` | sideways (advanced) | number | `1` | -2 to 2 |
| `downwards` | downwards (advanced) | number | `1` | -2 to 2 |

</div>

</details>

<details class="block" id="swirl" markdown>
<summary><b>Swirl</b> <code>swirl</code> <span>Twists around the center</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `twist` | twist | number | `3` | -12 to 12 |
| `speed` | spin | number | `1` | -8 to 8 |
| `x` | center x (advanced) | number | `0.5` | 0 to 1 |
| `y` | center y (advanced) | number | `0.5` | 0 to 1 |

</div>

</details>

<details class="block" id="wave" markdown>
<summary><b>Wave</b> <code>wave</code> <span>Ripples like water or heat</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `amount` | amount | number | `0.02` | 0 to 0.3 |
| `waves` | waves | number | `4` | 0.5 to 30 |
| `speed` | speed | number | `2` | -10 to 10 |

</div>

</details>

<details class="block" id="zoom" markdown>
<summary><b>Zoom</b> <code>zoom</code> <span>Makes things smaller and repeated, or bigger</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `amount` | amount | number | `2` | 0.1 to 10 |

</div>

</details>

<details class="block" id="polar" markdown>
<summary><b>Around center</b> <code>polar</code> <span>Wraps patterns in a circle</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |

</div>

</details>

<details class="block" id="pixelate" markdown>
<summary><b>Pixelate</b> <code>pixelate</code> <span>Blocky retro look</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `pixels` | pixels | number | `32` | 4 to 256 |

</div>

</details>

## Color

<details class="block" id="colorize" markdown>
<summary><b>Colorize</b> <code>colorize</code> <span>Paints a black and white shape with three colors</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | shape | wire | built in |  |
| `dark` | dark parts | color | `#200A40` |  |
| `middle` | middle | color | `#7A4BFF` |  |
| `light` | bright parts | color | `#E8DCFF` |  |
| `balance` | balance (advanced) | number | `1` | 0.1 to 4 |

</div>

</details>

<details class="block" id="brightness" markdown>
<summary><b>Brighter</b> <code>brightness</code> <span>Makes it brighter or darker</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | input | wire | built in |  |
| `amount` | amount | number | `1.5` | 0 to 5 |

</div>

</details>

<details class="block" id="sharpen" markdown>
<summary><b>Cut out</b> <code>sharpen</code> <span>Turns soft gradients into crisp shapes</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | shape | wire | built in |  |
| `level` | level | number | `0.5` | 0 to 1 |
| `softness` | softness | number | `0.1` | 0 to 0.5 |

</div>

</details>

<details class="block" id="invert" markdown>
<summary><b>Invert</b> <code>invert</code> <span>Swaps light and dark</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | input | wire | built in |  |

</div>

</details>

<details class="block" id="grayscale" markdown>
<summary><b>Black and white</b> <code>grayscale</code> <span>Removes the color</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | input | wire | built in |  |
| `amount` | amount | number | `1` | 0 to 1 |

</div>

</details>

<details class="block" id="hue" markdown>
<summary><b>Shift color</b> <code>hue</code> <span>Rotates the hue</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | input | wire | built in |  |
| `shift` | shift | number | `0.5` | 0 to 1 |

</div>

</details>

## Combine

<details class="block" id="multiply" markdown>
<summary><b>Multiply</b> <code>multiply</code> <span>Keeps only where both are bright, use it to mask</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | first | wire | built in |  |
| `b` | second | wire | built in |  |

</div>

</details>

<details class="block" id="add" markdown>
<summary><b>Add</b> <code>add</code> <span>Piles light on top of light</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | first | wire | built in |  |
| `b` | second | wire | built in |  |

</div>

</details>

<details class="block" id="subtract" markdown>
<summary><b>Subtract</b> <code>subtract</code> <span>Carves the second out of the first</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | first | wire | built in |  |
| `b` | take away | wire | built in |  |

</div>

</details>

<details class="block" id="mix" markdown>
<summary><b>Mix</b> <code>mix</code> <span>Blends two things, the amount can be a shape</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | first | wire | built in |  |
| `b` | second | wire | built in |  |
| `amount` | amount | number | `0.5` | 0 to 1 |

</div>

</details>

<details class="block" id="pulse" markdown>
<summary><b>Pulse</b> <code>pulse</code> <span>A value that goes up and down on its own</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `speed` | times/sec | number | `1` | 0 to 10 |
| `low` | lowest | number | `0.3` | 0 to 3 |
| `high` | highest | number | `1` | 0 to 3 |

</div>

</details>

## Screen

<details class="block" id="view" markdown>
<summary><b>Game view</b> <code>view</code> <span>What the player sees, wire Wave or Pixelate into its position</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |

</div>

</details>

<details class="block" id="blur" markdown>
<summary><b>Blurred view</b> <code>blur</code> <span>The player view, out of focus</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `amount` | amount | number | `0.006` | 0 to 0.03 |

</div>

</details>

<details class="block" id="split" markdown>
<summary><b>Color split</b> <code>split</code> <span>Separates red and blue, a glitch or impact look</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `amount` | amount | number | `0.008` | 0 to 0.05 |

</div>

</details>

<details class="block" id="vignette" markdown>
<summary><b>Vignette</b> <code>vignette</code> <span>Tints the borders of the view</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `color` | color | color | `#000000` |  |
| `size` | size | number | `0.7` | 0.01 to 1.5 |
| `strength` | strength | number | `1` | 0 to 1 |

</div>

</details>

<details class="block" id="film" markdown>
<summary><b>Old film</b> <code>film</code> <span>Grain and scanlines</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `grain` | grain | number | `0.12` | 0 to 0.6 |
| `lines` | scanlines | number | `0.2` | 0 to 1 |

</div>

</details>

<details class="block" id="shake" markdown>
<summary><b>Shake</b> <code>shake</code> <span>Trembling view, wire it into the position of Game view</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `amount` | amount | number | `0.03` | 0 to 0.2 |
| `speed` | speed | number | `20` | 0 to 60 |

</div>

</details>

<details class="block" id="zoom_blur" markdown>
<summary><b>Speed blur</b> <code>zoom_blur</code> <span>Streaks towards the center, for dashes and impacts</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `amount` | amount | number | `0.08` | 0 to 0.4 |

</div>

</details>

## World

<details class="block" id="depth" markdown>
<summary><b>Distance to world</b> <code>depth</code> <span>0 next to you, 1 at the chosen distance</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `range` | blocks | number | `32` | 1 to 256 |

</div>

</details>

<details class="block" id="outline" markdown>
<summary><b>Outlines</b> <code>outline</code> <span>Draws the edges of everything you see</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `color` | color | color | `#00E5FF` |  |
| `width` | width | number | `1.5` | 0.5 to 6 |
| `range` | blocks (advanced) | number | `64` | 1 to 512 |

</div>

</details>

<details class="block" id="distance_fog" markdown>
<summary><b>Distance fog</b> <code>distance_fog</code> <span>Far things fade into a color</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `color` | color | color | `#2A1040` |  |
| `near` | starts at | number | `4` | 0 to 128 |
| `far` | full at | number | `32` | 1 to 256 |

</div>

</details>

<details class="block" id="scan" markdown>
<summary><b>Scan wave</b> <code>scan</code> <span>A ring of light travelling away from you over the terrain</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `color` | color | color | `#30FFB0` |  |
| `speed` | speed | number | `14` | 0 to 60 |
| `range` | blocks | number | `40` | 4 to 128 |
| `thick` | thickness (advanced) | number | `1.2` | 0.1 to 8 |

</div>

</details>

<details class="block" id="world_position" markdown>
<summary><b>World position</b> <code>world_position</code> <span>Block coordinates under each pixel, for patterns fixed to the ground</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |

</div>

</details>

## Feedback

<details class="block" id="trails" markdown>
<summary><b>Motion trails</b> <code>trails</code> <span>Moving things leave a fading trail (visible once applied in game)</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `amount` | length | number | `0.85` | 0 to 0.98 |
| `zoom` | zoom | number | `0` | -0.05 to 0.05 |

</div>

</details>

<details class="block" id="previous" markdown>
<summary><b>Previous frame</b> <code>previous</code> <span>What this effect drew last frame</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |

</div>

</details>

## Math

<details class="block" id="divide" markdown>
<summary><b>Divide</b> <code>divide</code> <span>a / b</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | a | wire | built in |  |
| `b` | b | wire | built in |  |

</div>

</details>

<details class="block" id="power" markdown>
<summary><b>Power</b> <code>power</code> <span>Value raised to an exponent, changes contrast</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `exponent` | exponent | number | `2` | 0 to 16 |

</div>

</details>

<details class="block" id="minimum" markdown>
<summary><b>Minimum</b> <code>minimum</code> <span>The darkest of both</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | a | wire | built in |  |
| `b` | b | wire | built in |  |

</div>

</details>

<details class="block" id="maximum" markdown>
<summary><b>Maximum</b> <code>maximum</code> <span>The brightest of both</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | a | wire | built in |  |
| `b` | b | wire | built in |  |

</div>

</details>

<details class="block" id="remap" markdown>
<summary><b>Remap</b> <code>remap</code> <span>Moves a value from one range to another</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `from` | from low | number | `0` | -10 to 10 |
| `to` | from high | number | `1` | -10 to 10 |
| `low` | to low | number | `0` | -10 to 10 |
| `high` | to high | number | `1` | -10 to 10 |

</div>

</details>

<details class="block" id="clamp" markdown>
<summary><b>Clamp</b> <code>clamp</code> <span>Keeps a value inside limits</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `low` | lowest | number | `0` | -10 to 10 |
| `high` | highest | number | `1` | -10 to 10 |

</div>

</details>

<details class="block" id="math" markdown>
<summary><b>Function</b> <code>math</code> <span>Sine, absolute value, rounding and more</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `function` | function | choice | `sin` | `sin`, `cos`, `abs`, `floor`, `fract`, `sqrt`, `negate`, `round` |

</div>

</details>

<details class="block" id="step" markdown>
<summary><b>Threshold</b> <code>step</code> <span>0 below the edge, 1 above</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `edge` | edge | number | `0.5` | -10 to 10 |

</div>

</details>

<details class="block" id="modulo" markdown>
<summary><b>Modulo</b> <code>modulo</code> <span>Remainder, makes repeating ramps</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `by` | by | number | `1` | 0 to 10 |

</div>

</details>

<details class="block" id="compare" markdown>
<summary><b>If greater</b> <code>compare</code> <span>Picks one of two depending on a comparison</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `a` | if | wire | built in |  |
| `b` | above | wire | built in |  |
| `yes` | then | wire | built in |  |
| `no` | else | wire | built in |  |

</div>

</details>

<details class="block" id="distance" markdown>
<summary><b>Distance</b> <code>distance</code> <span>Distance to a point</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |
| `x` | x | number | `0.5` | -1 to 2 |
| `y` | y | number | `0.5` | -1 to 2 |

</div>

</details>

<details class="block" id="angle" markdown>
<summary><b>Angle</b> <code>angle</code> <span>Direction around the center, from 0 to 1</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `coords` | position | position (wire) | the surface position |  |

</div>

</details>

<details class="block" id="split_channel" markdown>
<summary><b>Take channel</b> <code>split_channel</code> <span>Extracts red, green, blue or alpha</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `value` | value | wire | built in |  |
| `channel` | channel | choice | `red` | `red`, `green`, `blue`, `alpha` |

</div>

</details>

<details class="block" id="combine" markdown>
<summary><b>Combine</b> <code>combine</code> <span>Builds a color or a position from four values</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `r` | red / x | number | `0` | -10 to 10 |
| `g` | green / y | number | `0` | -10 to 10 |
| `b` | blue | number | `0` | -10 to 10 |
| `a` | alpha | number | `1` | 0 to 1 |

</div>

</details>

## Code

<details class="block" id="code" markdown>
<summary><b>Code</b> <code>code</code> <span>Write GLSL: anything a shader can do. Inputs a b c d, uv, Time</span></summary>

Material and screen shaders.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `code` | code | GLSL |  |  |
| `a` | a | wire | built in |  |
| `b` | b | wire | built in |  |
| `c` | c | wire | built in |  |
| `d` | d | wire | built in |  |

</div>

</details>

## Output

<details class="block" id="material_output" markdown>
<summary><b>Result</b> <code>material_output</code> <span>What the material looks like. Black is transparent</span></summary>

Material shaders only.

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

</details>

<details class="block" id="screen_output" markdown>
<summary><b>Result</b> <code>screen_output</code> <span>What the player ends up seeing</span></summary>

Screen shaders only.

<div class="fields" markdown>

| Input | In the editor | Kind | Default | Drag range |
|---|---|---|---|---|
| `image` | picture | wire | built in |  |
| `strength` | strength | number | `1` | 0 to 1 |

</div>

</details>
