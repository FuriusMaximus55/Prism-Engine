# Settings

File: `config/prismengine-common.toml`. Each player has their own.

| Setting | Default | Allowed | What it does |
|---|---|---|---|
| `editorEnabled` | `false` | true/false | Turns on the editor: the title screen button and `/prism editor`. |
| `quality` | `HIGH` | `LOW`, `MEDIUM`, `HIGH` | How much of each effect is drawn. Also `/prism quality`. |
| `cameraShake` | `1.0` | 0 to 2 | Strength of camera shake. 0 turns it off. |
| `screenFlash` | `1.0` | 0 to 1 | Strength of screen flashes. |
| `cameraZoom` | `1.0` | 0 to 2 | Strength of zoom and lean. |
| `hitstop` | `true` | true/false | Allows the freeze frame on your hits. |
| `dynamicLights` | `4` | 0 to 8 | Lights shown at once, nearest first. |
| `acceptServerFiles` | `true` | true/false | Use the effects, shaders, textures and models the server sends. |
| `exampleAbility` | `true` | true/false | Allows the example abilities and their keys (unbound by default). |

## Quality levels

| | LOW | MEDIUM | HIGH |
|---|---|---|---|
| Particles emitted | 40 % | 70 % | 100 % |
| Sprites at once | 5,000 | 10,000 | 20,000 |
| Bloom and distortion | no | yes | yes |
| Lights | 2 | 4 | 8 |
| Fog resolution | 1/4 | 1/2 | 1/2 |
| Fog steps | 14 | 24 | 36 |
| Fog volumes | 6 | 16 | 40 |

From 24 blocks away fewer particles are emitted, down to 35 % at 72. Bursts of 8 or fewer are never thinned.

## Server files

Everything in the server's `prisms/` folder is sent to players when they join and again when it changes. Limits: 2 MB per file, 16 MB in total, 512 files. They stay in memory only. A server shader runs on the player's graphics card; `acceptServerFiles = false` refuses them.

## Shaderpacks

With Iris and a shaderpack, Prism draws over the finished image. Materials on mobs, blocks and items are experimental there: they may flicker and do not get the pack's lighting.
