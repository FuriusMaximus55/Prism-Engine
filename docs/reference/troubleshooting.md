# Troubleshooting

## I do not see anything
- Are cheats on? The commands need operator rights.
- Is the id right? Let the chat autocomplete it.
- Effects that work on a target (`freeze`) need you to look at a mob.
- Does your file have `color` ending in `00` for every step? Then it is invisible.

## The command does not exist
The mod is not loaded. Check that you started the **NeoForge** profile for 1.21.1.

## My file does not load
The error names the field. Unknown fields are rejected, and JSON accepts no comments or trailing commas.

## The editor does not open
Set `editorEnabled = true` in `config/prismengine-common.toml` and restart.

## It runs slowly
Try `/prism quality low`, and lower `rate` and `burst`. The editor shows a cost meter at the top right of the view.

## Known limitations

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
