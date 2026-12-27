# Effect features

## Sound, shake, flash and light

They are normal layers: you place them on the timeline with start/stop or clips, and they accept at, position, orient and curves.
sound, shake and flash fire at the start of each clip (alpha in curves is their strength) and weaken with distance.

| Layer | Fields (def.) |
|---|---|
| sound | sound (required, e.g. "minecraft:entity.blaze.shoot"), volume (1, 0-4; the game caps at 1), pitch (1, 0.5-2), range (24) |
| shake | strength (1.5 degrees, 0-15), frequency (14 Hz), life (0.4 s), range (16) |
| flash | color (["#FFFFFFB0","#FFFFFF00"], alpha is the intensity), life (0.3 s), range (16) |
| light | color, radius [start, end] ([6,6]), intensity (1, 0-4), flicker (0 = steady), follow (index of a particle layer, -1 = none) |

Light is painted over visible blocks and entities (one screen pass for all of them); it does not touch Minecraft
lighting and casts no shadows. With follow it travels with the first particle of that layer (space world).

In `config/prismengine-common.toml` (read by each client): cameraShake (0-2), screenFlash (0-1) and
dynamicLights (0-8 lights at once, def. 4). At 0 they are disabled.

## Collisions and events (sprites only, with space "world")

- collide: none (def.) | bounce | stop (stays stuck) | die
- bounce: speed kept when bouncing (def. 0.5)
- onHit: prism that starts where a particle first touches a block (without collide, it dies)
- onDeath: prism that starts where the particle disappears

Prisms started by events play a single cycle even if they loop, inherit color and size, and have limits:
4 events per effect and tick, and 3 chained. Put them on a layer with few particles (e.g. `burst: 1`).
They collide with blocks, not with entities. Visual only: no damage and nothing gets broken.

Example: `/prism play prismengine:fireball` throws a fireball that explodes on the wall
(fireball.prism and fireball_impact.prism).

## 3D models and animated textures (sprites only)

| field | what it does |
|---|---|
| `model` | draws each particle as a model: `prismengine:sword`, `rune` (flat on the ground), `plane`, `rock`, `crystal`, `cube`, or the id of your own `.obj` |
| `face` | `none`, `velocity` (the tip points where it flies) or `look` (where you look) |
| `rotation` | [x, y, z] in degrees |
| `tumble` | [x, y, z] in degrees per second |
| `randomRotation` | random degrees per particle (0 to 180) |
| `solid` | covers what is behind and uses world light instead of glowing |
| `frames` | [columns, rows] of a sprite sheet (up to 256 frames). Works with or without a model |
| `fps` | frames per second; with 0 the sheet plays once over the particle's life |
| `randomFrame` | each particle starts on a different frame |

Your models go in `prisms/<namespace>/models/blade.obj` (in the game folder) or in `assets/<namespace>/models/prism/blade.obj`, and are used as `"model": "<namespace>:blade"`. They are centered and scaled so their longest side measures 1 (`size` rules), with a maximum of 20,000 triangles. The texture is the one in `material`; from Blockbench, export to OBJ and use its PNG.

Examples: `prismengine:swords` (swords, crystals and runes around the body) and `prismengine:sword_rain` (swords that fall, stick in the ground and raise debris).

```
/prism play prismengine:sword_rain ^ ^ ^6
/prism attach @s prismengine:swords
```

## Distortion (type: distort)

Warps the image behind it.

| field | what it does |
|---|---|
| `mode` | `wave` shockwave, `heat` hot air, `lens` magnifier |
| `radius` | [start, end] in blocks |
| `strength` | strength, 0 to 3 |
| `thickness` | width of a wave ring, 0.05 to 1 |
| `life` | seconds the wave lasts |

At most 8 are visible at once. Example: `/prism spawn prismengine:heat ^ ^ ^5`.

## Volumetric fog

```
/prism play prismengine:fog ^ ^ ^8
/prism play prismengine:toxic_cloud ^ ^ ^7
/prism play prismengine:explosion_smoke ^ ^ ^8
```

It is computed at a lower resolution: depending on `/prism quality`, at half screen with 36 steps and up to 40 volumes (high), 24 steps and 16 (medium), or a quarter screen, 14 steps and 6 (low). With more than 6 at once each one uses fewer steps (minimum 8). Overlapping fogs share the same noise, so they look like a single mass. Up to 4 `light` layers light it. No shadows or sun rays; with a shaderpack it is drawn over the final image.

Particles with `"soft": 0.3` fade against floors and walls instead of being cut.

## Entities

```
/prism attach @s prismengine:specter     afterimages (move and press F5)
/prism attach @e[type=zombie,limit=1] prismengine:fire_aura
/prism attach @s prismengine:slash       trail when attacking with a sword
/prism play prismengine:vortex ^ ^ ^5
```

- `"from": "body"` on a particle layer makes particles be born on the model.
- `ghost` leaves copies of the model; in first person you do not see your own.
- `blade` draws the slash between `base` and `tip`, measured in pixels of the item texture. If your weapon is a 3D model, adjust them.

The full format is in [Prism Format](prism-format.md), meant to be handed to an AI.

In the editor: **New** offers copies of the examples, and **Copy/Paste** (Ctrl+C / Ctrl+V) moves layers between effects.

## Ground marks and camera

**Mark (`mark`).** It sticks to the blocks below it (follows slabs and stairs, and wraps slabs, stairs and walls like a cloth, without stretching; on a lower floor it looks a bit smaller, because part of it was "spent" on the wall) and can outlive the effect. It includes three textures: `prismengine:burn`, `prismengine:crack` and `prismengine:circle`, and accepts yours and shaders.

- `blend`: `normal` covers the ground (burns, cracks); `add` adds light (embers, circles), and `glow` only works this way.
- `radius` `[start, end]` (max. 16), `grow`, `life`, `fade`, `spin`, `randomRotation`. `color` changes along `life`.
- The ground is read once, on appearing: if you break the block later, the mark does not update. Removing the effect removes its marks.

**Camera (`camera`).** `fov` (negative zooms in), `roll`, `life`, and `who`: `self` (only the carrier of the effect) or `near` (everyone close, with `range`).

`hitstop` (up to 0.25 s) freezes the picture for an instant, **only for the carrier of the effect**. It does not stop the game or the server. No effect has it unless you add it. For "on hit", use a `hit` trigger with `target: self`.

Examples: `burn_mark`, `crack`, `circle`, `heavy_hit`, and the disabled triggers `example_hitstop` (swords) and `example_stomp` (fall).

In `prismengine-common.toml`: `cameraZoom` (0 to 2) and `hitstop` (true/false). Hitstop does not act with the interface hidden (F1).

## Fire portal

- `/prism spawn prismengine:amber_portal` : opens, lasts 12 s and closes.
- `/prism spawn prismengine:amber_portal_static` : looping version.
- The fire takes the layer color, so changing `color` gives you blue portals, green ones, etc.
- The shaders are `portal_fire.prismshader` and `portal_void.prismshader`; the `twist` and `speed` values control the swirl.

## Environment reactions

Igni raises steam in water, seemingly melts snow and ice, and leaves embers on grass and plants. Aard splashes water, lifts snow, cracks ice and tears off leaves. It is all visual and no block changes. Configured with the `react` block (see [Prism Format](prism-format.md)). The editor preview does not show them because it has no real world.
