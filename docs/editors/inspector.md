# Effect editor fields

Open the editor with `/prism editor` (it needs `editorEnabled = true`). This is every field of the inspector, the panel on the right, with the name it has in the file.

## Timeline

| In the editor | In the file | What it does |
|---|---|---|
| duration | `duration` | Seconds of one cycle |
| loop | `loop` | Start over after the duration |

## Anchor

| In the editor | In the file | What it does |
|---|---|---|
| anchor | `anchor.type` | What the effect is attached to |
| side | `anchor.side` | Which hand |
| offset | `anchor.offset` | Offset in blocks |
| motion | `anchor.motion` | Blocks per second, world anchor only |
| 1st p. scale | `anchor.firstPersonScale` | Size multiplier in first person |
| type | `type` | Point of the entity it comes out of |
| position | `position` | Offset from that point |
| orient | `orient` | With look or flat, z points forward |
| material | `material` | Texture or shader graph of the layer |
| glow | `glow` | Bloom strength, 0 disables it |
| glow radius | `glowRadius` | How far the bloom spreads |

## Look (sprites layers)

| In the editor | In the file | What it does |
|---|---|---|
| size | `size` | Start and end size in blocks |

## Emission (sprites layers)

| In the editor | In the file | What it does |
|---|---|---|
| space | `space` | Whether particles stay behind when the effect moves |
| rate | `rate` | Particles per second |
| burst | `burst` | Particles spawned when each clip starts |
| life | `life` | Seconds each particle lasts |
| shortest life | `lifeMin` | Each particle lasts between this and life, 0 for all the same |
| random size | `sizeRandom` | How much each particle differs in size, from 0 to 1 |
| spread | `spread` | Random offset at birth |
| ring | `ring` | Spawn on a circle of this radius |

## Motion (sprites layers)

| In the editor | In the file | What it does |
|---|---|---|
| velocity | `velocity` | Initial speed, blocks per second |
| random vel. | `velocityRandom` | Random speed added to each particle |
| acceleration | `acceleration` | Gravity or wind, always in world axes |
| drag | `drag` | Air friction, particles slow down |
| radial | `radial` | Speed away from the center of the ring |
| orbit | `orbit` | Degrees per second around the origin, local space only |

## Entity and forces (sprites layers)

| In the editor | In the file | What it does |
|---|---|---|
| born on | `from` | Body needs space world |
| turbulence | `turbulence` | Swirling noise, for smoke, embers and magic |
| swirl size | `turbulenceScale` | Size of the swirls in blocks |
| attract | `attract` | Pull towards the emitter, negative pushes away |
| min speed | `minSpeed` | Only emits while the entity moves this fast, blocks per second |
| soft edges | `soft` | Blocks over which particles fade where they meet a surface |

## Collision (sprites layers)

| In the editor | In the file | What it does |
|---|---|---|
| collide | `collide` | What particles do on blocks, needs space world |
| bounce | `bounce` | Speed kept after bouncing |
| on hit | `onHit` | Prism started where a particle touches a block |
| on death | `onDeath` | Prism started where a particle disappears |

## Look (trail layers)

| In the editor | In the file | What it does |
|---|---|---|
| width | `width` | Width at the head and at the tail |

## Trail (trail layers)

| In the editor | In the file | What it does |
|---|---|---|
| life | `life` | Seconds the ribbon lasts, longer means a longer tail |

## Blade (blade layers)

| In the editor | In the file | What it does |
|---|---|---|
| life | `life` | Seconds the slash lasts |
| base | `base` | Start of the blade, in pixels of the item texture |
| tip | `tip` | Tip of the blade, in pixels of the item texture |
| only swings | `swing` | No leaves a trail all the time |

## Afterimage (ghost layers)

| In the editor | In the file | What it does |
|---|---|---|
| life | `life` | Seconds each image lasts |
| interval | `interval` | Seconds between images |
| min speed | `minSpeed` | Blocks per second needed, 0 for always |
| rim | `rim` | Higher shows mostly the outline |

## Look (mark layers)

| In the editor | In the file | What it does |
|---|---|---|
| blend | `blend` | How it mixes with the blocks |

## Mark (mark layers)

