# Prism Engine (NeoForge 1.21.1, client and server)

## Try it (needs JDK 21)
    ./gradlew runClient        (Windows: gradlew.bat runClient)

In a world:

    /prism play prismengine:hand_fire     (press F5 to see it in third person)
    /prism play prismengine:arcane_orb
    /prism play prismengine:nova
    /prism play prismengine:ascension      (several layers at once)
    /prism play prismengine:lightning_bolt
    /prism play prismengine:sword_trail    (swing; F5 to see it better)
    /prism play prismengine:portal
    /prism profile    (measures every stage over 200 frames)
    /prism stress 100 prismengine:arcane_orb   then  /prism stats
    /prism remove all

Typing the id shows the list of prisms (filtered by any part of the name).

Build the jar: `./gradlew build` (it ends up in build/libs).

## Create or edit effects without restarting
Save the file in `run/prisms/<modid>/<name>.prism` (in a normal game: `.minecraft/prisms/...`).
It reloads on save. Resulting id: `<modid>:<name>`.
Inside a mod: `assets/<modid>/prism/<name>.prism` (reloads with F3+T).

## Editor

Enable it with `editorEnabled = true` in `config/prismengine-common.toml`. Open it with `/prism editor`
or with the button in the main menu.

**Inspector**: the sections (Transform, Look, Emission, Motion, Color) start closed; click to open them.
Numbers can be typed or dragged (Shift for fine adjustment).

**Viewport**
- Left drag: orbit. Right drag: pan. Wheel: zoom.
- `Q` view only, `W` move (X/Y/Z arrows or the middle square), `R` scale, `F` recenter.
- With a layer selected you move its `position`; on "Effect settings", the `anchor.offset`.
- Floating toolbar icons: views, first person, reset, play and scene.
- Several layers at once: `Select all` / `Ctrl+A`, or `Ctrl+click`. `W` moves them together and `R` scales them together.

**Timeline**
- `<` `>` step one tick, `Stop` goes back to the start, `Loop` and `length` change the cycle.
- Each layer has: unfold curves, eye (hide), lock and `curve` (animate a property).
- Clips: drag them or stretch their edges. Right click: add, split or delete. Double click on a gap: new clip.
- Bursts (diamonds, sprites only): right click, "add burst here". Drag to move them.
- Curves: right click or double click to add a point; drag it. Right click on the point:
  linear, smooth, step or delete.
- Ctrl + wheel: zoom in time. Shift + wheel: pan. Wheel: scroll tracks up and down.
- The eye only affects the preview, it is not saved in the file.

Ctrl+Z / Ctrl+Y undo and redo, Ctrl+S save, space pause.

## Shader editor (node graph)

Open it with `/prism shaders`, with the **Shaders** button of the effect editor, or from a layer (`new shader`).

There are two kinds:
- **Material**: for sprites, trail, beam and mesh. Black is transparent.
- **Screen**: changes what the player sees (under the HUD).

Usage:
1. `New` and pick a template (fire, portal, energy, underwater, damage...) or start empty.
2. Click a block on the left to add it.
3. Drag from the dot of one block to another. Dropping it on empty space suggests blocks.
4. Every block shows a thumbnail of what it produces; numbers can be dragged.
5. Save. It creates `prisms/<modid>/<name>.prismshader`.

Controls: drag the background to pan, wheel to zoom, `F` frames everything, right click adds blocks,
right click on an input removes the wire, `Del` deletes, `Ctrl+D` duplicates, `Ctrl+Z/Y/S`.

To use a material: in the layer inspector, `material`, and pick one marked as `shader`.
For a screen effect: the `Apply in game` button, or `/prism screen mymod:name` and `/prism screen off`.
From code: `ScreenEffects.set(id)` and `ScreenEffects.clear()`.

### Simple and advanced

- **Simple** shows the easy blocks. The ones under `Effects` build a whole effect with a single wire.
- The `+` of a block shows its advanced settings. **Advanced** shows all of them and adds `Math` and `Code`.
- **Code**: you write GLSL. Inputs `a b c d` (vec4), `uv`, `Time`, `particleAge`, `particleRandom`.
  It can be an expression (`sin(uv.x * 10.0 + Time)`) or several lines returning a `vec4`.
  An endless loop can freeze the game.
