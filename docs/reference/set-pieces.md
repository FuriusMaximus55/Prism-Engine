# Set pieces

## Domain, torn up ground and creatures

```
/prism play prismengine:domain
/prism play prismengine:ground_slam
/prism play prismengine:ground_throw
/prism play prismengine:dragon
/prism play prismengine:dragon_guardian
/prism play prismengine:wolf
/prism play prismengine:horse
/prism play prismengine:clone
/prism play prismengine:spectral_sword
```

The fields of the `domain`, `debris` and `creature` layers are below.

## Marks with depth and screen layer

```
/prism play prismengine:lava_crack
/prism play prismengine:void_crack
/prism play prismengine:water_well
/prism play prismengine:abyss_impact
```

A `mark` with `depth` looks like a hole (`inside`: void, lava or water). A `screen` layer applies a screen
shader during its time on the timeline. Set pieces can start other effects with `onHit` and `onEnd`.

## Shards, shapes and time

```
/prism play prismengine:ice_statue
/prism play prismengine:freeze          (look at a mob)
/prism play prismengine:break_apart
/prism play prismengine:ash
/prism play prismengine:writing
/prism play prismengine:sigil
/prism play prismengine:time_stop
```

The `shatter` and `time` layers and the sprite field `shape` are described below.

## Domain, ground and creatures (`domain`, `debris`, `creature`)

The three are set pieces: they are born when their clip starts (`start`), stay where they were cast and last `life` seconds even if the effect has already ended. They are visual only, they touch no blocks and deal no damage.

- `domain`: dome with its own sky inside and glowing cracks outside. `radius` [r, r] (0–48, the first one is used), `grow` (s to open), `fade` (s of the ending: it cracks and shatters like glass), `life`, `color` (tone of everything).
- `debris`: copies of the ground blocks that rise. `count` (1–160), `radius` [near, far], `height`, `gather` (s to rise), `drop` (second at which they are let go), `release` (`fall`|`slam`|`throw`|`burst`), `speed` (for `throw` and `burst`), `spin` (degrees/s of orbit), `size` [min, max] (1 = whole block). With `orient` `look`, thrown blocks also follow the pitch of your view. Thrown blocks go through walls.
- `creature`: particles that form a figure. The figure can be:
  - `"entity": "minecraft:horse"`: **any mob of the game or of another mod**, with its walking animations.
  - `"entity": "self"` or `"target"`: a copy of the caster or of its target.
  - `"obj": "modid:name"`: an OBJ model (for example exported from Blockbench) in `prisms/<modid>/models/name.obj` or `assets/<modid>/models/prism/name.obj`.

  Other fields: `skin` (true: uses the colors of the texture; otherwise, `color` from top to bottom), `path` (`forward`|`circle`|`stay`), `count` (100–4000), `scale` (over the real size), `gather`, `disperse`, `speed`, `height` (0 = runs along the ground), `radius` (of the circle), `size` (of each spark), `glow`.

Examples: `domain`, `ground_slam`, `ground_throw`, `dragon`, `dragon_guardian`, `wolf`, `horse`, `clone`, `spectral_sword`.

## Marks with depth, events and screen

- On a `mark` layer, `depth` (0–16 blocks) turns the picture into a hole with walls: as you move you see inside. `inside`: `void`, `lava` or `water`. `color` tints the bottom and the rim. The picture of the `material` is the shape of the hole (`prismengine:chasm`, `prismengine:pit` or an image of yours: opaque is hole). It breaks no blocks.
- `creature`: `onHit` (when it crashes into a block or creature; it disappears there) and `onEnd`. `debris`: `onHit` (when the blocks arrive) and `onEnd`. `domain`: `onEnd` (when it shatters). The value is the id of another `.prism`. Visual only: they deal no damage.
- `screen` layer: `shader` (a `.prismshader` of `kind: screen`, such as `prismengine:glitch`), `start`, `life`, `range`.

Examples: `lava_crack`, `void_crack`, `water_well`, `abyss_impact`. `dragon` and `ground_slam` already chain.

## Shards, shapes and time

- `shatter` layer: breaks into pieces the shape of `entity` (`target`, `self` or any mob) or `obj`. `style`: `ice` (ice shell that cracks and bursts), `skin` (the mob itself falls apart), `ash` (crumbles into ash from top to bottom). `hold` (s whole before breaking), `life`, `speed` (force), `scale`, `distance` (in front of you when it is not a real entity), `hide` (do not draw the real entity meanwhile), `onEnd`. Visual only: it neither damages nor kills.
- On `sprites`, `shape`: `{"text": "HELLO"}` or `{"image": "modid:name"}` (`prisms/<modid>/textures/name.png`, the opaque part is the shape), `width` (blocks), `write` (s to be written from left to right). Particles are born on the shape, facing whoever casts it.
- `time` layer: `radius`, `factor` (0 stopped, 0.25 slow motion), `life`. Slows the `space: world` particles of any effect inside the zone. It does not affect mobs, creatures or lifted blocks.

Examples: `ice_statue`, `freeze` (with a target), `break_apart`, `ash`, `time_stop`, `writing`, `sigil`.