| In the editor | In the file | What it does |
|---|---|---|
| radius | `radius` | Radius when it appears and once grown, up to 16 |
| grow | `grow` | Seconds to reach the second radius |
| life | `life` | Seconds it stays on the ground |
| fade | `fade` | Seconds to disappear at the end |
| spin | `spin` | Degrees per second |
| random turn | `randomRotation` | Degrees it may start turned |

## Depth (mark layers)

| In the editor | In the file | What it does |
|---|---|---|
| depth | `depth` | Blocks the hole seems to go down, 0 is flat |
| inside | `inside` | What is at the bottom |

## Shatter (shatter layers)

| In the editor | In the file | What it does |
|---|---|---|
| entity | `entity` | target, self or any mob id |
| obj model | `obj` | modid:name of an OBJ, instead of an entity |
| style | `style` | What the pieces are |
| hold | `hold` | Seconds whole before it gives way |
| life | `life` | Seconds in all |
| speed | `speed` | Force of the burst |
| distance | `distance` | In front of the caster, if it is not a real entity |
| hide real | `hide` | Do not draw the real entity meanwhile |
| on end | `onEnd` | Effect started when it is over |

## Time (time layers)

| In the editor | In the file | What it does |
|---|---|---|
| radius | `radius` | Size of the zone, the first value is used |
| speed | `factor` | 0 stands still, 1 is normal |
| life | `life` | Seconds it lasts |

## Screen (screen layers)

| In the editor | In the file | What it does |
|---|---|---|
| shader | `shader` | modid:name of a screen shader |
| life | `life` | Seconds it stays on |
| range | `range` | Who sees it, in blocks |

## Camera (camera layers)

| In the editor | In the file | What it does |
|---|---|---|
| fov | `fov` | Degrees of zoom, negative zooms in |
| roll | `roll` | Degrees the view leans |
| hitstop | `hitstop` | Seconds the picture stops, only for the caster |
| life | `life` | Seconds the zoom and lean last |
| who | `who` | Who sees the camera move |
| range | `range` | Distance for everyone close |

## Domain (domain layers)

| In the editor | In the file | What it does |
|---|---|---|
| radius | `radius` | Size of the dome, the first value is used |
| life | `life` | Seconds it stands |
| grow | `grow` | Seconds to open |
| shatter | `fade` | Seconds breaking apart at the end |
| on burst | `onEnd` | Effect started when it shatters |

## Debris (debris layers)

| In the editor | In the file | What it does |
|---|---|---|
| blocks | `count` | Amount of blocks lifted |
| radius | `radius` | Nearest and farthest block taken |
| height | `height` | How high they float |
| life | `life` | Seconds in all |
| rise | `gather` | Seconds to lift off |
| on landing | `onHit` | Effect started when the blocks arrive |
| let go at | `drop` | Second they are released |
| release | `release` | How they are let go |
| orbit | `spin` | Degrees per second around the center |
| speed | `speed` | Of thrown and bursting blocks |
| size | `size` | Smallest and largest lump, 1 is a whole block |

## Creature (creature layers)

| In the editor | In the file | What it does |
|---|---|---|
| entity | `entity` | Any mob id, also of other mods, or self or target |
| obj model | `obj` | modid:name of an OBJ, instead of an entity |
| skin colors | `skin` | Take the colors of the texture of the mob |
| path | `path` | How it moves |
| particles | `count` | More reads sharper and costs more |
| scale | `scale` | Size of the creature |
| life | `life` | Seconds in all |
| gather | `gather` | Seconds to take shape |
| on hit | `onHit` | Effect started where it strikes a block or creature |
| on end | `onEnd` | Effect started when it is over |
| disperse | `disperse` | Seconds to come apart |
| speed | `speed` | Blocks per second |
| circle | `radius` | Radius of the circle path |
| height | `height` | Above the ground |
| spark | `size` | Size of each particle |

## Volume (fog layers)

| In the editor | In the file | What it does |
|---|---|---|
| shape | `fill` | Space the fog fills |
| radius | `radius` | Radius at the start and end of its clip |
| height | `height` | Box and cylinder only |
| fade | `fade` | Seconds to appear and to clear |

## Fog (fog layers)

| In the editor | In the file | What it does |
|---|---|---|
| density | `density` | How much it hides |
| soft edge | `softness` | From 0, a hard surface, to 1 |
| wisps | `noise` | How broken up it is, from 0 to 1 |
| wisp size | `noiseScale` | In blocks |
| drift | `drift` | Blocks per second the wisps move |
| emission | `emission` | 0 is as dark as the surroundings, 1 shines |