- **Your own images**: PNG in `prisms/<modid>/textures/<name>.png`, used as `modid:name`.
- `particleAge` and `particleRandom` only vary on sprites; on trail, beam and mesh they are 0.
- In `Result`, `look: solid` covers what is behind (dark smoke) instead of adding light.

### Menu, selection and groups

- Right click (or Shift+A) on the canvas: menu with folders that open on hover.
- Ctrl+click or Shift+drag selects several. Ctrl+A all. Ctrl+G groups, Ctrl+Shift+G ungroups.
- A group needs **a single output**. What came in from outside becomes an input of the block and the
  settings remain as advanced (`+`). Groups cannot be nested.
- With the group selected: rename it and **Save block** (stored in `prisms/blocks/` and in the My blocks folder).

### Shaders on blocks, items and entities

- In the editor: **use on** → `Item` (the one in your hand), `Block` (the one you looked at), `Mob` (the one you looked at), `Me`, `Off`.
- Command: `/prism shader <block|item|entity> <id> <shader|off>` and `/prism shader clear`.
- Code: `PrismShaders.bind(PrismShaders.Target.ITEM, itemId, shaderId)` or `PrismShaders.bind(entity, shaderId)`.
- Bindings by type are stored in `prisms/bindings.json`.
- It is drawn as a layer over the model. It does not cover armor or blocks with their own model (chests, signs).
  On blocks the collision shape is used, within a radius of 16.

### Parameters from code

`parameter` and `color_parameter` blocks with a name. `ShaderParams.set("power", 0.8f)` or
`/prism param power 0.8`.

### Deformation, depth and previous frame

- `push out` and `move points` inputs of `Result` (`ripple` and `wobble` blocks). They show in the
  Ring, Sphere, Particles and Beam views, not in Flat.
- Screen effects: `World` folder (distance, outlines, fog, scan wave) and `Feedback`
  (trails, previous frame). Trails only show when the effect is applied in game.

### `.prismshader` format

```json
{
  "format": 1,
  "kind": "material",
  "nodes": {
    "noise": {"type": "clouds", "scale": 4},
    "flame": {"type": "circle", "size": 0.85},
    "result": {"type": "material_output", "shape": "@flame", "brightness": 1.4}
  }
}
```

- `kind`: `material` or `screen`, with a `material_output` or `screen_output` node respectively.
- Every input is a value or `"@id"` to connect it to another node. `at: [x, y]` is optional.
- In the `.prism` layer: `"shader": "mymod:name"`.

Nodes: `flames`, `electricity`, `vortex`, `shield`, `rays`, `dissolve`, `age`, `random`, `unique`, `wobble`, `ripple`, `parameter`, `color_parameter`, `color`, `number`, `position`, `time`, `image`, `particle`, `circle`, `ring`, `gradient`, `stripes`, `star`, `edges`, `clouds`, `cells`, `sparkles`, `scroll`, `distort`, `swirl`, `wave`, `zoom`, `polar`, `pixelate`, `colorize`, `brightness`, `sharpen`, `invert`, `grayscale`, `hue`, `multiply`, `add`, `subtract`, `mix`, `pulse`, `view`, `blur`, `split`, `vignette`, `film`, `shake`, `zoom_blur`, `depth`, `outline`, `distance_fog`, `scan`, `world_position`, `trails`, `previous`, `divide`, `power`, `minimum`, `maximum`, `remap`, `clamp`, `math`, `step`, `modulo`, `compare`, `distance`, `angle`, `split_channel`, `combine`, `code`, `material_output`, `screen_output`.
The names of their inputs are in `NodeTypes.java`.

## Format 1 (for you or for an AI)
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

## Igni (example)
    /prism cast prismengine:igni   (full ability: arm, charge and flame burst)
    The "Cast Igni" key is unbound by default; set it in Controls. Disable it with exampleAbility = false.
    /prism play prismengine:igni   (only the effect)

