package com.furiusmax.prismengine.physics;

import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import com.furiusmax.prismengine.mixin.ConnectionFlightAccessor;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.furiusmax.prismengine.PrismConfig;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.joml.Quaterniond;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Pieces of terrain that move and can be stood on
 */
public final class PrismBodies {
    private PrismBodies() {}

    /** Full blocks of ground taken */
    private static final int DEPTH = 3;
    /** How far up whatever stands on the ground is taken with it */
    private static final int ABOVE = 16;

    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, "prismengine");

    /** Blocks moving as one piece */
    public static final DeferredHolder<EntityType<?>, EntityType<PrismStructure>> STRUCTURE = ENTITIES.register("structure",
            () -> EntityType.Builder.<PrismStructure>of(PrismStructure::new, MobCategory.MISC)
                    .sized(1, 1)
                    .clientTrackingRange(16)
                    .updateInterval(20)
                    .noSummon()
                    .build("structure"));

    /**
     * Registers the entity and the command
     *
     * @param modBus event bus of the mod
     */
    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        PrismPlots.register();
        NeoForge.EVENT_BUS.addListener(StructureMechanics::keepSleeping);
        NeoForge.EVENT_BUS.addListener(Wind::register);
        NeoForge.EVENT_BUS.addListener(PrismBodies::keepOutOfHulls);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> Wind.reset());
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(
                Commands.literal("prism").then(Commands.literal("rotate")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("yaw", FloatArgumentType.floatArg(-360, 360))
                                .executes(c -> rotate(c.getSource(), FloatArgumentType.getFloat(c, "yaw"), 0, 0))
                                .then(Commands.argument("pitch", FloatArgumentType.floatArg(-180, 180))
                                        .executes(c -> rotate(c.getSource(), FloatArgumentType.getFloat(c, "yaw"),
                                                FloatArgumentType.getFloat(c, "pitch"), 0))
                                        .then(Commands.argument("roll", FloatArgumentType.floatArg(-180, 180))
                                                .executes(c -> rotate(c.getSource(),
                                                        FloatArgumentType.getFloat(c, "yaw"),
                                                        FloatArgumentType.getFloat(c, "pitch"),
                                                        FloatArgumentType.getFloat(c, "roll")))))))));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(
                Commands.literal("prism").then(Commands.literal("raise")
                        .requires(source -> source.hasPermission(2))
                        .executes(c -> command(c.getSource(), 2, 6, 6))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(0, 32))
                                .executes(c -> command(c.getSource(),
                                        IntegerArgumentType.getInteger(c, "radius"), 6, 6))
                                .then(Commands.argument("height", FloatArgumentType.floatArg(1, 200))
                                        .executes(c -> command(c.getSource(),
                                                IntegerArgumentType.getInteger(c, "radius"),
                                                FloatArgumentType.getFloat(c, "height"), 6))
                                        .then(Commands.argument("seconds", FloatArgumentType.floatArg(0, 120))
                                                .executes(c -> command(c.getSource(),
                                                        IntegerArgumentType.getInteger(c, "radius"),
                                                        FloatArgumentType.getFloat(c, "height"),
                                                        FloatArgumentType.getFloat(c, "seconds")))))))));
    }

    /** Turns the closest structure, to try rotation out while there is nothing to steer with */
    private static int rotate(CommandSourceStack source, float yaw, float pitch, float roll) {
        PrismStructure closest = null;
        double best = 64 * 64;
        for (PrismStructure structure : PrismStructure.in(source.getLevel())) {
            double distance = structure.getBoundingBox().distanceToSqr(source.getPosition());
            if (distance < best) {
                best = distance;
                closest = structure;
            }
        }
        if (closest == null) {
            source.sendFailure(Component.literal("There is no structure near you"));
            return 0;
        }
        closest.turnTo(new Quaterniond().rotateY(-Math.toRadians(yaw)).rotateX(Math.toRadians(pitch))
                .rotateZ(Math.toRadians(roll)), 80);
        return 1;
    }

    private static int command(CommandSourceStack source, int radius, float height, float seconds) {
        BlockPos center = BlockPos.containing(source.getPosition());
        ServerPlayer player = source.getPlayer();
        int raised = raise(source.getLevel(), center, radius, height, seconds, player);
        if (raised == 0) source.sendFailure(Component.literal("There is no terrain here that can be raised"));
        return raised;
    }

    /**
     * Lifts a round piece of the ground, holds it in the air and puts it back where it was
     *
     * @param level level of the terrain
     * @param center block the platform is centered on
     * @param radius radius in blocks, limited by the config
     * @param height blocks it rises, limited by the config
     * @param seconds time it stays up
     * @param player who causes it, so protections can refuse, or {@code null}
     * @return blocks that left the ground
     */
    public static int raise(ServerLevel level, BlockPos center, int radius, float height, float seconds,
                            ServerPlayer player) {
        radius = Mth.clamp(radius, 0, PrismConfig.RAISE_MAX_RADIUS.get());
        height = Mth.clamp(height, 1, PrismConfig.RAISE_MAX_HEIGHT.get());
        ServerLevel storage = room(level);
        if (storage == null) return 0;
        Set<BlockPos> taken = new LinkedHashSet<>();
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x * x + z * z <= radius * radius + radius) takeColumn(level, center.offset(x, 0, z), player, taken);
            }
        }
        keepPairs(level, player, taken);
        if (taken.isEmpty()) return 0;
        int bottom = taken.stream().mapToInt(BlockPos::getY).min().orElseThrow();
        PrismStructure structure = assemble(level, storage, taken, new BlockPos(center.getX(), bottom, center.getZ()));
        structure.setLift(height, seconds, Math.max(10, Math.round(height * 4)));
        return spawn(level, structure) ? taken.size() : 0;
    }

    /** @return a structure made of blocks of the world, which leave it. Not added to the level yet */
    static PrismStructure assemble(ServerLevel level, ServerLevel storage, Set<BlockPos> taken, BlockPos origin) {
        int plot = PrismPlots.allocate(storage);
        BlockPos anchor = PrismPlots.anchor(plot);
        Map<BlockPos, BlockPos> moves = new LinkedHashMap<>();
        Set<BlockPos> cells = new LinkedHashSet<>();
        for (BlockPos pos : taken) {
            BlockPos cell = pos.subtract(origin);
            cells.add(cell);
            moves.put(pos, anchor.offset(cell));
        }
        PrismPlots.move(level, storage, moves, null);
        PrismStructure structure = new PrismStructure(STRUCTURE.get(), level);
        structure.setUp(storage, plot, origin, cells);
        return structure;
    }

    /** Should the world refuse the entity, the blocks go back right away */
    static boolean spawn(ServerLevel level, PrismStructure structure) {
        if (level.addFreshEntity(structure)) return true;
        structure.restore();
        return false;
    }

    /** @return the storage dimension if another structure can start moving in the level, or {@code null} */
    static ServerLevel room(ServerLevel level) {
        ServerLevel storage = PrismPlots.storage(level.getServer());
        return level == storage || PrismStructure.in(level).size() >= PrismConfig.MAX_STRUCTURES.get() ? null : storage;
    }

    /** Double chests and beds cut by the edge of the platform take their other half, without its ground */
    static void keepPairs(ServerLevel level, ServerPlayer player, Set<BlockPos> taken) {
        for (BlockPos pos : List.copyOf(taken)) {
            BlockState state = level.getBlockState(pos);
            Direction side = null;
            if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                side = ChestBlock.getConnectedDirection(state);
            } else if (state.getBlock() instanceof BedBlock) {
                side = BedBlock.getConnectedDirection(state);
            }
            if (side == null) continue;
            // A half that may not move keeps the whole piece on the ground
            if (movable(level, pos.relative(side), player)) taken.add(pos.relative(side));
            else taken.remove(pos);
        }
    }

    private static void takeColumn(ServerLevel level, BlockPos near, ServerPlayer player, Set<BlockPos> taken) {
        BlockPos.MutableBlockPos pos = near.mutable().move(0, 2, 0);
        // The surface is the first solid block with room above it
        for (int i = 0; i < 6; i++, pos.move(0, -1, 0)) {
            if (solid(level, pos) && !solid(level, pos.above())) break;
        }
        if (!solid(level, pos)) return;
        BlockPos surface = pos.immutable();
        // Whatever stands on a chest or a fence is found going up, the ground going down
        int ground = 0;
        for (int i = 0; i < DEPTH + 4 && ground < DEPTH; i++) {
            BlockPos at = surface.below(i);
            if (!movable(level, at, player)) break;
            taken.add(at);
            if (level.getBlockState(at).isSolidRender(level, at)) ground++;
        }
        if (!taken.contains(surface)) return;
        for (int i = 1; i <= ABOVE && movable(level, surface.above(i), player); i++) taken.add(surface.above(i));
    }

    static boolean solid(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /** Bedrock, fluids and protected land stay where they are */
    static boolean movable(ServerLevel level, BlockPos pos, ServerPlayer player) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !state.getFluidState().isEmpty() || state.getDestroySpeed(level, pos) < 0) return false;
        if (player == null) return true;
        return level.mayInteract(player, pos)
                && !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled();
    }

    /** Keeps the server from treating a rider as flying, which would kick them */
    static void keepGrounded(ServerPlayer player) {
        ((ConnectionFlightAccessor) player.connection).prismengine$setAboveGroundTicks(0);
    }

    /** The world has water inside a hull below the water line, but nothing is born there on its own */
    private static void keepOutOfHulls(FinalizeSpawnEvent event) {
        MobSpawnType type = event.getSpawnType();
        // What a player asks for is left alone
        if (type != MobSpawnType.NATURAL && type != MobSpawnType.CHUNK_GENERATION && type != MobSpawnType.PATROL
                && type != MobSpawnType.STRUCTURE && type != MobSpawnType.REINFORCEMENT) return;
        var level = event.getLevel().getLevel();
        if (PrismStructure.dryAt(level, new Vec3(event.getX(), event.getY() + 0.1, event.getZ()))) {
            event.setSpawnCancelled(true);
        }
    }
}
