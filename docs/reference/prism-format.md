# Effect files (.prism)

## Root

| field | value |
|---|---|
| `format` | `1` (required) |
| `duration` | length of one cycle, 0.05 to 600 |
| `loop` | `true` / `false` |
| `anchor` | `{ "type": "world" \| "entity" \| "hand", "side": "main" \| "off", "offset": [x,y,z], "motion": [x,y,z], "firstPersonOffset": [x,y,z], "firstPersonScale": 0.4, "lock": false }` |
| `bind` | only with `hand`: `{ "hold": "always"\|"empty"\|"item"\|"block"\|"any", "items": ["#minecraft:swords"], "auto": true }` |
| `hit` | `{ "prism": "mod:effect", "shader": "mod:material", "range": 7, "angle": 30, "speed": 14, "time": 3 }` |
| `layers` | list of 1 to 24 layers |

With `"lock": true` the effect is a throw: layers whose `orient` is not `none` stay at the point and direction it was cast from, even if you move the camera or walk. Layers without `orient` keep following the caster.

## Common to all layers

`type`, `at` (`anchor`\|`feet`\|`body`\|`target`), `start` and `stop` or `clips` `[[start,end]]`, `position` `[x,y,z]`, `orient` (`none`\|`look`\|`flat`, with the last two z points forward), `ground`, `curves`.

`curves`: `{ "rate"|"speed"|"size"|"alpha"|"x"|"y"|"z": [[time, value, "linear"|"smooth"|"step"]] }`.

Layers that are drawn (`sprites`, `trail`, `beam`, `mesh`, `scan`, `blade`, `ghost`) also accept `material`, `shader`, `color` (1 to 8, spread over the lifetime), `glow` (0 to 4), `glowRadius` (`tight`\|`normal`\|`wide`).

## Types

**sprites** (particles): `space` (`local` follows the effect, `world` leaves a trace), `rate`, `burst`, `bursts` `[[t,amount]]`, `life`, `spread`, `ring`, `radial`, `velocity`, `velocityRandom`, `acceleration`, `drag`, `orbit` (local only), `size` `[start,end]`.
- Per particle randomness: `lifeMin` (each one lasts between `lifeMin` and `life`), `sizeRandom` (0–1, how much the size varies), `colorRandom` (2 to 8 colors; each particle takes a tint from that scale, which multiplies `color`).
- On `sound` layers: `pitchRandom` (0–0.5) makes each playback a bit higher or lower.
- In the shader graph, the **Random number** block gives a number between `min` and `max`: one per particle (`each: particle`) or one per cell of whatever you connect to `where` (`each: cell`; with *World position* you get one per block). `every` > 0 changes it every that many seconds.
- Forces: `turbulence` (0 to 64), `turbulenceScale` (size of the swirls), `attract` (towards the emitter; negative repels).
- `minSpeed`: only emits while the entity moves at that speed.
- `from`: `point` or `body` (born on the model of the entity; requires `space: world`).
- Collision (requires `space: world`): `collide` (`none`\|`bounce`\|`stop`\|`die`), `bounce`, `onHit`, `onDeath`.
- `soft`: blocks over which the particle fades when touching a surface (not on models or `solid`, nor in first person).
- Look: `frames` `[columns,rows]`, `fps`, `randomFrame`, `model`, `face` (`none`\|`velocity`\|`look`), `rotation`, `tumble`, `randomRotation`, `solid`.

**trail** (ribbon that follows the effect): `life`, `width` `[head,tail]`.

**beam**: `aim` (`offset`\|`look`; with `look` it ends on the target if there is one), `to`, `length`, `width`, `segments`, `jitter`, `flicker`, `strands`.

On a `mark` layer, `cone` `[length, half angle]` leaves a fan shaped mark only where a cone cast from the hand reaches the ground, depending on where you aim. The material receives the burnt ends in the color (see `scorch_fan.prismshader`).

A sprite with `"from": "burn"` (and `space` `world`) is born on the ground burnt by a mark with `cone` of the same effect, while it is still hot; `rate` is its pace and `start` when it begins.

