# Commands

Commands that show something are run by the server, so everyone within 128 blocks sees it. They need operator or cheats. Looping effects are saved with the world until removed.

`[ ]` is optional, `< >` is required. `scale` is 0.1 to 8 and `color` is `RRGGBB`.

## Effects

| Command | What it does |
|---|---|
| `/prism play <id> [scale] [color]` | Plays it where the file expects: in front of you, on you, or on the mob you look at. |
| `/prism spawn <id> [pos] [scale] [color]` | Plays it at a position. |
| `/prism attach <targets> <id> [auto\|hand\|body] [scale] [color]` | Makes it follow entities. |
| `/prism link <target> <id> [jumps]` | Joins you to a target; `jumps` (1 to 16) chains to others. |
| `/prism shoot <prism> [impact] [speed] [gravity] [seek]` | Fires a test projectile. No damage. |
| `/prism remove nearby [radius]` | Removes effects around you (8 blocks by default). |
| `/prism remove entity <targets>` | Removes the effects on entities. |
| `/prism remove all` | Removes everything. |
| `/prism list` | Lists the available files. |
| `/prism stress <count> <id>` | Spawns 1 to 512 copies to measure performance. |

## Abilities and animations

| Command | What it does |
|---|---|
| `/prism cast <ability> [targets]` | Casts an ability. |
| `/prism anim <animation> [players]` | Plays an animation. |
| `/prism anim stop [players]` | Stops it. |

## Shaders

| Command | What it does |
|---|---|
| `/prism screen <shader> [players]` | Puts a screen shader over the view. |
| `/prism screen off [players]` | Removes it. |
| `/prism shader <block\|item\|entity> <id> <shader>` | Paints every block, item or mob of that kind. Saved with the world. |
| `/prism shader <block\|item\|entity> <id> off` | Removes one. |
| `/prism shader clear` | Removes all. |
| `/prism param <name> <value>` | Sets a shader parameter until the server closes. |

## Your own screen (no permission needed)

| Command | What it does |
|---|---|
| `/prism editor` | Effect editor (needs `editorEnabled`). |
| `/prism triggers` | Trigger editor. |
| `/prism shaders` | Shader editor. |
| `/prism quality <low\|medium\|high>` | Sets the quality. |
| `/prism bloom <on\|off>` | Turns bloom on or off. |
| `/prism stats` | Shows what is being drawn. |
| `/prism profile` | Shows the time spent. |