## Look (beam layers)

| In the editor | In the file | What it does |
|---|---|---|
| width | `width` | Width at the start and end of its clip |

## Beam (beam layers)

| In the editor | In the file | What it does |
|---|---|---|
| aim | `aim` | Where it points |
| to | `to` | End point relative to the start |
| length | `length` | Reach when aiming where you look |
| segments | `segments` | Pieces, more means finer zigzag |
| jitter | `jitter` | Zigzag amount |
| flicker | `flicker` | Shape changes per second |
| strands | `strands` | Parallel bolts |

## Wave (scan layers)

| In the editor | In the file | What it does |
|---|---|---|
| life | `life` | Seconds the wave takes to reach its full size |
| radius | `radius` | Radius at the start and at the end, in blocks |
| trail | `width` | Length of the lit area behind the front, at the start and at the end |
| grid | `grid` | Strength of the block outlines, 0 for a plain wave |

## Force (force layers)

| In the editor | In the file | What it does |
|---|---|---|
| range | `range` | Blocks the wave reaches |
| angle | `angle` | Half angle of the cone, in degrees |
| speed | `speed` | Blocks per second the wave advances |
| strength | `strength` | Blocks that particles and fog of other effects are pushed aside |
| lift | `lift` | Blocks they are raised |
| hold | `hold` | Seconds the way stays open |
| recover | `recover` | Seconds it takes to close again |

## Sound (sound layers)

| In the editor | In the file | What it does |
|---|---|---|
| random pitch | `pitchRandom` | Each play is this much higher or lower, 0 to 0.5 |
| sound | `sound` | Sound event, such as minecraft:entity.blaze.shoot |
| volume | `volume` | Loudness next to the source |
| pitch | `pitch` | Lower is deeper |
| range | `range` | Blocks at which it can no longer be heard |

## Shake (shake layers)

| In the editor | In the file | What it does |
|---|---|---|
| strength | `strength` | Degrees the camera moves |
| frequency | `frequency` | Oscillations per second |
| life | `life` | Seconds until it dies down |
| range | `range` | Blocks at which it is no longer felt |

## Flash (flash layers)

| In the editor | In the file | What it does |
|---|---|---|
| life | `life` | Seconds the flash lasts |
| range | `range` | Blocks at which it is no longer seen |

## Distortion (distort layers)

| In the editor | In the file | What it does |
|---|---|---|
| mode | `mode` | Kind of distortion |
| radius | `radius` | Radius at the start and at the end, in blocks |
| strength | `strength` | How much the image bends |
| thickness | `thickness` | Width of the ring of a wave, from 0 to 1 |
| life | `life` | Seconds a wave takes to reach its full size |

## Light (light layers)

| In the editor | In the file | What it does |
|---|---|---|
| radius | `radius` | Reach at the start and end of its clip, in blocks |
| intensity | `intensity` | Brightness |
| flicker | `flicker` | Flickering like fire, 0 for a steady light |
| follow | `follow` | Particle layer that carries the light, counting from 0, -1 for none |

## Look (light layers)

| In the editor | In the file | What it does |
|---|---|---|
| scroll | `scroll` | Texture movement |
| tile | `tile` | Texture repetitions |

## Shape (light layers)

| In the editor | In the file | What it does |
|---|---|---|
| shape | `shape` | Geometry |
| facing | `facing` | Disc, lens and band: turn towards the viewer |
| radius | `radius` | Radius at the start and end of its clip |
| height | `height` | Cylinder, and depth of a lens or band |
| ring width | `width` | Ring. Lens: where it closes. Band: its size, 0 to 1 |
| spin | `spin` | Degrees per second |
| face | `face` | Where the top of the model points |
| rotation | `rotation` | Pitch, yaw and roll in degrees |
| tumble | `tumble` | Rotation in degrees per second |
| random rot. | `randomRotation` | Random angle added to each particle |
| solid | `solid` | Covers what is behind instead of glowing |
| frames | `frames` | Columns and rows of a sprite sheet |
| fps | `fps` | Frames per second, 0 plays it once per particle |
| random frame | `randomFrame` | Each particle starts on its own frame |