A flame burst leaves the hand and travels forward while widening, with sparks and smoke; mobs it reaches burn.

## Aard (example)

    /prism cast prismengine:aard

Same animation as Igni, with its own sign in the hand. It pushes instantly (`push` action), raises dust and does not burn. Its `force` layer opens a gap in the fog and deflects the particles of other effects, which then return to their place.

### Scanner wave (type: scan)
A wave that lights up terrain and entities according to their distance to the center, outlining blocks.
- life: seconds it takes to reach the final radius. start: when it leaves. Several layers = several pulses.
- radius: [start, end] in blocks. width: [start, end] of the lit trail behind the front.
- grid: strength of the outlines and block flicker (0 = smooth wave, up to 2). color: along the wave.
- The center is fixed when the wave leaves. Visible in game, not in the editor preview. Not tested with Iris.

    /prism play prismengine:scanner

## Animations and abilities
Uses playerAnimator (by KosmX, no longer actively maintained), included inside the jar: nothing to install.

    /prism cast <ability> [targets]
    /prism anim <animation> [players]  |  anim stop [players]

From your mod, on the server (main thread):

    PrismAbilities.cast(player, ResourceLocation.parse("witcher:igni"));   // animation + timeline
    PrismAbilities.cancel(player);                                          // if interrupted
    PrismAnimations.play(player, id);  PrismAnimations.stop(player);       // animation only

`cast` returns false if it does not exist, is on cooldown or someone cancelled the event. To apply damage at
the right moment, listen on NeoForge.EVENT_BUS:

    @SubscribeEvent
    public static void onAbility(PrismAbilityEvent.Action event) {
        if (event.getName().equals("igni_release")) { /* cone damage from event.getCaster() */ }
    }

PrismAbilityEvent.Cast can be cancelled (no energy, silenced...). The `.prismability` and `.prismanim`
formats are described in [FORMAT.md](FORMAT.md). They go in `assets/<modid>/prism/` or in `prisms/<modid>/`.

To ship Prism inside your mod (jar in jar), add it with `jarJar(implementation(...))` in its build.gradle;
playerAnimator travels inside.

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

## The server sends the effects

Whatever is in the **server's** `prisms/` folder (`.prism`, `.prismshader`, `textures/*.png`, `models/*.obj`) is sent to every player on join, and changes are sent automatically every few seconds. Players only need the mod.

- Limits: 2 MB per file, 16 MB in total, 512 files.
- They are kept in memory only: they vanish when you leave the server and never touch the player's files.
- While connected, the server's files take priority over yours with the same id.
- A server `.prismshader` runs GLSL code on the player's graphics card. Anyone who does not want that can set `acceptServerFiles = false` in the configuration.

## Iris and shaderpacks

With an active shaderpack, Prism draws its effects and the mob, block and item materials over the finished image. Hand effects use the same projection as the hand. Materials with a shaderpack are **experimental**: they may flicker a little, do not get the pack's light or blur and do not follow its deformations (moving leaves or water).

## Toolbar and scene

The viewport has a floating icon toolbar. Drag it by the top handle, fold it, and it remembers where you left it. Hovering an icon tells you what it does: camera, move, scale, views, first person, play and **Scene**.

The **Scene** panel picks where the effect comes from, over real game ground and blocks:

- **Player**: with your skin, an item in hand and, if you want, a `.prismanim` (the same one playerAnimator uses).
- **Entity**: any entity of the game. Only shown with a world open.
- **Block** or **item**: the one you pick from the searchable list.

In all four cases you can put a material shader on top.

In the shader editor, the **Block**, **Item**, **Entity** and **Player** modes show the shader you are editing on the real object. The **Change** button picks which one.

## Ability editor

**Abilities** button of the effect editor. An ability (`.prismability`) is an animation plus a list of things that happen at certain moments.

