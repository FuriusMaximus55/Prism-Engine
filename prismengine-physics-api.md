# Prism Engine physics API

Package `com.furiusmax.prismengine.api.physics`. Server side only: the engine sends the movement to clients and carries
whoever stands on a body.

A **body** is a set of blocks moving as one piece. A **cell** is a position inside it, which never changes while it
moves. A **controller** decides how a body moves; the sailing ship is one.

## Assembling

```java
Optional<PhysicsBody> body = PrismPhysics.assemble(level, positions);
body.ifPresent(b -> b.setController(new MyController()));
```

The body stays anchored until it gets a controller. Air, liquids and unbreakable blocks are skipped, the limit is
`maxShipBlocks`, and player protections are **not** checked. Bodies built with the Assembly Core go through the same
events, so `PhysicsBodyEvent.Assembled` is the place to give them a controller.

## PhysicsBody

| Method | What it does |
|---|---|
| `blocks()` | Blocks by cell, read only |
| `toWorld(cell)`, `toCells(world)` | Converts positions |
| `rotation()`, `heading()` | Orientation |
| `mass()`, `centerOfMass()` | Weight, from the configured block weights |
| `velocity()` | Blocks moved during the last tick |
| `passengers()` | Who stands on it now |
| `tryMove(offset)`, `tryRotate(rotation)` | Moves unless the terrain is in the way |
| `place(offset, rotation)` | Moves through anything |
| `controller()`, `setController(c)` | What drives it |
| `takeControls(player, seat)`, `releaseControls()`, `pilot()` | Who drives it |
| `disassemble()` | Back to blocks |

`PrismPhysics.bodies(level)` lists the loaded ones and `PrismPhysics.of(entity)` finds the body behind an entity.

## Controllers

Implement `VehicleController` and register its type with `PrismPhysics.registerController` while your mod is being
constructed. `tick` runs once a tick. While a player has the controls, `input` receives their keys: A/D are `turn`,
W/S are `forward`, Jump/Sprint are `lift`, and Sneak lets go. `save` and `load` keep its state across reloads. A body
whose controller type is missing stays still and keeps its saved data.

Gravity is up to the controller: a body only falls if `tick` moves it down. `tryMove` handles one offset, so move each
axis on its own if running into a wall should not also stop a fall.

## Events

Posted on `NeoForge.EVENT_BUS`: `PhysicsBodyEvent.Assembling` (cancellable), `Assembled`, `Disassembled`, `Use`
(cancellable, a player right clicked one of its blocks), `Collided`, `Boarded` and `Left`. The last two only fire for
bodies that are loose, meaning they have or had a controller.

## Example: a hovering craft

Assemble something that has a lodestone, then right click the lodestone to fly it.

```java
import com.furiusmax.prismengine.api.physics.ControlInput;
import com.furiusmax.prismengine.api.physics.PhysicsBody;
import com.furiusmax.prismengine.api.physics.PhysicsBodyEvent;
import com.furiusmax.prismengine.api.physics.PrismPhysics;
import com.furiusmax.prismengine.api.physics.VehicleController;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Quaterniond;

/** A craft that hovers: W and S fly forwards and back, A and D turn, Jump and Sprint go up and down */
public final class HoverController implements VehicleController {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("mymod", "hover");
    private ControlInput keys = new ControlInput(0, 0, 0);
    private double heading;

    /** Call once from the constructor of your mod */
    public static void register() {
        PrismPhysics.registerController(ID, HoverController::new);
        // Right click on a lodestone of an assembled body to fly it
        NeoForge.EVENT_BUS.addListener((PhysicsBodyEvent.Use event) -> {
            PhysicsBody body = event.body();
            if (!body.blocks().get(event.cell()).is(Blocks.LODESTONE)) return;
            if (!(body.controller() instanceof HoverController)) {
                HoverController hover = new HoverController();
                hover.heading = body.heading();
                body.setController(hover);
            }
            body.takeControls(event.player(), event.cell());
            event.setCanceled(true);
        });
    }

    @Override
    public ResourceLocation id() {
        return ID;
    }

    @Override
    public void input(PhysicsBody body, ControlInput input) {
        keys = input;
    }

    @Override
    public void controlsReleased(PhysicsBody body) {
        keys = new ControlInput(0, 0, 0);
    }

    @Override
    public void tick(PhysicsBody body) {
        double next = heading + keys.turn() * 2;
        // Compass degrees grow clockwise, rotations about the Y axis the other way
        if (body.tryRotate(new Quaterniond().rotateY(-Math.toRadians(next)))) heading = next;
        double angle = Math.toRadians(heading);
        Vec3 move = new Vec3(-Math.sin(angle), 0, Math.cos(angle)).scale(keys.forward() * 0.3)
                .add(0, keys.lift() * 0.2, 0);
        if (move.lengthSqr() > 0) body.tryMove(move);
    }

    @Override
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("Heading", heading);
        return tag;
    }

    @Override
    public void load(CompoundTag tag) {
        heading = tag.getDouble("Heading");
    }
}
```