**mesh**: `shape` (`ring`\|`sphere`\|`cylinder`\|`disc`\|`lens`\|`band`), `radius` `[a,b]`, `height`, `width` (ring), `spin`, `scroll`, `tile`.

`lens` is like `disc` but with volume: `height` is the total thickness and `width[0]` (0 to 1) where the front and back faces meet.

`band` is a rounded hoop that wraps the edge of a `lens`: `height` is its width from front to back and `width[0]` its size relative to `radius`.

`disc` is a vertical plane facing forward (uses `orient`), with half side `radius`; `facing` decides whether it turns towards the player: `fixed` (default, does not turn), `upright` (turns around the vertical axis, stays standing) or `camera` (looks at you from any angle). Its shape is drawn by its material (see `amber_portal.prism`).

**blade** (trail of the weapon in hand): `life`, `base` and `tip` (pixels of the item texture, 0 to 16), `swing` (only when attacking). In first person it requires `anchor.type: hand`.

**ghost** (afterimages of the model, cut out with its textures; `material` is not used, and a custom `shader` loses the cutout): `life`, `interval`, `minSpeed` (blocks/s, 1 by default), `rim` (0 to 1, makes faces seen head on transparent). Not visible in first person on yourself.

**scan** (wave over the blocks): `life`, `radius`, `width`, `grid`.

**distort**: `mode` (`wave`\|`heat`\|`lens`), `radius`, `strength` (0 to 3), `thickness`, `life`.

**fog** (volumetric fog): `fill` (`sphere`\|`box`\|`cylinder`), `radius` `[start,end]`, `height` (box and cylinder), `density` (0 to 8), `softness` (0 to 1), `noise` (wisps, 0 to 1), `noiseScale` (blocks), `drift` `[x,y,z]`, `emission` (0, default: only visible with the light it receives; 1: glows by itself), `color` (with alpha), `fade` (seconds to appear and dissipate). `light` layers light it.

**light**: `color`, `radius`, `intensity`, `flicker`, `follow` (index of a particle layer).

**sound**: `sound`, `volume`, `pitch`, `range`. **shake**: `strength`, `frequency`, `life`, `range`. **flash**: `color`, `life`, `range`.

## Example

```json
{"format":1,"duration":2,"loop":true,"anchor":{"type":"entity"},"layers":[
  {"type":"sprites","space":"world","from":"body","rate":40,"life":0.8,"turbulence":2,
   "size":[0.15,0],"color":["#FFFFFF","#40A0FF00"],"glow":1}
]}
```

## Wind: `force` layer

A wave that **pushes aside** what other effects have in the air and lets it come back: it opens a gap in fog, deflects particles and sways lights. It moves nothing for good and is not drawn.

- `range` (7), `angle` (32, half angle of the gap), `speed` (30, blocks/s of the front), `strength` (1.8, blocks things move aside), `lift` (0.3, blocks they rise), `hold` (0.9, seconds open), `recover` (3.5, seconds to close). Uses `orient: "look"`.
- A `sprites` layer with `"pushable": false` is not moved.
- Up to 4 at once. It does not move entities (that is the `push` action) and does not act in the editor preview.

## Environment reactions (`react`)

Optional block at the root of a `.prism`. When the effect is cast, it looks at what is under the cone and plays another prism on every matching surface. It is visual only: no block changes.

```json
"react": {
  "range": 7, "angle": 28, "speed": 13, "max": 18,
  "rules": [
    { "on": "water", "prism": "prismengine:react_steam", "sound": "minecraft:block.fire.extinguish" },
    { "on": ["#minecraft:snow", "#minecraft:ice"], "prism": "prismengine:react_melt" }
  ]
}
```