1. Pick an ability on the left or press **+ New ability**.
2. On the right set its cooldown and animation. **Create / Edit its animation** opens the animation editor.
3. Below, **+ Effect**, **+ Projectile** and **+ Event** add an action on the red line. Each action has its row; drag its block to change when it happens.
4. With an action selected, configure it on the right.
5. **Save** stores it and **Test** casts it in the world (needs operator permissions).

## Animation editor

**Animations** button of the effect editor.

1. Pick the body part by clicking on the model or in the list.
2. Drag a ring to rotate it (**E**) or an arrow to move it (**W**). Red is X, green Y and blue Z, like the fields on the right. Shift is finer. Dragging outside them turns the camera.
3. Move to another moment on the timeline and pose again: keyframes are created automatically. Drag them, right click to delete them or change their curve, double click to add them.
4. **First person hand** switches to first person to pose the free hand.
5. **Test** plays it on your player.

In **Held item and arms** (last icon of the toolbar) you choose the item in hand and whether the arms are wide, slim or like your skin. The latter only affects the preview; in game each player's skin decides.

Shortcuts: Space plays, K adds a keyframe, Del deletes, Ctrl+Z / Ctrl+Y, Ctrl+S, F resets the camera.

Projectiles only fly in game. On a dedicated server, saving leaves the files on your computer and you have to copy them to the server's `prisms/` folder.

## Effects with a target

In an ability or a trigger, the **Where** field (`target`) also accepts:

| Value | What it does |
| --- | --- |
| `enemy` | The effect appears on the enemy |
| `beam` | Leaves your hand and reaches the enemy |
| `chain` | Like `beam`, and jumps to others nearby (`jumps`, `radius`) |
| `area` | Appears on every creature around (`radius`) |

The enemy is the one that fired the trigger. Without one, it is the visible creature you are looking at, up to `range` blocks. Allies, your own pets and armor stands are never picked.

For an effect to aim well:

