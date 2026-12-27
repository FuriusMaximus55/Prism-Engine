# Java API

Server calls run on the main server thread. Server classes are in `com.furiusmax.prismengine.server`; `PrismCast` is in `core`. Prism itself deals no damage: your mod does.

## PrismEffects (server)

| Method | What it does |
|---|---|
| `UUID spawn(level, prism, pos [, yaw, pitch [, cast]])` | Places an effect in the world. |
| `UUID aim(target, prism, yaw, pitch, cast)` | Places it where an entity stands, aimed at it. |
| `UUID attach(entity, prism)` | Follows an entity (from its hand if the file says so). Also takes `yaw, pitch` and `cast`. |
| `UUID link(source, target, prism, cast)` | Joins two entities with beams. |
| `void chain(source, path, prism, cast)` | Links one target to the next. |
| `boolean running(server, handle)` | Is it still on. |
| `boolean stop(server, handle)` | Stops one. |
| `int stop(entity, prism)` | Stops one kind on an entity, for auras you toggle. |
| `int stopAll(entity)` | Stops everything on an entity. |

```java
UUID aura = PrismEffects.attach(player, ResourceLocation.parse("mymod:aura"));
PrismEffects.stop(player, ResourceLocation.parse("mymod:aura"));
PrismEffects.spawn(level, id, position, yaw, pitch, PrismCast.scaled(1.5f));
```

## PrismCast

`new PrismCast(0x40A0FF, 2)` changes color and size. Also `PrismCast.NONE`, `tinted(rgb)`, `scaled(scale)`, `onHand(side)` and `parseColor(text)`.

## PrismAbilities (server)

| Method | What it does |
|---|---|
| `boolean cast(caster, id [, enemy])` | Casts. False if unknown, on cooldown or cancelled. |
| `boolean startCharge(caster, id)` | Starts holding an ability that has `charge`. |
| `boolean release(caster)` | Lets go with the power gathered. |
| `ResourceLocation charging(caster)` | The ability being held, or null. |
| `float charge(caster)` | Power from 0 to 1. |
| `boolean casting(caster)` | Is in the middle of one. |
| `boolean cancel(caster)` | Interrupts it. |

## Ability events (NeoForge.EVENT_BUS)

| Event | When | Useful getters |
|---|---|---|
| `PrismAbilityEvent.Cast` | Before casting. Cancellable. | `getCaster()`, `getAbility()`, `getPower()` |
| `PrismAbilityEvent.Action` | An `event` action is reached. | `getName()` |
| `PrismAbilityEvent.Reach` | A targeted action or push reaches a creature. | `getTarget()`, `getIndex()` |

```java
NeoForge.EVENT_BUS.addListener((PrismAbilityEvent.Reach e) ->
        e.getTarget().hurt(e.getCaster().damageSources().magic(), 6 - e.getIndex()));
```

## PrismAnimations and PrismTargets (server)

| Method | What it does |
|---|---|
| `PrismAnimations.play(player, id)` | Plays an animation. |
| `PrismAnimations.stop(player)` | Blends back to the normal pose. |
| `PrismTargets.aimedAt(caster, range)` | The creature being looked at. |
| `PrismTargets.chain(caster, first, jumps, range)` | A path of enemies. |
| `PrismTargets.area(caster, radius)` | Enemies around. |

## PrismProjectile (server)

```java
PrismProjectile.of(ResourceLocation.parse("prismengine:orb_shot"))
        .from(player)
        .speed(26)
        .impact(ResourceLocation.parse("prismengine:orb_impact"))
        .onEntityHit((shot, target) -> target.hurt(shot.damageSource(), 6))
        .launch();
```

| Builder call | Default | What it does |
|---|---|---|
| `from(shooter)` | | Starts at its eyes, flying where it looks, as owner. |
| `at(level, pos)`, `direction(vec)` | | For traps, without a shooter. |
| `owner(entity)` | | Who gets the credit. |
| `speed(n)` | `20` | Blocks per second. |
| `gravity(n)` | `0` | Blocks per second squared. |
| `radius(n)` | `0.3` | Size of the hit area. |
| `lifetime(n)` | `4` | Seconds. |
| `homing(entity, degrees)` | | Turns towards it. |
| `pierce(n)` | | Entities it goes through. |
| `impact(prism)` | | Effect where it ends. |
| `cast(cast)` | | Color and size. |
| `onEntityHit`, `onBlockHit` | | Your code. |

On the projectile: `id()`, `position()`, `velocity()`, `owner()` (may be null), `ownerId()`, `damageSource()`, `data()` (your own NBT), `setVelocity(v)`, `setTarget(e)`, `discard()`.

| Event | When | Cancelling |
|---|---|---|
| `PrismProjectileEvent.Launch` | Before leaving. | It is not launched. |
| `PrismProjectileEvent.HitEntity` | Touches a living entity. | It passes through. |
| `PrismProjectileEvent.HitBlock` | Touches a block. | It passes through. |
| `PrismProjectileEvent.End` | Gone. `getReason()`: `HIT_ENTITY`, `HIT_BLOCK`, `EXPIRED`, `UNLOADED`, `DISCARDED`. | Not cancellable. |

## Your own trigger conditions

Register on both sides.

```java
PrismConditions.register(ResourceLocation.fromNamespaceAndPath("mymod", "perk"), "perk name",
        context -> MyPerks.has(context.player(), context.value()));
```

`context` has `player()`, `enemy()` (may be null) and `value()`.

## Client only

| Method | What it does |
|---|---|
| `PrismManager.playAt(id, pos [, cast])` | Local effect. |
| `PrismManager.attach(id, entity [, cast])` | Local, following. |
| `PrismManager.attachToHand(id, entity [, cast])` | Local, from the hand. |
| `PrismInstance.stop()` | Stops emitting; live particles finish. |
| `PrismShaders.bind(target, id, shader)`, `bind(entity, shader)` | Material on blocks, items, mobs or one entity. |
| `PrismShaders.screen(shader)` | Screen shader; null removes it. |
| `ShaderParams.set(name, value)` | Value read by parameter blocks. |
