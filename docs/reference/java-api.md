# Java API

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

## Effects from your mod

The commands, the server API and the client API are listed in [Commands](commands.md).

## Local only (client code)
    PrismManager.playAt(id, position);
    PrismManager.attach(id, entity);
    PrismInstance fire = PrismManager.attachToHand(id, player);
    fire.stop();

## The server sends the effects

Whatever is in the **server's** `prisms/` folder (`.prism`, `.prismshader`, `textures/*.png`, `models/*.obj`) is sent to every player on join, and changes are sent automatically every few seconds. Players only need the mod.

- Limits: 2 MB per file, 16 MB in total, 512 files.
- They are kept in memory only: they vanish when you leave the server and never touch the player's files.
- While connected, the server's files take priority over yours with the same id.
- A server `.prismshader` runs GLSL code on the player's graphics card. Anyone who does not want that can set `acceptServerFiles = false` in the configuration.

## Iris and shaderpacks

With an active shaderpack, Prism draws its effects and the mob, block and item materials over the finished image. Hand effects use the same projection as the hand. Materials with a shaderpack are **experimental**: they may flicker a little, do not get the pack's light or blur and do not follow its deformations (moving leaves or water).
