package com.furiusmax.prismengine.physics;

import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.mixin.BlockEntityPositionAccessor;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.minecraft.core.Vec3i;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.VibrationParticleOption;
import net.minecraft.world.level.gameevent.BlockPositionSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * The hidden dimension where the blocks of structures really are. Each structure owns a plot of it, so chests,
 * furnaces, redstone and connections are handled by the game itself, and what moves in the world mirrors them.
 */
public final class PrismPlots {
    private PrismPlots() {}

    private static final Logger LOGGER = LogUtils.getLogger();

    public static final ResourceKey<Level> STORAGE = ResourceKey.create(Registries.DIMENSION,
            ResourceLocation.fromNamespaceAndPath("prismengine", "storage"));

    /** Plots start this far out, so their positions cannot be mistaken for places players visit */
    private static final int BASE = 20_000_000;
    private static final int SPACING = 2048;
    private static final int PER_ROW = 2000;
    private static final int BASE_Y = 64;

    /** Structures loaded on the server by plot */
    private static final Map<Integer, PrismStructure> ACTIVE = new HashMap<>();
    /** Where a block went when it left the ground or came back, for menus that remember its position */
    private static final Map<GlobalPos, GlobalPos> MOVED = new HashMap<>();

    static void register() {
        NeoForge.EVENT_BUS.addListener(PrismPlots::sound);
        NeoForge.EVENT_BUS.addListener(PrismPlots::vibration);
        NeoForge.EVENT_BUS.addListener(PrismPlots::join);
        NeoForge.EVENT_BUS.addListener(PrismPlots::placed);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
            ACTIVE.clear();
            MOVED.clear();
        });
    }

    /** @return whether a level is the server side of the storage dimension */
    public static boolean isStorage(Level level) {
        return !level.isClientSide && level.dimension() == STORAGE;
    }

    /** @return the storage dimension, or {@code null} if the world does not have it */
    static ServerLevel storage(MinecraftServer server) {
        return server.getLevel(STORAGE);
    }

    /** @return position in storage of the cell 0, 0, 0 of a plot */
    static BlockPos anchor(int plot) {
        return new BlockPos(BASE + plot % PER_ROW * SPACING, BASE_Y, plot / PER_ROW * SPACING);
    }

    private static int plotAt(BlockPos pos) {
        int column = Math.floorDiv(pos.getX() - BASE + SPACING / 2, SPACING);
        int row = Math.floorDiv(pos.getZ() + SPACING / 2, SPACING);
        return column < 0 || column >= PER_ROW || row < 0 ? -1 : row * PER_ROW + column;
    }

    static int allocate(ServerLevel storage) {
        return data(storage).take();
    }

    static void release(ServerLevel storage, int plot) {
        data(storage).give(plot);
    }

    static void activate(int plot, PrismStructure structure) {
        ACTIVE.put(plot, structure);
    }

    static void deactivate(int plot, PrismStructure structure) {
        ACTIVE.remove(plot, structure);
    }

    /** A block of the storage dimension changed */
    public static void changed(Level level, BlockPos pos) {
        if (!isStorage(level)) return;
        PrismStructure structure = ACTIVE.get(plotAt(pos));
        if (structure != null) structure.mark(pos.subtract(anchor(structure.plot())));
    }

    /** A block event happened in storage */
    public static void blockEvent(Level level, BlockPos pos, int id, int param) {
        if (!isStorage(level)) return;
        PrismStructure structure = ACTIVE.get(plotAt(pos));
        if (structure != null) structure.event(pos.subtract(anchor(structure.plot())), id, param);
    }

    /**
     * @return whether the player reaches a block kept in storage, or {@code null} if it is not one
     */
    public static Boolean reaches(Player player, BlockPos pos, double distance) {
        if (pos.getX() < BASE - SPACING || player.level().isClientSide) return null;
        PrismStructure structure = ACTIVE.get(plotAt(pos));
        if (structure == null) return null;
        if (structure.level() != player.level()) return false;
        Vec3 middle = structure.center(pos.subtract(anchor(structure.plot())));
        double range = player.blockInteractionRange() + distance;
        return AABB.ofSize(middle, 1, 1, 1).distanceToSqr(player.getEyePosition()) < range * range;
    }

    /**
     * @return whether the block a menu belongs to is now somewhere else and still in reach
     */
    public static boolean movedTo(Level level, BlockPos pos, Player player, Predicate<BlockState> valid) {
        if (level.isClientSide || level.getServer() == null) return false;
        GlobalPos at = GlobalPos.of(level.dimension(), pos);
        // A block may have gone up and down more than once while the menu stayed open
        for (int i = 0; i < 4; i++) {
            at = MOVED.get(at);
            if (at == null) return false;
            ServerLevel there = level.getServer().getLevel(at.dimension());
            if (there != null && valid.test(there.getBlockState(at.pos()))) {
                return player.canInteractWithBlock(at.pos(), 4);
            }
        }
        return false;
    }

    /** @return entities where a box of storage is seen, or {@code null} if the box is not in a structure */
    public static Integer entitiesOn(Level level, AABB box, Class<? extends Entity> type) {
        if (!isStorage(level)) return null;
        PrismStructure structure = ACTIVE.get(plotAt(BlockPos.containing(box.getCenter())));
        if (structure == null) return null;
        AABB seen = box.move(seen(structure, box.getCenter()).subtract(box.getCenter()));
        return structure.level().getEntitiesOfClass(type, seen, e -> !e.isSpectator() && !e.isIgnoringBlockTriggers())
                .size();
    }

    /** @return entities where a box of storage is seen, or {@code null} if the box is not in a structure */
    public static List<Entity> entitiesAt(Level level, AABB box) {
        if (!isStorage(level)) return null;
        PrismStructure structure = ACTIVE.get(plotAt(BlockPos.containing(box.getCenter())));
        if (structure == null) return null;
        AABB seen = box.move(seen(structure, box.getCenter()).subtract(box.getCenter()));
        return structure.level().getEntities(structure, seen);
    }

    /**
     * Moves blocks with their contents. Block entities are kept as the same objects, so open inventories stay open
     *
     * @param from level they are in
     * @param to level they go to
     * @param moves target of each source position
     * @param refused receives the blocks whose target was not free, or {@code null} to overwrite
     */
    static void move(ServerLevel from, ServerLevel to, Map<BlockPos, BlockPos> moves, List<Refused> refused) {
        move(from, to, moves, refused, Rotation.NONE);
    }

    /** Same, turning every block as well */
    static void move(ServerLevel from, ServerLevel to, Map<BlockPos, BlockPos> moves, List<Refused> refused,
                     Rotation turn) {
        record Lifted(BlockPos source, BlockPos target, BlockState state, BlockEntity entity) {}
        List<BlockPos> sources = new ArrayList<>(moves.keySet());
        // Out from the top and in from the bottom, so nothing loses its support on the way
        sources.sort(Comparator.comparingInt((BlockPos p) -> p.getY()).reversed());
        List<Lifted> lifted = new ArrayList<>();
        BlockPos low = null, high = null;
        Vec3i offset = Vec3i.ZERO;
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_MOVE_BY_PISTON;
        for (BlockPos source : sources) {
            BlockState state = from.getBlockState(source);
            if (state.isAir()) continue;
            BlockEntity entity = from.getBlockEntity(source);
            // Taken out first, so removing the block does not spill what it holds
            if (entity != null) from.removeBlockEntity(source);
            from.setBlock(source, Blocks.AIR.defaultBlockState(), flags);
            if (!from.getBlockState(source).isAir()) {
                LOGGER.warn("{} stayed at {} after being lifted", from.getBlockState(source), source);
            }
            lifted.add(new Lifted(source, moves.get(source), state.rotate(turn), entity));
            // Every block moves by the same amount
            offset = moves.get(source).subtract(source);
            low = low == null ? source : new BlockPos(Math.min(low.getX(), source.getX()),
                    Math.min(low.getY(), source.getY()), Math.min(low.getZ(), source.getZ()));
            high = high == null ? source : new BlockPos(Math.max(high.getX(), source.getX()),
                    Math.max(high.getY(), source.getY()), Math.max(high.getZ(), source.getZ()));
        }
        for (int i = lifted.size() - 1; i >= 0; i--) {
            Lifted block = lifted.get(i);
            BlockPos target = block.target();
            boolean free = refused == null
                    || !to.isOutsideBuildHeight(target) && to.getBlockState(target).canBeReplaced();
            if (free) {
                to.setBlock(target, block.state(), flags);
                MOVED.put(GlobalPos.of(from.dimension(), block.source()), GlobalPos.of(to.dimension(), target));
                MOVED.remove(GlobalPos.of(to.dimension(), target));
            }
            BlockEntity entity = block.entity();
            if (entity != null) {
                entity = carried(to, entity, block.state(), target);
                if (free && entity != null) {
                    to.setBlockEntity(entity);
                    entity.setChanged();
                }
            }
            if (!free) {
                LOGGER.warn("Could not put {} back at {}, {} is there", block.state(), target,
                        to.getBlockState(target));
            }
            if (!free) refused.add(new Refused(target, block.state(), entity));
        }
        // What the blocks still had to do goes with them, or a sensor or a button would stay on for good
        if (turn != Rotation.NONE) {
            for (Lifted block : lifted) {
                to.getBlockTicks().copyAreaFrom(from.getBlockTicks(), new BoundingBox(block.source()),
                        block.target().subtract(block.source()));
            }
        } else if (low != null) {
            to.getBlockTicks().copyAreaFrom(from.getBlockTicks(), BoundingBox.fromCorners(low, high), offset);
        }
    }

    /**
     * Block entities with a screen stay the same object, so it stays open. The rest are loaded anew, because many
     * remember where they were created, such as the ears of a sculk sensor
     */
    private static BlockEntity carried(ServerLevel level, BlockEntity entity, BlockState state, BlockPos target) {
        if (entity instanceof MenuProvider || entity instanceof EnderChestBlockEntity) {
            ((BlockEntityPositionAccessor) entity).prismengine$setPosition(target.immutable());
            entity.clearRemoved();
            return entity;
        }
        return BlockEntity.loadStatic(target.immutable(), state,
                entity.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
    }

    /** A block that could not be put down */
    record Refused(BlockPos pos, BlockState state, BlockEntity entity) {}

    /** Shows particles of storage where their structure is */
    public static int particles(ServerLevel level, ParticleOptions type, double x, double y, double z, int count,
                                double dx, double dy, double dz, double speed) {
        PrismStructure structure = ACTIVE.get(plotAt(BlockPos.containing(x, y, z)));
        if (structure == null) return 0;
        Vec3 at = seen(structure, new Vec3(x, y, z));
        // A vibration also says where it goes
        if (type instanceof VibrationParticleOption vibration) {
            Vec3 goal = vibration.getDestination().getPosition(level).orElse(null);
            if (goal == null) return 0;
            type = new VibrationParticleOption(new BlockPositionSource(BlockPos.containing(seen(structure, goal))),
                    vibration.getArrivalInTicks());
        }
        return ((ServerLevel) structure.level()).sendParticles(type, at.x, at.y, at.z,
                count, dx, dy, dz, speed);
    }

    /** @return where a point of storage is seen in the world */
    private static Vec3 seen(PrismStructure structure, Vec3 kept) {
        return structure.frame().toWorld(kept.subtract(Vec3.atLowerCornerOf(anchor(structure.plot()))));
    }

    /** What happens near a structure is heard by its sculk sensors */
    private static void vibration(VanillaGameEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || isStorage(level)) return;
        Vec3 at = event.getEventPosition();
        for (PrismStructure structure : PrismStructure.in(level)) {
            // The widest range a sensor has
            if (structure.plot() < 0 || !structure.getBoundingBox().inflate(16).contains(at)) continue;
            Vec3 kept = structure.frame().toCells(at).add(Vec3.atLowerCornerOf(anchor(structure.plot())));
            storage(level.getServer()).gameEvent(event.getVanillaEvent(), kept, event.getContext());
        }
    }

    /** Sounds made by blocks in storage are heard where the structure is */
    private static void sound(PlayLevelSoundEvent.AtPosition event) {
        Level level = event.getLevel();
        if (!isStorage(level) || event.getSound() == null) return;
        BlockPos pos = BlockPos.containing(event.getPosition());
        PrismStructure structure = ACTIVE.get(plotAt(pos));
        event.setCanceled(true);
        if (structure == null) return;
        Vec3 seen = seen(structure, event.getPosition());
        ((ServerLevel) structure.level()).playSeededSound(null, seen.x, seen.y, seen.z, event.getSound(),
                event.getSource(), event.getNewVolume(), event.getNewPitch(), level.random.nextLong());
    }

    /**
     * What comes out of blocks in storage appears where the structure is: drops, arrows from a dispenser, lit TNT
     */
    private static void join(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !isStorage(level)) return;
        Entity entity = event.getEntity();
        if (entity instanceof Player) return;
        PrismStructure structure = ACTIVE.get(plotAt(entity.blockPosition()));
        // Nothing else can live there, nobody would ever see it again
        event.setCanceled(true);
        if (structure == null) return;
        ServerLevel world = (ServerLevel) structure.level();
        Vec3 seen = seen(structure, entity.position());
        if (entity instanceof ItemEntity item) {
            ItemEntity drop = new ItemEntity(world, seen.x, seen.y, seen.z, item.getItem().copy());
            drop.setDefaultPickUpDelay();
            world.addFreshEntity(drop);
        } else if (entity instanceof ExperienceOrb orb) {
            ExperienceOrb.award(world, seen, orb.getValue());
        } else {
            Entity copy = entity.getType().create(world);
            if (copy == null) return;
            copy.restoreFrom(entity);
            Vec3 motion = structure.frame().turn(entity.getDeltaMovement());
            float yaw = entity.getYRot() + structure.heading(), pitch = entity.getXRot();
            // Projectiles measure their angles from the way they fly, mirrored from those of everything else
            if (entity instanceof Projectile && motion.lengthSqr() > 1.0E-6) {
                yaw = (float) Math.toDegrees(Math.atan2(motion.x, motion.z));
                pitch = (float) Math.toDegrees(Math.atan2(motion.y, motion.horizontalDistance()));
            }
            copy.moveTo(seen.x, seen.y, seen.z, yaw, pitch);
            copy.yRotO = yaw;
            copy.xRotO = pitch;
            copy.setDeltaMovement(motion);
            world.addFreshEntity(copy);
        }
    }

    /** Building on a structure has the limits of the config, and no block goes inside somebody */
    private static void placed(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !isStorage(level)) return;
        PrismStructure structure = ACTIVE.get(plotAt(event.getPos()));
        if (structure == null) return;
        BlockPos cell = event.getPos().subtract(anchor(structure.plot()));
        int radius = PrismConfig.STRUCTURE_BUILD_RADIUS.get();
        if (Mth.abs(cell.getX()) > radius || Mth.abs(cell.getZ()) > radius || cell.getY() < 0
                || cell.getY() >= PrismConfig.STRUCTURE_BUILD_HEIGHT.get()) {
            event.setCanceled(true);
            return;
        }
        var shape = event.getPlacedBlock().getCollisionShape(level, event.getPos());
        if (shape.isEmpty()) return;
        AABB space = shape.bounds().move(structure.center(cell).subtract(0.5, 0.5, 0.5)).deflate(0.01);
        if (!structure.level().getEntities(structure, space, e -> e.blocksBuilding).isEmpty()) event.setCanceled(true);
    }

    private static Plots data(ServerLevel storage) {
        return storage.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(Plots::new, Plots::load), "prismengine_plots");
    }

    /** Which plots are taken, so freed ones are used again and the world does not keep growing */
    private static final class Plots extends SavedData {
        private int next;
        private final List<Integer> free = new ArrayList<>();

        static Plots load(CompoundTag tag, HolderLookup.Provider registries) {
            Plots plots = new Plots();
            plots.next = tag.getInt("Next");
            for (int plot : tag.getIntArray("Free")) plots.free.add(plot);
            return plots;
        }

        int take() {
            setDirty();
            return free.isEmpty() ? next++ : free.remove(free.size() - 1);
        }

        void give(int plot) {
            setDirty();
            free.add(plot);
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putInt("Next", next);
            tag.putIntArray("Free", free);
            return tag;
        }
    }
}
