# Commands

## Multiplayer, saving and commands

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

## Quality

`/prism quality low|medium|high` (saved; each player has their own).

| | low | medium | high |
|---|---|---|---|
| particles emitted | 40 % | 70 % | 100 % |
| maximum sprites | 5,000 | 10,000 | 20,000 |
| bloom and distortion | no | yes | yes |
| lights | 2 | 4 | 8 |

Also, from 24 blocks away fewer particles are emitted (35 % from 72). Small bursts (up to 8) are not trimmed, to keep the shape of the effect.
