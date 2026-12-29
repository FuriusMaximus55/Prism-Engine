package com.furiusmax.prismengine.api.physics;

import com.furiusmax.prismengine.physics.PrismAssembly;
import com.furiusmax.prismengine.physics.PrismStructure;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/**
 * Entry point of the physics API
 */
public final class PrismPhysics {
    private PrismPhysics() {}

    private static final Map<ResourceLocation, Supplier<? extends VehicleController>> CONTROLLERS =
            new ConcurrentHashMap<>();

    /**
     * Makes a type of vehicle known, do it while your mod is being constructed
     *
     * @param id id its controllers return from {@link VehicleController#id}
     * @param factory creates an empty controller, {@link VehicleController#load} fills it
     */
    public static void registerController(ResourceLocation id, Supplier<? extends VehicleController> factory) {
        if (CONTROLLERS.putIfAbsent(id, factory) != null) {
            throw new IllegalStateException("A vehicle controller is already registered as " + id);
        }
    }

    /**
     * @param id id of a type
     * @return a new controller of that type, or {@code null} if nothing registered it
     */
    @Nullable
    public static VehicleController createController(ResourceLocation id) {
        Supplier<? extends VehicleController> factory = CONTROLLERS.get(id);
        return factory == null ? null : factory.get();
    }

    /**
     * Turns blocks of the world into a body, anchored where it is until it gets a controller. Permissions of players
     * are not checked, that is up to the caller
     *
     * @param level level of the blocks
     * @param blocks blocks to take. Air, liquids and unbreakable ones are skipped
     * @return the body, empty if there is nothing to take, it is too big or an event refused it
     */
    public static Optional<PhysicsBody> assemble(ServerLevel level, Collection<BlockPos> blocks) {
        return Optional.ofNullable(PrismAssembly.assemble(level, blocks));
    }

    /**
     * @param level a server level
     * @return every body loaded in it
     */
    public static List<PhysicsBody> bodies(ServerLevel level) {
        List<PhysicsBody> found = new ArrayList<>();
        for (PrismStructure structure : PrismStructure.in(level)) {
            if (structure.isBody()) found.add(structure);
        }
        return found;
    }

    /**
     * @param entity any entity
     * @return the body it stands for, empty if it is something else
     */
    public static Optional<PhysicsBody> of(Entity entity) {
        return entity instanceof PrismStructure structure && structure.isBody() ? Optional.of(structure)
                : Optional.empty();
    }
}