- Beams with `"aim": "look"` end on the target and follow it.
- Layers with `"at": "target"` appear on it.
- Layers with `orient` (like Igni's fire) turn towards it.

`prismengine:arc` is an example beam, and `/prism cast prismengine:chain_lightning` the chain. To try any effect: `/prism link <target> <prism> [jumps]`.

Effects deal no damage by themselves. From your mod, listen to `PrismAbilityEvent.Reach`, which arrives once per creature reached:

```java
NeoForge.EVENT_BUS.addListener((PrismAbilityEvent.Reach e) ->
        e.getTarget().hurt(e.getCaster().damageSources().magic(), 6 - e.getIndex()));
```

You can also use it from code: `PrismEffects.link`, `PrismEffects.chain` and `PrismTargets`.

## Triggers without code

**Triggers** button of the effect editor, or `/prism triggers`. Each trigger is a sentence: *when this happens, do that*.

- **When:** hitting, landing a projectile, right click, taking damage, killing, jumping, falling, sneaking, or while you hold an item, wear an armor or have a potion effect.
- **Item:** a specific one, a tag (`#minecraft:swords`) or any. **Pick** opens the list and **My hand** takes the one you are holding.
- **What:** cast an ability or show an effect.
- **Limits:** cooldown, chance, and enabled or not.

Pressing **Save** stores it in `prisms/<namespace>/<name>.prismtrigger` and it works in under a second. Three **disabled** examples are included (`example_chain`, `example_hit`, `example_aura`): open them, press **Disabled** to enable them and save.

```json
{"format":1,"on":"use","item":"minecraft:blaze_rod","ability":"prismengine:chain_lightning","cooldown":1.5}
```

```json
{"format":1,"on":"hit","item":"#minecraft:swords","prism":"prismengine:sword_impact","target":"enemy","chance":0.5}
```

- They apply to players, not mobs.
- A trigger does not interrupt an ability already being cast.
- With lasting conditions (`holding`, `wearing`, `potion`), a looping effect stays and is removed by itself.
- The server reads the triggers. On a dedicated server they go in its `prisms/` folder.
- A mod can ship its own in `assets/<modid>/prism/`, and they just work. To turn one off, save another with the same name and `"enabled": false`.

### Extra conditions

The **Only if** section asks for things besides the moment. All of them must hold, and each can be negated (**is / not**).

```json
{"format":1,"on":"hit","prism":"prismengine:sword_impact","target":"enemy",
 "if":[{"is":"has_tag","value":"fire_perk"},{"is":"health_below","value":"30"}]}
```

Included: `has_tag`, `health_below`, `health_above`, `enemy_health_below` (percentages), `enemy_is`, `has_effect`, `holding`, `wearing`, `sneaking`, `sprinting`, `on_ground`, `in_water`, `night`, `raining` and `dimension`. Enemy conditions fail when there is no enemy, as with lasting conditions.

With `has_tag` you can make perks without code: `/tag @p add fire_perk`.

**Your own, from your mod.** Register them on load, on client and server, and they appear in the editor list:

```java
PrismConditions.register(ResourceLocation.fromNamespaceAndPath("witcher", "perk"), "perk name",
        context -> MyPerks.isEquipped(context.player(), context.value()));
```

```json
"if":[{"is":"witcher:perk","value":"igni_master"}]
```

`context` carries the player, the enemy (or `null`) and the text written next to it. If a condition does not exist or throws, the trigger does not fire and a warning is logged once.

Client and server need the same version.

## Ground marks and camera

**Mark (`mark`).** It sticks to the blocks below it (follows slabs and stairs, and wraps slabs, stairs and walls like a cloth, without stretching; on a lower floor it looks a bit smaller, because part of it was "spent" on the wall) and can outlive the effect. It includes three textures: `prismengine:burn`, `prismengine:crack` and `prismengine:circle`, and accepts yours and shaders.

- `blend`: `normal` covers the ground (burns, cracks); `add` adds light (embers, circles), and `glow` only works this way.
- `radius` `[start, end]` (max. 16), `grow`, `life`, `fade`, `spin`, `randomRotation`. `color` changes along `life`.
- The ground is read once, on appearing: if you break the block later, the mark does not update. Removing the effect removes its marks.

**Camera (`camera`).** `fov` (negative zooms in), `roll`, `life`, and `who`: `self` (only the carrier of the effect) or `near` (everyone close, with `range`).

`hitstop` (up to 0.25 s) freezes the picture for an instant, **only for the carrier of the effect**. It does not stop the game or the server. No effect has it unless you add it. For "on hit", use a `hit` trigger with `target: self`.

Examples: `burn_mark`, `crack`, `circle`, `heavy_hit`, and the disabled triggers `example_hitstop` (swords) and `example_stomp` (fall).

In `prismengine-common.toml`: `cameraZoom` (0 to 2) and `hitstop` (true/false). Hitstop does not act with the interface hidden (F1).

## Curve and gradient editor

In the inspector of a layer, **Edit gradient** and **Edit curves** open windows you can move while watching the effect. `Esc` closes them, `Del` deletes the selection and `Ctrl+Z` undoes.

**Gradient** (color along the lifetime): click the bar to add a color (max. 8), drag the markers to move them, right click to delete them. Each color has its opacity and hex code. Includes 10 presets.

**Curves** (along the duration of the effect): double click to add a point, drag it, right click to choose the transition (`linear`, `smooth`, `step`) or delete it. Each channel has presets: fade in, fade out, pulse, flicker, rise, hit downwards...

In the file, free positions go in `colorStops`, one per color:

```json
"color": ["#FFFFFF", "#FF8020", "#40000000"], "colorStops": [0, 0.15, 1]
```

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

The full format is in [FORMAT.md](FORMAT.md), meant to be handed to an AI.

In the editor: **New** offers copies of the examples, and **Copy/Paste** (Ctrl+C / Ctrl+V) moves layers between effects.

## Projectiles

The server moves the projectile and decides what it hits; clients only draw it with a prism. It is not a Minecraft entity and is not saved with the world. By itself it **deals no damage**: you decide.

```java
PrismProjectile.of(ResourceLocation.parse("prismengine:orb_shot"))
        .from(player)                 // eyes, direction and owner
        .speed(26)
        .gravity(0)                   // blocks/s²
        .homing(target, 180)          // optional: degrees per second
        .pierce(2)                    // entities it goes through
        .impact(ResourceLocation.parse("prismengine:orb_impact"))
        .onEntityHit((shot, target) -> target.hurt(shot.damageSource(), 6))
        .onBlockHit((shot, hit) -> { })
        .launch();
```

Without a shooter (a trap, for example): `.at(level, position).direction(vector)`.

`shot.owner()` returns who launched it: a player, another entity or `null` (nobody, or no longer there). `shot.ownerId()` gives its UUID and `shot.damageSource()` credits the damage to the owner. In `shot.data()` you can store whatever you want, such as the ability level.

There are also events on the NeoForge bus, to react to every projectile:

```java
NeoForge.EVENT_BUS.addListener((PrismProjectileEvent.HitEntity event) -> {
    Entity owner = event.getProjectile().owner();   // Player, Entity or null
    if (owner instanceof Player && event.getTarget() instanceof Villager) event.setCanceled(true);
});
```

| event | when | if cancelled |
|---|---|---|
| `Launch` | before leaving | it is not launched |
| `HitEntity` | touches a living entity (never the owner) | goes through it |
| `HitBlock` | touches a block | goes through it |
| `End` | disappears (`HIT_ENTITY`, `HIT_BLOCK`, `EXPIRED`, `UNLOADED`, `DISCARDED`) | cannot be |

To make it bounce, change its heading with `shot.setVelocity(...)` inside `onBlockHit`.

Test without code (deals no damage):

```
/prism shoot prismengine:orb_shot prismengine:orb_impact 26
/prism shoot prismengine:orb_shot prismengine:orb_impact 14 0 seek
/prism shoot prismengine:orb_shot prismengine:orb_impact 20 15
```

`/prism shoot <prism> [impact] [speed] [gravity] [seek]`: `seek` chases the entity in front of you.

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

## Quality

`/prism quality low|medium|high` (saved; each player has their own).

| | low | medium | high |
|---|---|---|---|
| particles emitted | 40 % | 70 % | 100 % |
| maximum sprites | 5,000 | 10,000 | 20,000 |
| bloom and distortion | no | yes | yes |
| lights | 2 | 4 | 8 |

Also, from 24 blocks away fewer particles are emitted (35 % from 72). Small bursts (up to 8) are not trimmed, to keep the shape of the effect.

## Color and size per cast
The same file with another color (RRGGBB) or size (0.1-8). The color replaces the hue and respects brightness and whites.

    /prism play prismengine:igni 2 40A0FF
    /prism spawn prismengine:nova ~ ~1 ~ 2 40A0FF
    /prism attach @s prismengine:igni hand 1.5 A040FF

From code:

    PrismEffects.attach(player, id, new PrismCast(0x40A0FF, 2));
    PrismEffects.spawn(level, id, position, yaw, pitch, PrismCast.scaled(1.5f));

PrismCast lives in com.furiusmax.prismengine.core.

## Bind to the hand
Only with anchor.type "hand". It activates by itself, without commands, for every player you see.

    "bind": { "hold": "item", "items": ["minecraft:diamond_sword", "#minecraft:swords"] }

- hold: always (def.) | empty | item (not blocks) | block | any (item or block)
- items: ids or #tags; empty = the whole category
- auto: def. true. With false it only filters the effects you launch.

anchor.side decides which hand is checked.

## Multiplayer and saving
The mod goes on the server and the clients. What the server launches is seen by everyone within 128 blocks
and is saved with the world: looping effects until you remove them, the rest until they finish.
If the entity dies or disappears, its effects are removed.

    /prism play <id> [scale] [color]            where the file asks: in front of you or on you
    /prism spawn <id> [x y z] [scale] [color]
    /prism attach <targets> <id> [auto|hand|body] [scale] [color]
    /prism shoot <prism> [impact] [speed] [gravity] [seek]
    /prism remove nearby [radius]  |  remove entity <targets>  |  remove all
    /prism list
    /prism stress <amount> <id>
    /prism screen <shader>|off [players]
    /prism shader <block|item|entity> <id> <shader>|off  |  shader clear
    /prism param <name> <value>

The server runs all of them and they need cheats or operator. `shader` materials are saved with the world
and everyone sees them; `param` values last until the server closes. `editor`, `shaders`, `quality`,
`bloom`, `stats` and `profile` only affect your screen and need no permissions.

On a dedicated server, your own .prism and .prismshader files go in the server's prisms/<namespace>/: only
those (and the ones shipped by mods) appear in the list.

### From your mod (abilities, on the server)
    // Server side, main thread
    UUID aura = PrismEffects.attach(entity, ResourceLocation.parse("mymod:aura"));
    PrismEffects.stop(level.getServer(), aura);            // by handle (keep it if you need it)
    PrismEffects.stop(entity, ResourceLocation.parse("mymod:aura"));   // by type
    PrismEffects.spawn(level, ResourceLocation.parse("mymod:explosion"), position);
    PrismEffects.attach(projectile, ResourceLocation.parse("mymod:trail"));

PrismEffects is in com.furiusmax.prismengine.server.

## Local only (client code)
    PrismManager.playAt(id, position);
    PrismManager.attach(id, entity);
    PrismInstance fire = PrismManager.attachToHand(id, player);
    fire.stop();

## Limitations
- /prism bloom on|off turns all bloom on or off (not saved). Strength is set with glow on each layer.
- Every different glowRadius on screen adds a blur pass.
- The trail starts at the hand point, not at the tip of the weapon.
- Sprites and meshes use instancing; trails and beams are generated on the CPU. Cap: 20,000 sprites.
- The hand follows the player model; on other entities it is approximate.
- firstPersonOffset is only used if the hand is not drawn.
- Effects in a player's folder are only seen by them; for everyone to see them, put them in the server folder.
- Materials set from the shader editor (not with commands) stay local.
- With shaderpacks (Iris), materials on mobs, blocks and items are experimental.
- Models cast no shadows and are not sorted among themselves except solid ones. .obj files do not read .mtl.
- Only particles with collide hit things: the rest go through walls (the wall hides what is behind).
- Custom shaders that ignore the layer color do not change with the color per cast.
- The editor plays sound and collisions (against its ground), but not shake, flash, light or events.
- Client and server must use the same mod version.
- A mob's shader covers its model, not its shadow, armor or held item.

## Fire portal

- `/prism spawn prismengine:amber_portal` : opens, lasts 12 s and closes.
- `/prism spawn prismengine:amber_portal_static` : looping version.
- The fire takes the layer color, so changing `color` gives you blue portals, green ones, etc.
- The shaders are `portal_fire.prismshader` and `portal_void.prismshader`; the `twist` and `speed` values control the swirl.

## Environment reactions

Igni raises steam in water, seemingly melts snow and ice, and leaves embers on grass and plants. Aard splashes water, lifts snow, cracks ice and tears off leaves. It is all visual and no block changes. Configured with the `react` block (see FORMAT.md). The editor preview does not show them because it has no real world.

## Chargeable abilities

Example `prismengine:charged_orb`: bind the "Charge orb" key in Controls, hold it to charge the orb and release it to shoot. The longer you charge, the bigger it is. See `charge` in FORMAT.md.

## Cost meter

In the effect editor, top right of the view, `Cost: light / medium / heavy` appears. Clicking it shows particles, draw calls, glow blurs, overdraw, fog, lights and CPU time, with advice on what to trim. It is an estimate to compare effects, not an FPS measurement.

In the ability editor, with no action selected, you can enable and adjust "Hold to charge".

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

The fields of the `domain`, `debris` and `creature` layers are in FORMAT.md.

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

The `shatter` and `time` layers and the sprite field `shape` are described in FORMAT.md.

## License

All Rights Reserved. Copyright (c) 2026 Furiusmax. See [LICENSE](LICENSE).
Third party components, such as playerAnimator, keep their own licenses.

## Documentation

Full guides: https://furiusmaximus55.github.io/Prism-Engine/