| Field | What it does |
|---|---|
| `at` | seconds from the cast until the effect starts (0) |
| `range`, `angle` | reach in blocks and half angle of the cone (7, 28) |
| `speed` | blocks per second of the front; far things react later (14) |
| `max` | maximum reactions per cast, 1 to 48 (18) |
| `rules[].on` | `"water"`, `"lava"`, a block id or a `#tag`; text or list. The first matching rule wins |
| `rules[].prism` | effect that appears on the surface, facing the way it was cast |
| `rules[].sound`, `volume`, `pitch` | sound played only once per cast |
| `rules[].char` | seconds the block itself looks burning and then charred, 0 to 60 (0). Meant for plants and leaves; the block does not change |
| `rules[].gap` | minimum distance in blocks between two reactions of that rule, so large marks do not pile up (0) |

`mark` layers accept `"on"`, with the same syntax as `rules[].on`: the mark is only painted on those blocks and is cut off on the rest. `"except"` is the opposite: it is painted on everything but those blocks.

## `mark` and `camera` layers

- `mark`: `material`, `shader`, `color`, `glow`, `blend` (`normal`|`add`), `radius` [a, b] (0–16), `grow` (s), `life` (s), `fade` (s), `spin` (degrees/s), `randomRotation`. `at` is `feet` by default. `orient` `look`/`flat` turns it with whoever casts it.
- `camera`: `fov` (−40 to 40), `roll` (−15 to 15), `hitstop` (0 to 0.25 s), `life`, `who` (`self`|`near`), `range`.
- Both fire at the start of every clip.

- `colorStops`: optional, as many positions as colors, from 0 to 1 and in order. Without it colors are spread evenly.

## Field reference

JSON without comments. An unknown field is an error.

Root: format (1), duration (s, 0.05-600, def. 1), loop (def. false), anchor, layers (1-24).

anchor:
- type: world | entity | hand (def. world)
- side: main | off
- offset: [x,y,z] blocks, in third person and world
- motion: [x,y,z] blocks/s, world anchor only
- firstPersonOffset: [right, up, depth] (def. [0.36,-0.28,-0.65]; -z is forward)
- firstPersonScale: def. 0.4

layer:
- type: sprites (def.) | trail | beam | mesh | scan | sound | shake | flash | light
- glow: bloom of this layer, 0-4 (def. 0 = no bloom)
- glowRadius: tight | normal (def.) | wide
- material: texture assets/<modid>/textures/prism/<name>.png (def. prismengine:glow)
- space: local (follows the anchor) | world (leaves a trace); in first person it moves with the camera unless the layer uses orient + world
- rate: sprites/s (0-2000); burst: burst (0-2000); one of the two is required
- life: s (0.05-30)
- position, velocity, acceleration: [x,y,z]
- spread: initial spread; velocityRandom: velocity variation
- size: [start, end] in blocks
- color: 1 to 8 values "#RRGGBB" or "#RRGGBBAA"
- at: anchor (def.) | feet | body
- start, stop: seconds of the cycle during which the layer emits
- clips: instead of start/stop, several windows: `[[0, 0.5], [1, 1.5]]` (max. 16)
- bursts: separate sprite bursts, `[[second, amount], ...]` (max. 32)
- curves: animated properties, `{"rate": [[0, 0], [1, 2, "smooth"], [2, 1]]}`.
  Channels: rate, speed (initial velocity), size, alpha (multipliers 0-10) and x, y, z (blocks).
  Each point is `[second, value]` or `[second, value, "linear"|"smooth"|"step"]`.
  `speed` only acts on sprites; on trail, beam and mesh, `rate` does nothing.
- ring: born on a horizontal circle of that radius; radial: outward velocity
- orbit: degrees/s of rotation around the origin (local space only)

### Common to all types
type, material, shader, at, start, stop, clips, curves, color, glow, glowRadius, position.
The fields space, rate, burst, bursts, spread, velocity*, size, ring, radial and orbit are for sprites only.

- trail: life (seconds each point lasts), width [head, tail]
- beam: aim "offset" (uses to [x,y,z]) or "look" (towards where you look, with length); width, segments 2-64,
  jitter (zigzag), flicker (changes per second), strands 1-6
- mesh: shape ring | sphere | cylinder | disc | lens | band (vertical, lens and band with volume; facing fixed | upright | camera); radius [start, end]; height (cylinder); width (ring thickness);
  spin (degrees/s), scroll (texture turns/s), tile (repetitions)

On beam and mesh, color, width and radius progress between start and stop.

### Direction, friction and ground
- orient: none (def.) | look | flat. With look, x = right, y = up and z = where you look (position,
  velocity, spread, x/y/z curves and the `to` of beams). flat only uses the horizontal turn. acceleration always
  follows world axes (gravity is gravity). The editor preview does not rotate.
- anchor.lock: true fixes the direction at cast time; turning the camera no longer bends the effect.
- drag: friction 0-20 (sprites only); slows particles down, ideal for flame bursts.
- ground: true sticks the emission point to the ground (up to 1.5 blocks above and 6 below). Without ground
  it does not emit, and with orient flat it only emits where your aim passes within 2.5 blocks of it.

### Reaction on mobs (hit)
Optional block at the root. Visual only, it deals no damage.

    "hit": { "prism": "prismengine:igni_burn", "shader": "prismengine:igni_burn",
             "range": 7, "angle": 28, "speed": 13, "time": 3 }

Living beings inside the cone (range in blocks, angle = half angle) receive that prism and, if given,
the material for time seconds, as the front advances (speed blocks/s).

## Tips

- A good effect usually combines: a bright core, small particles with turbulence, a light and a short hit (distort or flash) at the start.
- `color` almost always ends transparent (`...00`) so it does not cut off suddenly.
- `glow` above 2 burns out the colors.

# Animations (.prismanim)

| field | value |
|---|---|
| `format` | `1` |
| `length` | seconds of one cycle |
| `loop` | repeats until `anim stop` |
| `fadeIn`, `fadeOut` | seconds of blending with the normal pose (0.1 and 0.2) |
| `firstPerson` | `{ "offHand": { "keys": [...] } }`: path of the free hand in first person, fixed to the camera. `position` is the fist in blocks `[right, up, depth]` (-z forward) and `rotation` is `[raise, turn towards the middle, roll]` in degrees. Without it, hands look as in vanilla |
| `parts` | `head`, `torso`, `rightArm`, `leftArm`, `rightLeg`, `leftLeg`, `body` (the whole player) |

Each part: `{ "aim": false, "keys": [ { "t": 0.3, "rotation": [x,y,z], "position": [x,y,z], "ease": "inout" } ] }`.
Rotation in degrees, position in model pixels (+y up), `ease`: `linear`, `in`, `out`, `inout`.
Right arm: negative `x` raises it forward (-90 = horizontal), negative `y` brings it towards the middle
(positive on the left one). With `aim: true` it follows the look. They are written for right handed players; they are mirrored for left handed ones.
There is no elbow or knee bending.

# Abilities (.prismability)

`{ "format": 1, "animation": "mod:name", "cooldown": 1.2, "actions": [ ... ] }`

Every action has `at` (seconds since the cast) and `type`:

- `prism`: `prism`, `target` (`hand` by default, `self`, `front` = 3 blocks ahead, `look` = where you look, `enemy` = on the enemy, `beam` = from the hand to the enemy, `chain` = and jumps to others, `area` = everyone around), `range` (1 to 48, default 16), `jumps` (1 to 16, default 3), `radius` (1 to 32, default 5), `scale`, `color`, `hand` (`main` = weapon hand, `off` = free hand; overrides `anchor.side` of the `.prism`).
- `projectile`: `prism`, `impact`, `speed`, `gravity`, `seek`.
- `event`: `name`. Notifies your code with `PrismAbilityEvent.Action`.
- `push`: `range` (7), `angle` (32, half angle of the cone), `strength` (1.4), `lift` (0.35). Instantly pushes creatures, items and projectiles the caster can see. Deals no damage: every creature reached fires `PrismAbilityEvent.Reach`, where your mod can add it.

Full example: `igni.prismability` and `igni_cast.prismanim` in the mod resources.
