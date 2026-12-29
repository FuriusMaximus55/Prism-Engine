package com.furiusmax.prismengine.physics;

import com.furiusmax.prismengine.api.physics.ControlInput;
import com.furiusmax.prismengine.api.physics.PhysicsBody;
import com.furiusmax.prismengine.api.physics.PhysicsBodyEvent;
import com.furiusmax.prismengine.api.physics.PrismPhysics;
import com.furiusmax.prismengine.api.physics.VehicleController;
import java.util.Collections;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.AbstractChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import java.util.ArrayList;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Spawner;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import java.util.WeakHashMap;
import net.minecraft.world.level.gameevent.GameEvent;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import java.util.Arrays;
import net.minecraft.world.entity.Mob;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Rotation;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Blocks that move as one piece, stand on their own collision and can be mined. Its height only depends on its
 * age, so server and clients move it on their own without positions being sent.
 * <p>
 * The entity box only says where it is. Collision comes block by block through {@link #addShapes}.
 */
public class PrismStructure extends Entity implements IEntityWithComplexSpawn, PhysicsBody {
    /** Highest ledge a rider is lifted onto, more than any lift moves in a tick */
    private static final double STEP = 0.75;
    /** Loaded structures per level. Entity searches would miss the edges of something this wide */
    private static final Map<Level, List<PrismStructure>> LOADED = new ConcurrentHashMap<>();

    /** Mirror of the blocks in storage, by position relative to the block the entity stands on */
    private final Map<BlockPos, BlockState> cells = new LinkedHashMap<>();
    /** What the block entities show */
    private final Map<BlockPos, CompoundTag> data = new HashMap<>();
    /** Client block entities that are only there to be drawn */
    private final Map<BlockPos, BlockEntity> visuals = new HashMap<>();
    /** How many have each chest open, to swing its lid */
    private final Map<BlockPos, Integer> lids = new HashMap<>();
    /** Server: where each rider was and how far it has walked, for footsteps */
    private final Map<Entity, Vec3> riders = new WeakHashMap<>();
    private final Map<Entity, Double> walked = new WeakHashMap<>();
    /** Client: ticks the local player stays with it after leaving its floor, so a jump turns along */
    private int aboard;
    /** Client: height above the structure of whoever rides it, and ticks left to hold them there */
    private final Map<Entity, Double> seats = new WeakHashMap<>();
    private int trailing;
    /** Server: cells to read again from storage */
    private final Set<BlockPos> dirty = new LinkedHashSet<>();
    /** Server: air that was flooded when it left the sea, emptied again when it comes back */
    private final List<BlockPos> drained = new ArrayList<>();
    /** Orientation now, a tick ago, and the turn under way */
    private final Quaterniond orientation = new Quaterniond(), lastOrientation = new Quaterniond();
    private final Quaterniond turnFrom = new Quaterniond(), turnTo = new Quaterniond();
    private int turnTicks, turnAge;
    /** Point it turns around, in cells. Stays where it was set, or blocks would jump when one is added */
    private Vec3 pivot;
    /** Corners of the box around the cells */
    private BlockPos low = BlockPos.ZERO, high = BlockPos.ZERO;
    /** Whether it floats and is steered */
    private boolean sailing;
    /** Client: sails and anchors as last told. On the server the ship has its own */
    private final Rigging rigging = new Rigging();
    /** Server: what drives it */
    private VehicleController driver;
    /** Server: saved controller of a type nothing has registered, kept so it is not lost */
    private CompoundTag orphan;
    /** Server: player at the controls and the cell they have to stay close to */
    private UUID pilot;
    private BlockPos seat = BlockPos.ZERO;
    /** Server: who holds it with a kinetic gun, and how far from their eyes */
    private UUID holder;
    private double holdDistance;
    /** Server: blocks moved during the last tick */
    private Vec3 moved = Vec3.ZERO;
    /** Client: where the server has it, and the wheel now and a tick ago */
    private Vec3 sailPosition;
    private final Quaterniond sailTurn = new Quaterniond();
    private float wheel, lastWheel, sailWheel;
    private ShipShape shape;
    private int shapeVersion = -1;
    /** What the hull was like while whole */
    private final HullMemory hull = new HullMemory();
    /** Height in cells the water inside has reached */
    private double flood = -1000;
    /** Server: version whose hull has been checked for holes */
    private int checked = -1;
    /** Server: mobs busy with a task, which are not sent strolling, and when they last said so */
    private final Map<Mob, Integer> busy = new WeakHashMap<>();
    /** Server: where the crew at work stand, in cells. They are put there, the deck would slide from under them */
    private final Map<Mob, Vec3> posts = new WeakHashMap<>();
    /** Sail setting of the ship */
    private int sailSetting;
    /** Server: who is on a ship, with ticks left before it is forgotten */
    private final Map<Entity, Integer> aboardShip = new WeakHashMap<>();
    /** Server: where each mob aboard is walking to, in cells, and ticks left to get there */
    private final Map<Mob, Errand> errands = new WeakHashMap<>();
    /** Client: where on the ship each of them is, drawn now and as last told */
    private final Map<Integer, Place> places = new HashMap<>();
    /** Client: how far each walked over the deck last tick, which is what moves its legs */
    private static final Map<Entity, Float> STRIDES = new WeakHashMap<>();

    private record Errand(Vec3 goal, int until) {}

    /** Server: cells that get random ticks, and the progress towards the next one */
    private final List<BlockPos> growing = new ArrayList<>();
    private int growingVersion = -1;
    private double growth;

    private static final class Place {
        private Vec3 at, goal;

        private Place(Vec3 at) {
            this.at = goal = at;
        }
    }
    /** Server: set while it flies, thrown or falling */
    private StructureFlight flight;
    private boolean flying;
    private Vec3 netPosition, netVelocity;
    private int netAge;
    /** Plot of storage that holds the blocks */
    private int plot = -1;
    private boolean restored;
    /** Server: chunks of storage kept loaded */
    private final Set<ChunkPos> forced = new HashSet<>();
    private int version;
    private double baseY;
    private float lift;
    private int rise = 1;
    private int hold;
    private int age;
    private int reach;
    private int tall = 1;

    public PrismStructure(EntityType<? extends PrismStructure> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /** @return structures of a level, client or server */
    public static List<PrismStructure> in(Level level) {
        return LOADED.getOrDefault(level, List.of());
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        LOADED.computeIfAbsent(level(), l -> new CopyOnWriteArrayList<>()).add(this);
        if (!level().isClientSide && plot >= 0) {
            PrismPlots.activate(plot, this);
            forceChunks();
            // Furnaces and the like may have changed since this was saved
            dirty.addAll(cells.keySet());
        }
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (!level().isClientSide && plot >= 0) {
            PrismPlots.deactivate(plot, this);
            unforceChunks();
        }
        List<PrismStructure> list = LOADED.get(level());
        if (list == null) return;
        list.remove(this);
        if (list.isEmpty()) LOADED.remove(level());
    }

    void setUp(ServerLevel storage, int plot, BlockPos origin, Set<BlockPos> taken) {
        this.plot = plot;
        BlockPos anchor = PrismPlots.anchor(plot);
        for (BlockPos cell : taken) {
            BlockState state = storage.getBlockState(anchor.offset(cell));
            if (state.isAir()) continue;
            cells.put(cell, state);
            CompoundTag tag = shown(storage, anchor.offset(cell));
            if (tag != null) data.put(cell, tag);
            int open = ChestBlockEntity.getOpenCount(storage, anchor.offset(cell));
            if (open > 0) lids.put(cell, open);
        }
        baseY = origin.getY();
        setPos(origin.getX() + 0.5, baseY, origin.getZ() + 0.5);
        measure();
        pivot = middle();
    }

    /** Makes it go up, stay and come back */
    void setLift(float height, float seconds, int riseTicks) {
        lift = height;
        rise = riseTicks;
        hold = Math.round(seconds * 20);
    }

    /** Server: keeps it where it was built until its core is used */
    void anchor(List<BlockPos> hold) {
        lift = 0;
        rise = 1;
        this.hold = Integer.MAX_VALUE / 2;
        drained.addAll(hold);
        shape();
    }

    /** Server: makes it move freely instead */
    void setFlight(StructureFlight flight) {
        this.flight = flight;
        flying = true;
    }

    /** Client: where the server says a flying structure is and where it is going */
    public void motion(Vec3 position, Vec3 velocity) {
        netPosition = position;
        netVelocity = velocity;
        netAge = 0;
    }

    private static CompoundTag shown(ServerLevel storage, BlockPos pos) {
        BlockEntity entity = storage.getBlockEntity(pos);
        if (entity == null) return null;
        CompoundTag tag = entity.getUpdateTag(storage.registryAccess());
        return tag.isEmpty() ? null : tag;
    }

    int plot() {
        return plot;
    }

    /** A block of the plot changed, it is read again at the next tick */
    void mark(BlockPos cell) {
        if (!restored) dirty.add(cell.immutable());
    }

    /** @return where a cell is kept, the position its client block entity has */
    public BlockPos kept(BlockPos cell) {
        return PrismPlots.anchor(Math.max(0, plot)).offset(cell);
    }

    /** @return block entities being drawn, client only */
    public Map<BlockPos, BlockEntity> visuals() {
        return visuals;
    }

    /** A block event of one of the blocks, on either side */
    public void event(BlockPos cell, int id, int param) {
        BlockState state = cells.get(cell);
        if (state == null) return;
        // Only lids keep their state, a bell must not ring again later
        if (id == 1 && (state.getBlock() instanceof AbstractChestBlock<?>
                || state.getBlock() instanceof ShulkerBoxBlock)) {
            lids.put(cell.immutable(), param);
        }
        if (level().isClientSide) {
            BlockEntity entity = visuals.get(cell);
            if (entity != null) entity.triggerEvent(id, param);
        } else {
            PacketDistributor.sendToPlayersTrackingEntity(this,
                    new StructurePayloads.Event(getId(), cell.immutable(), id, param));
        }
    }

    /** @return grows every time a block changes */
    public int version() {
        return version;
    }

    /**
     * @param cell position in the structure
     * @return block entity to draw there, client only, or {@code null}
     */
    public BlockEntity visual(BlockPos cell) {
        BlockState state = cells.get(cell);
        if (state == null || !(state.getBlock() instanceof EntityBlock block)) return null;
        return visuals.computeIfAbsent(cell, c -> {
            // At the far position of the plot, where the client has no neighbors to confuse it
            BlockEntity entity = block.newBlockEntity(PrismPlots.anchor(Math.max(0, plot)).offset(c), state);
            if (entity == null) return null;
            entity.setLevel(level());
            CompoundTag tag = data.get(c);
            if (tag != null) entity.loadWithComponents(tag, level().registryAccess());
            int open = lids.getOrDefault(c, 0);
            if (open > 0) entity.triggerEvent(1, open);
            return entity;
        });
    }

    /** Applies a change sent by the server */
    public void apply(StructurePayloads.Change change) {
        BlockState state = Block.stateById(change.state());
        if (state.isAir()) {
            cells.remove(change.cell());
            lids.remove(change.cell());
        } else {
            cells.put(change.cell(), state);
        }
        if (change.data() == null) data.remove(change.cell());
        else data.put(change.cell(), change.data());
        visuals.remove(change.cell());
        measure();
    }

    /** Server: reads the changed cells from storage and tells the clients */
    private void sync() {
        if (dirty.isEmpty()) return;
        ServerLevel storage = PrismPlots.storage(level().getServer());
        BlockPos anchor = PrismPlots.anchor(plot);
        List<StructurePayloads.Change> changes = new ArrayList<>();
        for (BlockPos cell : dirty) {
            BlockPos at = anchor.offset(cell);
            BlockState state = storage.getBlockState(at);
            CompoundTag tag = state.isAir() ? null : shown(storage, at);
            if (Objects.equals(cells.get(cell), state.isAir() ? null : state) && Objects.equals(data.get(cell), tag)) {
                continue;
            }
            var change = new StructurePayloads.Change(cell, Block.getId(state), tag);
            apply(change);
            changes.add(change);
        }
        dirty.clear();
        if (changes.isEmpty()) return;
        forceChunks();
        PacketDistributor.sendToPlayersTrackingEntity(this, new StructurePayloads.Changed(getId(), changes));
    }

    /** Crops, saplings and the like. The game only does this near players, and there are none in storage */
    private void grow() {
        if (growingVersion != version) {
            growingVersion = version;
            growing.clear();
            cells.forEach((cell, state) -> {
                if (state.isRandomlyTicking()) growing.add(cell);
            });
        }
        if (growing.isEmpty()) return;
        // As often as in the world: so many blocks out of each 16 cubed a tick
        growth += growing.size() * level().getGameRules().getInt(GameRules.RULE_RANDOMTICKING) / 4096.0;
        ServerLevel storage = PrismPlots.storage(level().getServer());
        BlockPos anchor = PrismPlots.anchor(plot);
        for (; growth >= 1; growth--) {
            BlockPos at = anchor.offset(growing.get(random.nextInt(growing.size())));
            BlockState state = storage.getBlockState(at);
            if (state.isRandomlyTicking()) state.randomTick(storage, at, storage.random);
        }
    }

    /** Keeps the blocks working: furnaces, hoppers and redstone only run in loaded chunks */
    private void forceChunks() {
        ServerLevel storage = PrismPlots.storage(level().getServer());
        BlockPos anchor = PrismPlots.anchor(plot);
        for (int x = (anchor.getX() - reach) >> 4; x <= (anchor.getX() + reach) >> 4; x++) {
            for (int z = (anchor.getZ() - reach) >> 4; z <= (anchor.getZ() + reach) >> 4; z++) {
                if (forced.add(new ChunkPos(x, z))) storage.setChunkForced(x, z, true);
            }
        }
    }

    private void unforceChunks() {
        ServerLevel storage = PrismPlots.storage(level().getServer());
        for (ChunkPos chunk : forced) storage.setChunkForced(chunk.x, chunk.z, false);
        forced.clear();
    }

    private void measure() {
        reach = 0;
        tall = 1;
        int minX = 0, minY = 0, minZ = 0, maxX = 0, maxY = 0, maxZ = 0;
        for (BlockPos cell : cells.keySet()) {
            reach = Math.max(reach, Math.max(Math.abs(cell.getX()), Math.abs(cell.getZ())));
            tall = Math.max(tall, cell.getY() + 1);
            minX = Math.min(minX, cell.getX());
            minY = Math.min(minY, cell.getY());
            minZ = Math.min(minZ, cell.getZ());
            maxX = Math.max(maxX, cell.getX());
            maxY = Math.max(maxY, cell.getY());
            maxZ = Math.max(maxZ, cell.getZ());
        }
        low = new BlockPos(minX, minY, minZ);
        high = new BlockPos(maxX, maxY, maxZ);
        version++;
        refreshDimensions();
    }

    private Vec3 middle() {
        return new Vec3((low.getX() + high.getX() + 1) / 2.0, (low.getY() + high.getY() + 1) / 2.0,
                (low.getZ() + high.getZ() + 1) / 2.0);
    }

    /** @return whether it is anything but upright and facing as built */
    public boolean rotated() {
        // The super constructor asks before the fields are set. A ship moves in ways only the turned maths handles
        return orientation != null && (sailing || Math.abs(orientation.w) < 0.9999999);
    }

    /** Whether it is rotated or was a tick ago, which needs riders carried around with it */
    private boolean turned() {
        return rotated() || Math.abs(lastOrientation.w) < 0.9999999;
    }

    private Vec3 pivot() {
        return pivot == null ? Vec3.ZERO : pivot;
    }

    /** @return where it is right now */
    public StructureFrame frame() {
        return new StructureFrame(new Vec3(getX() - 0.5, getY(), getZ() - 0.5), pivot(), new Quaterniond(orientation));
    }

    private StructureFrame lastFrame() {
        return new StructureFrame(new Vec3(xo - 0.5, yo, zo - 0.5), pivot(), new Quaterniond(lastOrientation));
    }

    /**
     * @param partialTick fraction of the current tick
     * @return point it turns around and orientation, to draw it between two ticks
     */
    public Quaterniond orientation(float partialTick) {
        return lastOrientation.slerp(orientation, partialTick, new Quaterniond());
    }

    /** @return point it turns around, in cells */
    public Vec3 turningPoint() {
        return pivot();
    }

    /** @return compass angle its south side faces, in the degrees entities use */
    public float heading() {
        Vector3d south = orientation.transform(new Vector3d(0, 0, 1));
        return (float) Math.toDegrees(Math.atan2(-south.x, south.z));
    }

    /** @return weight, hull and sails, worked out again when a block changes */
    public ShipShape shape() {
        if (shape == null || shapeVersion != version) {
            shape = new ShipShape(cells, hull.room);
            shapeVersion = version;
            hull.learn(shape, cells);
        }
        return shape;
    }

    HullMemory hull() {
        return hull;
    }

    /** @return height in cells of the water inside the hull, far below it when dry */
    public double flood() {
        return flood;
    }

    /** @return cells of the room inside, to draw the water in them */
    public Set<BlockPos> room() {
        return hull.room;
    }

    void flooded(double level) {
        flood = level;
    }

    /** A hole in an assembled structure sets it loose, or it would hang there taking no water */
    private void checkHull() {
        if (checked == version || hold != Integer.MAX_VALUE / 2) return;
        checked = version;
        ShipShape now = shape();
        if (!hull.breaches(now, cells).isEmpty()) setController(new ShipPhysics(heading()));
    }

    public boolean sailing() {
        return sailing;
    }

    /** @return turn of the wheel in degrees, to draw it */
    public float wheel(float partialTick) {
        return Mth.lerp(partialTick, lastWheel, wheel);
    }

    /** Server: where the physics of the ship put it this tick */
    void sail(Vec3 position, Quaterniond turn, float wheelAngle, int sails) {
        sailSetting = sails;
        orientation.set(turn).normalize();
        wheel = wheelAngle;
        setPos(position.x, position.y, position.z);
    }

    /** Client: the same, as told by the server */
    public void sailed(Vec3 position, Quaternionf turn, float wheelAngle, int sails, float water, int[] ids,
                       Vec3[] cellsOf, byte[] rig) {
        rigging.read(new FriendlyByteBuf(Unpooled.wrappedBuffer(rig)));
        // Learned before the first hole reaches this side
        shape();
        flood = water;
        sailing = true;
        sailSetting = sails;
        Set<Integer> told = new HashSet<>();
        for (int i = 0; i < ids.length; i++) {
            told.add(ids[i]);
            Vec3 at = cellsOf[i];
            places.computeIfAbsent(ids[i], id -> new Place(at)).goal = at;
        }
        places.keySet().removeIf(id -> {
            if (told.contains(id)) return false;
            Entity gone = level().getEntity(id);
            if (gone != null) STRIDES.remove(gone);
            return true;
        });
        sailPosition = position;
        sailTurn.set(turn).normalize();
        sailWheel = wheelAngle;
    }

    /** Server: somebody at a helm or holding ropes pressed something */
    public static void steer(ServerPlayer player, StructurePayloads.Steer message) {
        if (!(player.level().getEntity(message.entity()) instanceof PrismStructure structure)) return;
        ControlInput keys = new ControlInput(Mth.clamp(message.turn(), -1, 1), Mth.clamp(message.sail(), -1, 1),
                Mth.clamp(message.lift(), -1, 1));
        ShipPhysics ship = structure.ship();
        if (ship != null && ship.pull(structure, player, keys, message.leave())) return;
        if (!player.getUUID().equals(structure.pilot)) return;
        if (message.leave()) structure.releaseControls();
        else if (structure.driver != null) structure.driver.input(structure, keys);
    }

    /** A kinetic gun was used: lets go of what the player holds, or grabs what they aim at */
    static void kinetic(ServerPlayer player) {
        if (!player.isCreative()) {
            player.displayClientMessage(Component.literal("The kinetic gun only works in creative"), true);
            return;
        }
        for (PrismStructure structure : in(player.level())) {
            if (player.getUUID().equals(structure.holder)) {
                structure.letGo(player);
                return;
            }
        }
        Vec3 eye = player.getEyePosition(), end = eye.add(player.getViewVector(1).scale(96));
        PrismStructure aimed = null;
        double best = Double.MAX_VALUE;
        for (PrismStructure structure : in(player.level())) {
            // What an ability raised goes back by itself
            if (!structure.isBody()) continue;
            StructureFrame frame = structure.frame();
            Vec3 from = frame.toCells(eye), to = frame.toCells(end);
            BlockHitResult hit = BlockGetter.traverseBlocks(from, to, structure, (s, pos) -> {
                BlockState state = s.cells.get(pos);
                if (state == null) return null;
                Vec3 corner = Vec3.atLowerCornerOf(pos);
                var found = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                        .clip(from.subtract(corner), to.subtract(corner), BlockPos.ZERO);
                return found == null ? null
                        : new BlockHitResult(found.getLocation(), found.getDirection(), pos.immutable(), false);
            }, s -> null);
            if (hit == null) continue;
            double distance = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getBlockPos())).distanceToSqr(from);
            if (distance < best) {
                best = distance;
                aimed = structure;
            }
        }
        if (aimed == null) return;
        // Holding what you stand on would carry you off with your own aim
        if (aimed.standing(player, aimed.frame())) {
            player.displayClientMessage(Component.literal("Step off it first"), true);
            return;
        }
        // Anchored ones are set loose as ships
        if (!aimed.sailing) aimed.setController(new ShipPhysics(aimed.heading()));
        aimed.holder = player.getUUID();
        aimed.holdDistance = eye.distanceTo(aimed.frame().toWorld(aimed.turningPoint()));
        PacketDistributor.sendToPlayer(player, new StructurePayloads.Kinetic(true));
    }

    /** Server: the gun lets go */
    private void letGo(ServerPlayer player) {
        holder = null;
        if (driver != null) driver.released(this);
        if (player != null) PacketDistributor.sendToPlayer(player, new StructurePayloads.Kinetic(false));
    }

    /** Follows the look of whoever holds it, turning upright, through anything */
    private void follow(ServerPlayer player) {
        if (driver != null) driver.held(this);
        StructureFrame now = frame();
        Vec3 goal = player.getEyePosition().add(player.getViewVector(1).scale(holdDistance)).subtract(now.pivot());
        Vec3 next = now.zero().lerp(goal, 0.35);
        Quaterniond upright = new Quaterniond().rotateY(-Math.toRadians(heading()));
        Quaterniond turn = new Quaterniond(now.turn()).slerp(upright, 0.15);
        sail(next.add(0.5, 0, 0.5), turn, wheel, sailSetting);
    }

    /** Server: the player scrolled while holding a structure */
    public static void reach(ServerPlayer player, int steps) {
        for (PrismStructure structure : in(player.level())) {
            if (player.getUUID().equals(structure.holder)) {
                structure.holdDistance = Mth.clamp(structure.holdDistance + steps * 2, 4, 128);
            }
        }
    }

    /** @return cells of the helms it has. None for what cannot be sailed */
    public List<BlockPos> helms() {
        if (!sailing && hold != Integer.MAX_VALUE / 2) return List.of();
        List<BlockPos> found = new ArrayList<>();
        cells.forEach((cell, state) -> {
            if (state.getBlock() instanceof HelmBlock) found.add(cell);
        });
        return found;
    }

    /** @return whether nobody is steering and a mob could */
    public boolean helmFree() {
        return !flying && pilot == null && holder == null
                && (driver == null || driver instanceof ShipPhysics ship && ship.free());
    }

    /** @return the ship driving it, or {@code null} if it is not a ship */
    private ShipPhysics ship() {
        return driver instanceof ShipPhysics ship ? ship : null;
    }

    /** @return where in the world to stand to use a helm */
    public Vec3 helmSpot(BlockPos cell) {
        Direction bow = cells.get(cell).getValue(HelmBlock.FACING);
        return frame().toWorld(Vec3.atBottomCenterOf(cell).add(-bow.getStepX(), 0, -bow.getStepZ()));
    }

    /** @return compass angle of the bow as set by a helm */
    public float bowYaw(BlockPos cell) {
        return Mth.wrapDegrees(heading() + cells.get(cell).getValue(HelmBlock.FACING).toYRot());
    }

    /** Keeps a mob that is working from being sent strolling */
    public void occupy(Mob mob) {
        busy.put(mob, tickCount);
    }

    /** @return where a member of the crew stands, in cells */
    public Vec3 post(Mob mob) {
        Vec3 at = posts.get(mob);
        // Knocked away from there, it starts over from where it is
        return at == null || toWorld(at).distanceToSqr(mob.position()) > 9 ? toCells(mob.position()) : at;
    }

    /** Server: stands a member of the crew at a place on board, to be called every tick while it works */
    public void post(Mob mob, Vec3 cells) {
        posts.put(mob, cells);
        occupy(mob);
        hold(mob, cells);
    }

    public void unpost(Mob mob) {
        posts.remove(mob);
    }

    private boolean posted(Entity entity) {
        return entity instanceof Mob mob && posts.containsKey(mob) && tickCount - busy.getOrDefault(mob, -100) < 5;
    }

    private void hold(Mob mob, Vec3 cells) {
        Vec3 world = toWorld(cells);
        mob.getNavigation().stop();
        mob.setPos(world.x, world.y, world.z);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.setOnGround(true);
        mob.fallDistance = 0;
    }

    /** Moves the crew along with the ship */
    private void holdCrew() {
        posts.forEach((mob, cells) -> {
            if (posted(mob) && mob.isAlive() && mob.level() == level()) hold(mob, cells);
        });
    }

    /**
     * Server: a mob takes a helm
     *
     * @return whether it has it now
     */
    public boolean crewTake(Mob mob, BlockPos cell) {
        if (!helms().contains(cell) || flying || pilot != null) return false;
        if (driver == null && orphan == null) setController(new ShipPhysics(heading()));
        ShipPhysics ship = ship();
        return ship != null && ship.take(mob, cell, cells.get(cell).getValue(HelmBlock.FACING));
    }

    public boolean crewedBy(Mob mob) {
        ShipPhysics ship = ship();
        return ship != null && ship.crew() == mob;
    }

    /** @return sails, anchors and wind of a ship */
    public Rigging rigging() {
        ShipPhysics ship = level().isClientSide ? null : ship();
        return ship == null ? rigging : ship.rig;
    }

    /** Server: a player used a mast or an anchor, which makes the structure a ship */
    private void work(ServerPlayer player, BlockPos cell, BlockState state) {
        if (flying) return;
        if (driver == null && orphan == null) setController(new ShipPhysics(heading()));
        ShipPhysics ship = ship();
        if (ship == null) return;
        if (state.getBlock() instanceof AnchorBlock) {
            player.displayClientMessage(Component.literal(ship.anchor(cell) ? "Anchor away" : "Weighing anchor"), true);
            return;
        }
        if (state.getBlock() instanceof BraceBlock) {
            if (Rigging.mastFor(cell, shape().masts.keySet()) == null) {
                player.displayClientMessage(Component.literal("No mast with a sail within reach of this brace"), true);
                return;
            }
            if (player.getUUID().equals(pilot)) releaseControls();
            ship.ropes(this, player, cell);
            return;
        }
        BlockPos foot = cell;
        while (cells.get(foot.below()) != null && cells.get(foot.below()).getBlock() instanceof MastBlock) {
            foot = foot.below();
        }
        // The ropes are tied low down, higher up there is only mast
        if (cell.getY() - foot.getY() > 2) return;
        if (!shape().masts.containsKey(foot)) {
            player.displayClientMessage(Component.literal("A mast needs three pieces to carry a sail"), true);
            return;
        }
        // Nobody has hands for the wheel and the ropes at once
        if (player.getUUID().equals(pilot)) releaseControls();
        ship.ropes(this, player, foot);
    }

    /** Server: keys of the mob at the helm, -1, 0 or 1 each */
    public void crewSteer(Mob mob, int turn, int sails) {
        ShipPhysics ship = ship();
        if (ship != null) ship.steer(mob, turn, sails);
    }

    /** @return server: the next job on the ropes, or {@code null} */
    public Rigging.Chore crewChore(Mob mob, int sails, boolean trim, Set<BlockPos> skip) {
        ShipPhysics ship = ship();
        return ship == null || ship.crew() != mob ? null : ship.chore(this, mob, sails, trim, skip);
    }

    /** Server: a tick of a mob working at a station. @return whether it is done */
    public boolean crewWork(Mob mob, Rigging.Chore chore, int sails) {
        ShipPhysics ship = ship();
        return ship == null || ship.crew() != mob || ship.work(this, chore, sails);
    }

    public void crewLeave(Mob mob) {
        ShipPhysics ship = ship();
        if (ship != null) ship.dismiss(mob);
    }

    /** @return server: turn of the wheel in degrees, positive to the right */
    public float wheelTurn() {
        ShipPhysics ship = ship();
        return ship == null ? 0 : ship.wheel();
    }

    /** @return server: sail setting, from -1 to 4 */
    public int sailSteps() {
        ShipPhysics ship = ship();
        return ship == null ? 0 : ship.sail();
    }

    /** @return server: blocks a tick a ship is making headway */
    public double speed() {
        ShipPhysics ship = ship();
        return ship == null ? 0 : ship.speed();
    }

    /** A player used a helm: takes the controls, or lets go of them */
    private void helm(ServerPlayer player, BlockPos cell) {
        if (flying) return;
        if (player.getUUID().equals(pilot)) {
            releaseControls();
            return;
        }
        if (driver == null && orphan == null) setController(new ShipPhysics(heading()));
        takeControls(player, cell);
    }

    /** Server: one tick of whatever moves it */
    private void drive() {
        Vec3 from = frame().toWorld(pivot());
        ServerPlayer holding = holder == null ? null : level().getServer().getPlayerList().getPlayer(holder);
        if (holding != null && holding.level() == level() && holding.isHolding(PrismBlockTypes.KINETIC_GUN.get())) {
            follow(holding);
        } else {
            if (holder != null) letGo(holding);
            ServerPlayer player = pilot();
            if (pilot != null && (player == null || !cells.containsKey(seat)
                    || player.position().distanceToSqr(center(seat)) > 25)) releaseControls();
            if (driver != null) driver.tick(this);
        }
        moved = frame().toWorld(pivot()).subtract(from);
    }

    // ---- PhysicsBody

    /** @return whether it is something that stays, not the passing effect of an ability */
    public boolean isBody() {
        return !flying && (sailing || hold == Integer.MAX_VALUE / 2);
    }

    @Override
    public Entity entity() {
        return this;
    }

    @Override
    public Map<BlockPos, BlockState> blocks() {
        return Collections.unmodifiableMap(cells);
    }

    @Override
    public Vec3 toWorld(Vec3 cell) {
        return frame().toWorld(cell);
    }

    @Override
    public Vec3 toCells(Vec3 world) {
        return frame().toCells(world);
    }

    @Override
    public Quaterniond rotation() {
        return new Quaterniond(orientation);
    }

    @Override
    public double mass() {
        return shape().mass;
    }

    @Override
    public Vec3 centerOfMass() {
        return toWorld(shape().weightCenter);
    }

    @Override
    public Vec3 velocity() {
        return moved;
    }

    @Override
    public List<Entity> passengers() {
        StructureFrame now = frame();
        List<Entity> found = new ArrayList<>(level().getEntities(this, getBoundingBox().inflate(1),
                e -> !(e instanceof PrismStructure) && !e.isSpectator()));
        found.removeIf(entity -> !aboard(entity, now));
        return found;
    }

    @Override
    public boolean tryMove(Vec3 offset) {
        StructureFrame now = frame();
        StructureFrame next = new StructureFrame(now.zero().add(offset), now.pivot(), now.turn());
        if (ShipPhysics.hits(level(), shape(), next) > ShipPhysics.hits(level(), shape(), now)) {
            collided(offset.length());
            return false;
        }
        place(offset, now.turn());
        return true;
    }

    @Override
    public boolean tryRotate(Quaterniond rotation) {
        StructureFrame now = frame();
        StructureFrame next = new StructureFrame(now.zero(), now.pivot(), new Quaterniond(rotation).normalize());
        if (ShipPhysics.hits(level(), shape(), next) > ShipPhysics.hits(level(), shape(), now)) return false;
        place(Vec3.ZERO, rotation);
        return true;
    }

    @Override
    public void place(Vec3 offset, Quaterniond rotation) {
        sail(position().add(offset), rotation, wheel, sailSetting);
    }

    @Override
    public VehicleController controller() {
        return driver;
    }

    @Override
    public void setController(VehicleController controller) {
        if (level().isClientSide || !isBody()) return;
        releaseControls();
        driver = controller;
        orphan = null;
        sailing = true;
    }

    @Override
    public ServerPlayer pilot() {
        if (pilot == null || level().isClientSide) return null;
        ServerPlayer player = level().getServer().getPlayerList().getPlayer(pilot);
        return player == null || player.level() != level() ? null : player;
    }

    @Override
    public boolean takeControls(ServerPlayer player, BlockPos cell) {
        if (driver == null || player.level() != level()) return false;
        releaseControls();
        pilot = player.getUUID();
        seat = cell.immutable();
        ShipPhysics ship = ship();
        if (ship != null) ship.letGo(pilot);
        PacketDistributor.sendToPlayer(player, new StructurePayloads.Helm(getId(), true, seat));
        driver.controlsTaken(this, player, seat);
        return true;
    }

    @Override
    public void releaseControls() {
        if (pilot == null) return;
        ServerPlayer player = level().getServer().getPlayerList().getPlayer(pilot);
        pilot = null;
        if (driver != null) driver.controlsReleased(this);
        if (player != null) PacketDistributor.sendToPlayer(player, new StructurePayloads.Helm(getId(), false, BlockPos.ZERO));
    }

    @Override
    public void disassemble() {
        if (!level().isClientSide) discard();
    }

    /** Server: tells listeners it ran into something */
    void collided(double speed) {
        NeoForge.EVENT_BUS.post(new PhysicsBodyEvent.Collided(this, speed));
    }

    private boolean aboard(Entity entity, StructureFrame now) {
        // What a server player reports as its own motion says nothing about whether it is on the floor
        return entity instanceof Player player
                ? StructureCollider.overlaps(this, now, entity.getBoundingBox().move(0, -0.15, 0))
                        || StructureMechanics.climbing(this, now, player)
                : posted(entity) || standing(entity, now);
    }

    private void tickShip() {
        lastOrientation.set(orientation);
        lastWheel = wheel;
        if (!level().isClientSide) {
            drive();
            holdCrew();
            tellShip();
        } else if (sailPosition != null) {
            // Easing towards the last word of the server hides uneven arrival of packets
            orientation.slerp(sailTurn, 0.5);
            wheel = Mth.lerp(0.5f, wheel, sailWheel);
            Vec3 next = position().lerp(sailPosition, 0.5);
            setPos(next.x, next.y, next.z);
        }
        StructureMechanics.holdSleepers(this, lastFrame(), frame());
        carry(getY() - yo);
    }

    /**
     * Where others stand is told in cells of the ship. World positions arrive late, and a ship would have left them
     * behind by then
     */
    private void tellShip() {
        StructureFrame now = frame();
        for (Entity entity : level().getEntities(this, getBoundingBox().inflate(1),
                e -> !(e instanceof PrismStructure) && !e.isSpectator() && !e.isPassenger())) {
            // Kept a little after leaving the floor, as when jumping
            if (aboard(entity, now) && aboardShip.put(entity, 15) == null) {
                NeoForge.EVENT_BUS.post(new PhysicsBodyEvent.Boarded(this, entity));
            }
        }
        List<Entity> gone = new ArrayList<>();
        aboardShip.entrySet().removeIf(entry -> {
            entry.setValue(entry.getValue() - 1);
            boolean over = entry.getValue() <= 0 || entry.getKey().isRemoved();
            if (over) gone.add(entry.getKey());
            return over;
        });
        // After the loop, a listener may move things around
        for (Entity entity : gone) NeoForge.EVENT_BUS.post(new PhysicsBodyEvent.Left(this, entity));
        int[] ids = new int[aboardShip.size()];
        Vec3[] spots = new Vec3[ids.length];
        int i = 0;
        for (Entity entity : aboardShip.keySet()) {
            if (i == ids.length) break;
            // Players place themselves
            if (entity instanceof Player) continue;
            ids[i] = entity.getId();
            spots[i++] = now.toCells(entity.position());
        }
        FriendlyByteBuf rig = new FriendlyByteBuf(Unpooled.buffer());
        rigging().write(rig);
        byte[] rigged = Arrays.copyOf(rig.array(), rig.writerIndex());
        PacketDistributor.sendToPlayersTrackingEntity(this, new StructurePayloads.Sail(getId(), position(),
                new Quaternionf(orientation), wheel, sailSetting, (float) flood, Arrays.copyOf(ids, i), Arrays.copyOf(spots, i),
                rigged));
    }

    /**
     * Client, at the end of the tick. Moving it here keeps the local player, who has just ticked, in step with the
     * deck: moved first, its edge would already be somewhere else when the player looked for it
     */
    public void lateTick() {
        if (flying) return;
        if (sailing) {
            tickShip();
            tickChains();
        } else if (turnAge < turnTicks || !lastOrientation.equals(orientation)) {
            advanceTurn();
            setPos(getX(), heightAt(age), getZ());
        }
    }

    private void tickChains() {
        rigging.ease();
        StructureFrame now = frame();
        rigging.anchors.forEach((cell, anchor) -> {
            BlockState state = cells.get(cell);
            if (state == null || !(state.getBlock() instanceof AnchorBlock)) return;
            Vec3 hawse = now.toWorld(AnchorBlock.hawse(cell, state));
            anchor.chain.tick(level(), hawse, anchor.at == null ? hawse : anchor.at, anchor.out);
        });
    }

    /** Client, at the end of the tick: puts everyone aboard exactly where they are on the ship */
    public void placeRiders() {
        if (!sailing) return;
        StructureFrame before = lastFrame(), now = frame();
        places.forEach((id, place) -> {
            Entity entity = level().getEntity(id);
            if (entity == null) return;
            Vec3 last = place.at;
            place.at = last.lerp(place.goal, 0.5);
            Vec3 from = before.toWorld(last), to = now.toWorld(place.at);
            entity.setPos(to.x, to.y, to.z);
            if (entity instanceof AbstractMinecart) alongRail(entity, place.at);
            entity.xo = entity.xOld = from.x;
            entity.yo = entity.yOld = from.y;
            entity.zo = entity.zOld = from.z;
            STRIDES.put(entity, (float) place.at.subtract(last).horizontalDistance());
        });
    }

    /** Client: a minecart is drawn pointing along its rail */
    private void alongRail(Entity cart, Vec3 cell) {
        Vec3 rail = StructureRails.direction(this, cell);
        if (rail == null) return;
        Vec3 seen = frame().turn(rail);
        float yaw = (float) Math.toDegrees(Math.atan2(seen.z, seen.x));
        cart.setYRot(yaw);
        cart.yRotO = yaw;
        cart.setXRot(0);
        cart.xRotO = 0;
    }

    /** @return how far an entity aboard a ship walked, or {@code null} if it is not on one */
    public static Float stride(Entity entity) {
        return entity.level().isClientSide ? STRIDES.get(entity) : null;
    }

    /**
     * Mobs find their way through the blocks of the world, and there are none here. This walks them around the deck
     * instead: after their target if it is aboard, or to somewhere they can reach in a straight line
     */
    private void wander() {
        StructureFrame frame = frame();
        for (Entity entity : level().getEntities(this, getBoundingBox().inflate(1),
                e -> e instanceof Mob mob && !mob.isNoAi() && !mob.isPassenger() && !mob.isLeashed())) {
            Mob mob = (Mob) entity;
            if (tickCount - busy.getOrDefault(mob, -100) < 5 || !standing(mob, frame)) continue;
            Vec3 at = frame.toCells(mob.position().add(0, 0.1, 0));
            LivingEntity prey = mob.getTarget();
            Vec3 goal = null;
            if (prey != null && standing(prey, frame)) {
                goal = frame.toCells(prey.position());
            } else {
                Errand errand = errands.get(mob);
                if (errand != null && (tickCount > errand.until() || errand.goal().subtract(at).horizontalDistance() < 0.4)) {
                    errands.remove(mob);
                } else if (errand != null) {
                    goal = errand.goal();
                } else if (random.nextInt(60) == 0) {
                    Vec3 there = stroll(at);
                    if (there != null) errands.put(mob, new Errand(there, tickCount + 100));
                }
            }
            if (goal == null) continue;
            Vec3 world = frame.toWorld(goal);
            mob.getMoveControl().setWantedPosition(world.x, world.y, world.z, prey != null ? 1.1 : 0.8);
        }
    }

    /** @return a place a few blocks away with floor all the way there, or {@code null} */
    private Vec3 stroll(Vec3 from) {
        BlockPos start = BlockPos.containing(from);
        BlockPos end = start.offset(random.nextInt(9) - 4, 0, random.nextInt(9) - 4);
        Vec3 goal = new Vec3(end.getX() + 0.5, from.y, end.getZ() + 0.5);
        Vec3 path = goal.subtract(from);
        int steps = Mth.ceil(path.horizontalDistance() * 2);
        for (int i = 1; i <= steps; i++) {
            BlockPos cell = BlockPos.containing(from.add(path.scale(i / (double) steps)));
            if (!open(cell) || !open(cell.above()) || open(cell.below())) return null;
        }
        return steps > 0 ? goal : null;
    }

    private boolean open(BlockPos cell) {
        BlockState state = cells.get(cell);
        return state == null || state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    /** @return sails set, from a little astern to 1 with all of them out */
    public float sails() {
        return sailSetting / (float) ShipPhysics.SAIL_STEPS;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        // Sails reach well past the hull
        AABB box = getBoundingBox().inflate(12);
        // An anchor can be left well behind
        for (Rigging.Anchor anchor : rigging.anchors.values()) {
            if (anchor.at != null) box = box.minmax(new AABB(anchor.at, anchor.at).inflate(2));
        }
        return box;
    }

    /** Server: turns smoothly to an orientation and tells the clients */
    void turnTo(Quaterniond to, int ticks) {
        turn(new Quaterniond(orientation), to, ticks);
        PacketDistributor.sendToPlayersTrackingEntity(this,
                new StructurePayloads.Turn(getId(), new Quaternionf(turnFrom), new Quaternionf(turnTo), ticks));
    }

    /** Starts a turn, on either side */
    public void turn(Quaterniond from, Quaterniond to, int ticks) {
        turnFrom.set(from).normalize();
        turnTo.set(to).normalize();
        turnTicks = Math.max(1, ticks);
        turnAge = 0;
    }

    private void advanceTurn() {
        lastOrientation.set(orientation);
        if (turnAge >= turnTicks) return;
        float t = ++turnAge / (float) turnTicks;
        turnFrom.slerp(turnTo, t * t * (3 - 2 * t), orientation);
    }

    @Override
    protected AABB makeBoundingBox() {
        if (!rotated()) return super.makeBoundingBox();
        StructureFrame frame = frame();
        AABB box = null;
        for (int i = 0; i < 8; i++) {
            Vec3 corner = frame.toWorld(new Vec3((i & 1) == 0 ? low.getX() : high.getX() + 1,
                    (i & 2) == 0 ? low.getY() : high.getY() + 1, (i & 4) == 0 ? low.getZ() : high.getZ() + 1));
            AABB point = new AABB(corner, corner);
            box = box == null ? point : box.minmax(point);
        }
        return box;
    }

    /** @return blocks by position relative to the structure */
    public Map<BlockPos, BlockState> cells() {
        return cells;
    }

    /**
     * @param cell position relative to the structure
     * @return corner of that block in the world, right now
     */
    public Vec3 corner(BlockPos cell) {
        return frame().toWorld(Vec3.atLowerCornerOf(cell));
    }

    /** @return middle of a block in the world, right now */
    public Vec3 center(BlockPos cell) {
        return frame().toWorld(Vec3.atCenterOf(cell));
    }

    /** @return whether a point of the world is inside the hull of a ship, where its water does not count */
    public static boolean dryAt(Level level, Vec3 point) {
        for (PrismStructure structure : in(level)) {
            if (!structure.sailing || !structure.getBoundingBox().contains(point)) continue;
            Vec3 at = structure.frame().toCells(point);
            if (at.y >= structure.flood && structure.shape().lid.contains(BlockPos.containing(at))) return true;
        }
        return false;
    }

    /**
     * The same for the eye of the camera, against the ship as it is drawn this frame. A little above and below count
     * too, as the view bobs and the near edge of the picture reaches further than the eye
     */
    public static boolean dryView(Level level, Vec3 eye, float partialTick) {
        for (PrismStructure structure : in(level)) {
            if (!structure.sailing || !structure.getBoundingBox().inflate(0.5).contains(eye)) continue;
            Vec3 drawn = structure.getPosition(partialTick);
            var frame = new StructureFrame(new Vec3(drawn.x - 0.5, drawn.y, drawn.z - 0.5), structure.frame().pivot(),
                    structure.orientation(partialTick));
            for (double off : new double[]{0, -0.2, 0.2}) {
                Vec3 at = frame.toCells(eye.add(0, off, 0));
                if (at.y >= structure.flood && structure.shape().lid.contains(BlockPos.containing(at))) return true;
            }
        }
        return false;
    }

    /** Heights of the decks already found this tick, by column */
    private static final Map<Level, Map<Long, Double>> ROOFS = new WeakHashMap<>();
    private static long roofsOf = Long.MIN_VALUE;

    /**
     * Where rain and snow stop over a column of the world, which knows nothing of the blocks of a ship
     *
     * @param ground first free height as the world has it
     * @return the same, or higher if a ship is in the way
     */
    public static int roof(Level level, int x, int z, int ground) {
        double deck = deck(level, x, z);
        return deck == -Double.MAX_VALUE ? ground : Math.max(ground, Mth.ceil(deck - 0.1));
    }

    /** @return height of the highest block of a ship over a column, {@code -Double.MAX_VALUE} if there is none */
    public static double deck(Level level, int x, int z) {
        List<PrismStructure> loaded = in(level);
        if (loaded.isEmpty()) return -Double.MAX_VALUE;
        if (roofsOf != level.getGameTime()) {
            ROOFS.clear();
            roofsOf = level.getGameTime();
        }
        Map<Long, Double> known = ROOFS.computeIfAbsent(level, key -> new HashMap<>());
        long column = (long) x << 32 | z & 0xffffffffL;
        Double found = known.get(column);
        if (found != null) return found;
        double deck = -Double.MAX_VALUE;
        for (PrismStructure structure : loaded) {
            if (!structure.isBody()) continue;
            AABB box = structure.getBoundingBox();
            if (x + 0.5 < box.minX || x + 0.5 > box.maxX || z + 0.5 < box.minZ || z + 0.5 > box.maxZ) continue;
            StructureFrame frame = structure.frame();
            search:
            for (double y = box.maxY; y > Math.max(box.minY, deck); y -= 0.5) {
                if (!structure.cells.containsKey(BlockPos.containing(frame.toCells(new Vec3(x + 0.5, y, z + 0.5))))) {
                    continue;
                }
                // Looked at closely only where there is a block: a trapdoor is thin enough to slip between two steps
                for (double fine = y + 0.5; fine > y - 0.5; fine -= 0.125) {
                    if (!structure.solidAt(frame.toCells(new Vec3(x + 0.5, fine, z + 0.5)))) continue;
                    double top = fine;
                    while (top < fine + 1.5 && structure.solidAt(frame.toCells(new Vec3(x + 0.5, top + 0.0625, z + 0.5)))) {
                        top += 0.0625;
                    }
                    deck = Math.max(deck, top + 0.0625);
                    break search;
                }
            }
        }
        known.put(column, deck);
        return deck;
    }

    private boolean solidAt(Vec3 point) {
        BlockPos cell = BlockPos.containing(point);
        BlockState state = cells.get(cell);
        if (state == null) return false;
        double x = point.x - cell.getX(), y = point.y - cell.getY(), z = point.z - cell.getZ();
        for (AABB box : state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs()) {
            if (box.contains(x, y, z)) return true;
        }
        return false;
    }

    /** @return whether the blocks of a structure stand between two points, which the world knows nothing about */
    public static boolean blocksView(Level level, Vec3 from, Vec3 to) {
        for (PrismStructure structure : in(level)) {
            if (!structure.isBody()) continue;
            AABB box = structure.getBoundingBox();
            if (!box.contains(from) && !box.contains(to) && box.clip(from, to).isEmpty()) continue;
            StructureFrame frame = structure.frame();
            Vec3 start = frame.toCells(from), way = frame.toCells(to).subtract(start);
            int steps = Mth.ceil(way.length() / 0.2);
            for (int i = 1; i < steps; i++) {
                if (structure.solidAt(start.add(way.scale(i / (double) steps)))) return true;
            }
        }
        return false;
    }

    /** @return whether an entity is standing or looking from inside the hull of a ship */
    public static boolean dry(Entity entity) {
        return dryAt(entity.level(), entity.position().add(0, 0.1, 0)) || dryAt(entity.level(), entity.getEyePosition());
    }

    /**
     * Collects the collision of the blocks inside a region
     *
     * @param region region being moved through
     * @param out list the shapes are added to
     */
    public void addShapes(AABB region, List<VoxelShape> out) {
        // Rotated ones are not upright boxes, StructureCollider takes care of them
        if (rotated()) return;
        double x = getX() - 0.5, y = getY(), z = getZ() - 0.5;
        if (region.maxX < x - reach || region.minX > x + reach + 1 || region.maxY < y || region.minY > y + tall + 0.5
                || region.maxZ < z - reach || region.minZ > z + reach + 1) return;
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        // Only the cells the region touches. One lower too, fences reach above their block
        for (int cx = Mth.floor(region.minX - x); cx <= Mth.floor(region.maxX - x); cx++) {
            for (int cy = Mth.floor(region.minY - y) - 1; cy <= Mth.floor(region.maxY - y); cy++) {
                for (int cz = Mth.floor(region.minZ - z); cz <= Mth.floor(region.maxZ - z); cz++) {
                    BlockState state = cells.get(cell.set(cx, cy, cz));
                    if (state == null) continue;
                    VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                    if (!shape.isEmpty()) out.add(shape.move(x + cx, y + cy, z + cz));
                }
            }
        }
    }

    /**
     * @param box region of the world
     * @return whether a block of the structure is inside it
     */
    public boolean collides(AABB box) {
        if (rotated()) return getBoundingBox().intersects(box) && StructureCollider.overlapsUnder(this, frame(), box);
        List<VoxelShape> shapes = new ArrayList<>();
        addShapes(box, shapes);
        VoxelShape region = Shapes.create(box);
        return shapes.stream().anyMatch(shape -> Shapes.joinIsNotEmpty(shape, region, BooleanOp.AND));
    }

    private double heightAt(int tick) {
        float t;
        if (tick < rise) t = tick / (float) rise;
        else if (tick < rise + hold) t = 1;
        else t = 1 - Math.min(1, (tick - rise - hold) / (float) rise);
        return baseY + lift * t * t * (3 - 2 * t);
    }

    @Override
    public void tick() {
        if (!level().isClientSide) {
            sync();
            if (cells.isEmpty() || plot < 0) {
                discard();
                return;
            }
        }
        xo = getX();
        yo = getY();
        zo = getZ();
        age++;
        if (!level().isClientSide && !flying) {
            grow();
            wander();
            if (!sailing) checkHull();
        }
        // On clients it moves after every entity has ticked, see lateTick
        if (level().isClientSide && (sailing || turnAge < turnTicks)) return;
        if (sailing) {
            tickShip();
            return;
        }
        if (flying) {
            if (!level().isClientSide) {
                flight.tick(this);
            } else if (netPosition != null) {
                Vec3 at = netPosition.add(netVelocity.scale(++netAge <= 4 ? netAge : 4));
                setPos(at.x, at.y, at.z);
            }
            return;
        }
        double before = getY();
        advanceTurn();
        setPos(getX(), heightAt(age), getZ());
        carry(getY() - before);
        if (!level().isClientSide && age >= rise * 2 + hold) discard();
    }

    /**
     * Keeps riders on top. Players are moved by their own client, which decides where they are
     */
    private void carry(double dy) {
        if (turned()) {
            carryTurned();
            return;
        }
        AABB around = new AABB(getX() - reach - 1, getY() - 1, getZ() - reach - 1,
                getX() + reach + 1, getY() + tall + 2, getZ() + reach + 1);
        List<VoxelShape> shapes = new ArrayList<>();
        for (Entity entity : level().getEntities(this, around, e -> !(e instanceof PrismStructure) && !e.isSpectator())) {
            if (posted(entity)) continue;
            AABB box = entity.getBoundingBox();
            // Highest block top under the feet, within a step above or what the floor just dropped below
            double feet = box.minY;
            double below = Math.max(0, -dy) + 0.05;
            AABB probe = new AABB(box.minX, feet - below, box.minZ, box.maxX, feet + STEP, box.maxZ);
            shapes.clear();
            addShapes(probe, shapes);
            double top = -Double.MAX_VALUE;
            for (VoxelShape shape : shapes) {
                double height = shape.max(net.minecraft.core.Direction.Axis.Y);
                if (height <= feet + STEP && height >= feet - below
                        && Shapes.joinIsNotEmpty(shape, Shapes.create(probe),
                        BooleanOp.AND)) top = Math.max(top, height);
            }
            if (top == -Double.MAX_VALUE) continue;
            if (!level().isClientSide && entity.onGround()) footsteps(entity);
            if (entity instanceof ServerPlayer player) {
                PrismBodies.keepGrounded(player);
                player.fallDistance = 0;
                continue;
            }
            // On clients everyone else is placed by seatOthers
            if (level().isClientSide && !(entity instanceof Player player && player.isLocalPlayer())) continue;
            Vec3 motion = entity.getDeltaMovement();
            // Someone jumping is left alone once above the floor
            if (top < feet && motion.y > 0) continue;
            entity.setPos(entity.getX(), top, entity.getZ());
            entity.setDeltaMovement(motion.x, Math.max(0, motion.y), motion.z);
            entity.setOnGround(true);
            entity.fallDistance = 0;
        }
    }

    /** Server: whoever stood on it a tick ago keeps their place on it and turns with it */
    private void carryTurned() {
        // The local player is carried after every entity has ticked, see carryLocal
        if (level().isClientSide) return;
        StructureFrame before = lastFrame(), now = frame();
        float yaw = yawBetween(before.turn(), now.turn());
        boolean moving = !now.turn().equals(before.turn(), 1.0E-9) || !now.zero().equals(before.zero());
        for (Entity entity : level().getEntities(this, getBoundingBox().inflate(2),
                e -> !(e instanceof PrismStructure) && !e.isSpectator() && !e.isPassenger()
                        && !(e instanceof LivingEntity living && living.isSleeping()))) {
            if (posted(entity) || !standing(entity, before)) continue;
            if (entity.onGround()) footsteps(entity);
            entity.fallDistance = 0;
            if (entity instanceof ServerPlayer player) {
                PrismBodies.keepGrounded(player);
                continue;
            }
            if (!moving) continue;
            move(entity, before, now);
            entity.setYRot(entity.getYRot() + yaw);
            entity.setYHeadRot(entity.getYHeadRot() + yaw);
            if (entity instanceof LivingEntity living) living.yBodyRot += yaw;
        }
    }

    private boolean standing(Entity entity, StructureFrame frame) {
        // Climbing one of its ladders goes with it too, though going up and off the floor
        if (entity instanceof LivingEntity living && StructureMechanics.climbing(this, frame, living)) return true;
        if (entity instanceof AbstractMinecart cart && StructureRails.onRail(this, frame, cart)) return true;
        return entity.getDeltaMovement().y <= 0.05
                && StructureCollider.overlaps(this, frame, entity.getBoundingBox().move(0, -0.15, 0));
    }

    private static void move(Entity entity, StructureFrame before, StructureFrame now) {
        Vec3 next = now.toWorld(before.toCells(entity.position()));
        entity.setPos(next.x, next.y, next.z);
    }

    /** @return degrees of compass turn between two orientations */
    public static float yawBetween(Quaterniond from, Quaterniond to) {
        Vector3d south = new Quaterniond(to).mul(new Quaterniond(from).conjugate()).transform(new Vector3d(0, 0, 1));
        return Math.hypot(south.x, south.z) < 0.5 ? 0 : (float) Math.toDegrees(Math.atan2(-south.x, south.z));
    }

    /**
     * Client only, at the end of the tick, when the position from before it is still known and drawing can go
     * smoothly from one to the other
     *
     * @param player the local player
     * @return whether the player goes with the structure
     */
    public boolean carryLocal(Player player) {
        if (flying || !turned() || player.isSpectator() || player.isPassenger() || player.isSleeping()) {
            aboard = 0;
            return false;
        }
        StructureFrame before = lastFrame(), now = frame();
        if (standing(player, before)) aboard = 15;
        else if (aboard > 0) aboard--;
        if (aboard == 0) return false;
        if (!now.turn().equals(before.turn(), 1.0E-9) || !now.zero().equals(before.zero())) move(player, before, now);
        return true;
    }

    /** The game makes no step events over air, which is what is under a rider as far as the world knows */
    private void footsteps(Entity entity) {
        Vec3 at = frame().toCells(entity.position());
        Vec3 before = riders.put(entity, at);
        if (before == null || !level().getBlockState(BlockPos.containing(entity.getX(), entity.getY() - 0.2, entity.getZ())).isAir()) {
            return;
        }
        double distance = walked.getOrDefault(entity, 0.0) + Math.min(1, at.subtract(before).horizontalDistance());
        if (distance >= 1.4) {
            distance = 0;
            level().gameEvent(entity, GameEvent.STEP, entity.position());
        }
        walked.put(entity, distance);
    }

    /**
     * Client only, after every entity has moved. Where others are comes from the server and arrives late, so while
     * the structure moves their height is not taken from there: each one keeps its place above the structure and
     * moves exactly with it
     */
    public void seatOthers() {
        // Turning ones are left to what the server says
        if (flying || turned()) {
            seats.clear();
            return;
        }
        // Kept for a moment after stopping, the late positions are still coming in
        if (Math.abs(getY() - yo) > 0.001) trailing = 12;
        else if (trailing > 0) trailing--;
        if (trailing == 0) {
            seats.clear();
            return;
        }
        AABB around = getBoundingBox().inflate(1, 3, 1);
        List<VoxelShape> shapes = new ArrayList<>();
        for (Entity entity : level().getEntities(this, around, e -> !(e instanceof PrismStructure) && !e.isSpectator()
                && !e.isPassenger() && !(e instanceof Player player && player.isLocalPlayer()))) {
            AABB box = entity.getBoundingBox();
            double feet = box.minY;
            // Where it stood above the structure last tick, or what the server says when it is new here
            Double seat = seats.get(entity);
            double expected = seat == null ? feet : getY() + seat;
            double range = seat == null ? 3 : 1.1;
            AABB probe = new AABB(box.minX, expected - range, box.minZ, box.maxX, expected + range, box.maxZ);
            shapes.clear();
            addShapes(probe, shapes);
            double best = Double.NaN;
            for (VoxelShape shape : shapes) {
                double top = shape.max(net.minecraft.core.Direction.Axis.Y);
                if (top < probe.minY || top > probe.maxY || !Shapes.joinIsNotEmpty(shape, Shapes.create(probe),
                        BooleanOp.AND)) continue;
                // Only a surface it fits on, the layers inside the ground have tops too
                if (collides(box.move(0, top - feet, 0).deflate(0.01))) continue;
                if (Double.isNaN(best) || Math.abs(top - expected) < Math.abs(best - expected)) best = top;
            }
            if (Double.isNaN(best)) {
                seats.remove(entity);
                continue;
            }
            double above = best - getY();
            seats.put(entity, above);
            entity.setPos(entity.getX(), best, entity.getZ());
            // Drawn in step with the structure between ticks too
            entity.yo = entity.yOld = seat == null ? best : yo + above;
        }
    }

    /** A spawn egg used on the structure. The mob lives in the world, standing on it */
    private static void hatch(ServerPlayer player, PrismStructure structure, ItemStack stack, SpawnEggItem egg,
                              StructurePayloads.Use message) {
        BlockPos cell = message.cell();
        Direction face = message.face();
        // In the middle of the block like in the world: on top of what was clicked, or beside it
        Vec3 spot = Vec3.atLowerCornerOf(cell);
        Vec3 at = structure.frame().toWorld(face == Direction.UP ? spot.add(0.5, message.point().y, 0.5)
                : spot.add(0.5 + face.getStepX(), face == Direction.DOWN ? -2 : 0, 0.5 + face.getStepZ()));
        ServerLevel world = player.serverLevel();
        Entity mob = prepare(egg.getType(stack), world, stack, player, at);
        if (mob == null) return;
        world.addFreshEntityWithPassengers(mob);
        if (!player.isCreative()) stack.shrink(1);
    }

    /** Creates the mob already in its place, so clients never see it anywhere else */
    private static <T extends Entity> T prepare(EntityType<T> type, ServerLevel world, ItemStack stack,
                                                ServerPlayer player, Vec3 at) {
        return type.create(world, EntityType.<T>createDefaultStackConfig(world, stack, player)
                        .andThen(mob -> mob.moveTo(at.x, at.y + 0.01, at.z, mob.getYRot(), mob.getXRot())),
                BlockPos.containing(at), MobSpawnType.SPAWN_EGG, false, false);
    }

    /** @return the structure, if the player may act on that block of it */
    private static PrismStructure aimed(ServerPlayer player, int entity, BlockPos cell) {
        if (!(player.level().getEntity(entity) instanceof PrismStructure structure)
                || !structure.cells.containsKey(cell) || structure.plot < 0 || player.isSpectator()) return null;
        Vec3 center = structure.center(cell);
        double range = player.blockInteractionRange() + 2;
        if (player.getEyePosition().distanceToSqr(center) > range * range
                || !player.level().mayInteract(player, BlockPos.containing(center))) return null;
        return structure;
    }

    /**
     * A player dressed a mast from the menu of the core, or asked there for the structure to be taken apart
     *
     * @param player who chose
     * @param message what was chosen
     */
    public static void dress(ServerPlayer player, StructurePayloads.Dress message) {
        PrismStructure structure = aimed(player, message.entity(), message.core());
        if (structure == null || !player.mayBuild()
                || !(structure.cells.get(message.core()).getBlock() instanceof AssemblyCoreBlock)) return;
        if (message.look() == null) {
            structure.discard();
            return;
        }
        ServerLevel storage = PrismPlots.storage(player.server);
        BlockPos kept = PrismPlots.anchor(structure.plot).offset(message.mast());
        if (structure.cells.containsKey(message.mast())
                && storage.getBlockEntity(kept) instanceof MastEntity mast) {
            mast.dress(SailLook.load(message.look()));
            structure.mark(message.mast());
            structure.sync();
        }
    }

    /**
     * A player finished mining one of the blocks
     *
     * @param player who mined it
     * @param message which block of which structure
     */
    public static void mine(ServerPlayer player, StructurePayloads.Mine message) {
        PrismStructure structure = aimed(player, message.entity(), message.cell());
        if (structure == null || !player.mayBuild()) return;
        ServerLevel storage = PrismPlots.storage(player.server);
        BlockPos kept = PrismPlots.anchor(structure.plot).offset(message.cell());
        BlockState state = storage.getBlockState(kept);
        if (state.isAir()) return;
        Level level = player.level();
        BlockPos seen = BlockPos.containing(structure.center(message.cell()));
        if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, seen, state, player)).isCanceled()) return;
        boolean drops = !player.isCreative() && player.hasCorrectToolForDrops(state)
                && (structure.flight == null || !structure.flight.conjured());
        BlockEntity entity = storage.getBlockEntity(kept);
        level.levelEvent(2001, seen, Block.getId(state));
        // The other half of a door or bed goes too, and containers spill what they hold
        state.getBlock().playerWillDestroy(storage, kept, state, player);
        storage.removeBlock(kept, false);
        if (drops) {
            ItemStack tool = player.getMainHandItem();
            Block.dropResources(state, level, seen, entity, player, tool);
            tool.mineBlock(level, state, seen, player);
        }
        structure.sync();
    }

    /**
     * A player used a block of a structure. The game does the rest where the block really is
     *
     * @param player who used it
     * @param message which block, face and point
     */
    public static void use(ServerPlayer player, StructurePayloads.Use message) {
        PrismStructure structure = aimed(player, message.entity(), message.cell());
        if (structure == null || structure.flight != null && structure.flight.conjured()) return;
        ServerLevel storage = PrismPlots.storage(player.server);
        BlockPos kept = PrismPlots.anchor(structure.plot).offset(message.cell());
        BlockState clicked = storage.getBlockState(kept);
        if (NeoForge.EVENT_BUS.post(new PhysicsBodyEvent.Use(structure, player, message.cell())).isCanceled()) return;
        if (clicked.getBlock() instanceof HelmBlock && !player.isSecondaryUseActive()) {
            structure.helm(player, message.cell());
            return;
        }
        // The core of an assembled structure opens its menu
        if (clicked.getBlock() instanceof AssemblyCoreBlock && !player.isSecondaryUseActive()) {
            PacketDistributor.sendToPlayer(player, new StructurePayloads.CoreMenu(structure.getId(), message.cell()));
            return;
        }
        // Holding a mast, a click on a mast is for building it higher
        boolean building = clicked.getBlock() instanceof MastBlock
                && player.getMainHandItem().is(PrismBlockTypes.MAST_ITEM.get());
        if ((clicked.getBlock() instanceof MastBlock || clicked.getBlock() instanceof AnchorBlock
                || clicked.getBlock() instanceof BraceBlock) && !building
                && !player.isSecondaryUseActive() && structure.isBody()) {
            structure.work(player, message.cell(), clicked);
            return;
        }
        if (clicked.getBlock() instanceof BedBlock && !player.isSecondaryUseActive()) {
            StructureMechanics.lieDown(player, structure, message.cell(), clicked);
            return;
        }
        var hit = new BlockHitResult(Vec3.atLowerCornerOf(kept).add(message.point()), message.face(), kept, false);
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            // On a spawner the egg changes what it spawns, which the block handles
            if (stack.getItem() instanceof SpawnEggItem egg
                    && !(storage.getBlockEntity(kept) instanceof Spawner)) {
                hatch(player, structure, stack, egg, message);
                break;
            }
            // These would leave an entity in storage and the item would be lost
            if (stack.getItem() instanceof HangingEntityItem || stack.getItem() instanceof ArmorStandItem
                    || stack.getItem() instanceof BoatItem) continue;
            // Stairs and the like face by where the player looks, which is measured against the structure
            float yaw = player.getYRot();
            player.setYRot(yaw - structure.heading());
            boolean used;
            try {
                used = useOn(player, storage, stack, hand, hit);
            } finally {
                player.setYRot(yaw);
            }
            if (used) break;
        }
        structure.mark(message.cell());
        structure.sync();
    }

    /**
     * Right click on a block of storage. The game's own method for it can't be used: it builds the item's context
     * with the level of the player, which would place blocks in their world at the coordinates of storage
     *
     * @return whether the click was used up
     */
    private static boolean useOn(ServerPlayer player, ServerLevel storage, ItemStack stack, InteractionHand hand,
                                 BlockHitResult hit) {
        BlockState state = storage.getBlockState(hit.getBlockPos());
        boolean building = player.isSecondaryUseActive()
                && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty());
        if (!building) {
            ItemInteractionResult result = state.useItemOn(stack, storage, player, hand, hit);
            if (result.consumesAction()) return true;
            if (result == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION && hand == InteractionHand.MAIN_HAND
                    && state.useWithoutItem(storage, player, hit).consumesAction()) return true;
        }
        if (stack.isEmpty() || player.getCooldowns().isOnCooldown(stack.getItem())) return false;
        int count = stack.getCount();
        InteractionResult result = stack.useOn(new UseOnContext(storage, player, hand, stack, hit) {});
        if (player.isCreative()) stack.setCount(count);
        return result.consumesAction() || result == InteractionResult.FAIL;
    }

    /** Puts the blocks back. A block whose place was taken meanwhile is dropped, so nothing is lost */
    void restore() {
        if (restored || plot < 0) return;
        sync();
        if (isBody()) NeoForge.EVENT_BUS.post(new PhysicsBodyEvent.Disassembled(this));
        releaseControls();
        restored = true;
        ServerLevel world = (ServerLevel) level();
        ServerLevel storage = PrismPlots.storage(world.getServer());
        BlockPos anchor = PrismPlots.anchor(plot);
        if (flight != null && flight.conjured()) {
            vanish(storage, anchor);
            return;
        }
        // A lift comes back home, what flew stays where it ended up
        // Blocks only fit the grid upright and facing one of four ways, so it snaps to the closest
        Rotation facing = Rotation.values()[Math.floorMod(Math.round(heading() / 90), 4)];
        BlockPos origin;
        if (flying) {
            origin = freeSpot();
        } else {
            // The point it turns around stays where it is
            Vec3 half = new Vec3(0.5, 0.5, 0.5);
            Vec3 arm = half.subtract(pivot());
            Vec3 turnedArm = switch (facing) {
                case NONE -> arm;
                case CLOCKWISE_90 -> new Vec3(-arm.z, arm.y, arm.x);
                case CLOCKWISE_180 -> new Vec3(-arm.x, arm.y, -arm.z);
                case COUNTERCLOCKWISE_90 -> new Vec3(arm.z, arm.y, -arm.x);
            };
            Vec3 middle = new Vec3(getX() - 0.5, baseY, getZ() - 0.5).add(pivot());
            // A ship is wherever it has sailed to, not where it was built
            if (sailing) middle = new Vec3(getX() - 0.5, Math.round(getY()), getZ() - 0.5).add(pivot());
            origin = BlockPos.containing(middle.add(turnedArm));
        }
        Map<BlockPos, BlockPos> moves = new LinkedHashMap<>();
        cells.keySet().forEach(cell -> moves.put(anchor.offset(cell), origin.offset(cell.rotate(facing))));
        List<PrismPlots.Refused> refused = new ArrayList<>();
        PrismPlots.move(storage, world, moves, refused, facing);
        refused.forEach(block -> drop(world, block));
        if (sailing) {
            drained.clear();
            // A flooded hull keeps its water
            if (flood < 0) drained.addAll(shape().interior);
        }
        for (BlockPos inside : drained) {
            BlockPos at = origin.offset(inside.rotate(facing));
            if (world.getBlockState(at).is(Blocks.WATER)) {
                world.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        for (BlockPos pos : moves.values()) {
            if (world.getBlockEntity(pos) instanceof AssemblyCoreEntity core) core.turn(facing);
        }
        // Fences and stairs connect to what is around, and what lost its support falls off
        for (BlockPos pos : moves.values()) {
            BlockState state = world.getBlockState(pos);
            BlockState shaped = Block.updateFromNeighbourShapes(state, world, pos);
            if (shaped.isAir() && !state.isAir()) world.destroyBlock(pos, true);
            else if (shaped != state) world.setBlock(pos, shaped, Block.UPDATE_ALL);
            world.updateNeighborsAt(pos, shaped.getBlock());
        }
        // Chests still open show it again, their block entity is new on the clients
        lids.forEach((cell, open) -> {
            BlockPos at = origin.offset(cell.rotate(facing));
            if (open > 0) world.blockEvent(at, world.getBlockState(at).getBlock(), 1, open);
        });
        free(storage);
        // Whoever was under it ends on top instead of inside the ground
        double bottom = origin.getY();
        AABB space = new AABB(getX() - reach - 0.5, bottom, getZ() - reach - 0.5,
                getX() + reach + 0.5, bottom + tall, getZ() + reach + 0.5);
        for (Entity entity : world.getEntities(this, space, e -> !(e instanceof PrismStructure))) {
            double y = entity.getY();
            while (y < bottom + tall && !world.noCollision(entity, entity.getBoundingBox().move(0, y - entity.getY(), 0))) {
                y += 0.5;
            }
            if (y > entity.getY()) entity.teleportTo(entity.getX(), y, entity.getZ());
        }
        cells.clear();
    }

    private void free(ServerLevel storage) {
        PrismPlots.deactivate(plot, this);
        unforceChunks();
        PrismPlots.release(storage, plot);
    }

    /** What was made out of nothing goes back to nothing, so it cannot be farmed */
    private void vanish(ServerLevel storage, BlockPos anchor) {
        cells.keySet().forEach(cell -> storage.setBlock(anchor.offset(cell), Blocks.AIR.defaultBlockState(),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        free(storage);
        cells.clear();
    }

    /** Nearest place at or a bit above where it is that takes most of the blocks */
    private BlockPos freeSpot() {
        BlockPos at = BlockPos.containing(getX(), getY() + 0.5, getZ());
        BlockPos best = at;
        long fewest = Long.MAX_VALUE;
        for (int up = 0; up <= 3; up++) {
            BlockPos here = at.above(up);
            long taken = cells.keySet().stream()
                    .filter(cell -> !level().getBlockState(here.offset(cell)).canBeReplaced()).count();
            if (taken < fewest) {
                fewest = taken;
                best = here;
            }
            if (fewest == 0) break;
        }
        return best;
    }

    private static void drop(ServerLevel world, PrismPlots.Refused block) {
        BlockState state = block.state();
        // The second half of a door or bed would give a second item
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) return;
        if (state.hasProperty(BlockStateProperties.BED_PART)
                && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) return;
        ItemStack stack = new ItemStack(state.getBlock());
        if (block.entity() instanceof ShulkerBoxBlockEntity) {
            stack.applyComponents(block.entity().collectComponents());
        } else if (block.entity() instanceof Container container) {
            Containers.dropContents(world, block.pos(), container);
        }
        Block.popResource(world, block.pos(), stack);
    }

    @Override
    public void remove(RemovalReason reason) {
        // Killed or finished, but not merely unloaded: an unloaded structure is saved and carries on later
        if (!level().isClientSide && reason.shouldDestroy()) restore();
        super.remove(reason);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        // The super constructor asks before the fields are set
        return EntityDimensions.fixed(Math.max(1, reach * 2 + 1), Math.max(1, tall));
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        // The client computes the same movement, server positions would only add jitter
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(cells.size());
        cells.forEach((cell, state) -> {
            buf.writeBlockPos(cell);
            buf.writeVarInt(Block.getId(state));
            buf.writeNbt(data.get(cell));
        });
        buf.writeVarInt(Math.max(0, plot));
        buf.writeBoolean(flying);
        buf.writeVarInt(lids.size());
        lids.forEach((cell, open) -> {
            buf.writeBlockPos(cell);
            buf.writeVarInt(open);
        });
        buf.writeDouble(baseY);
        buf.writeFloat(lift);
        buf.writeVarInt(rise);
        buf.writeVarInt(hold);
        buf.writeVarInt(age);
        buf.writeVec3(pivot());
        for (Quaterniond q : new Quaterniond[]{orientation, turnFrom, turnTo}) {
            buf.writeQuaternion(new Quaternionf(q));
        }
        buf.writeVarInt(turnTicks);
        buf.writeVarInt(turnAge);
        buf.writeBoolean(sailing);
        buf.writeFloat(wheel);
        buf.writeVarInt(sailSetting + 1);
        buf.writeFloat((float) flood);
        buf.writeLongArray(hull.room.stream().mapToLong(BlockPos::asLong).toArray());
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        cells.clear();
        for (int i = buf.readVarInt(); i > 0; i--) {
            BlockPos cell = buf.readBlockPos();
            cells.put(cell, Block.stateById(buf.readVarInt()));
            CompoundTag tag = buf.readNbt();
            if (tag != null) data.put(cell, tag);
        }
        plot = buf.readVarInt();
        flying = buf.readBoolean();
        for (int i = buf.readVarInt(); i > 0; i--) lids.put(buf.readBlockPos(), buf.readVarInt());
        baseY = buf.readDouble();
        lift = buf.readFloat();
        rise = buf.readVarInt();
        hold = buf.readVarInt();
        age = buf.readVarInt();
        pivot = buf.readVec3();
        for (Quaterniond q : new Quaterniond[]{orientation, turnFrom, turnTo}) {
            q.set(buf.readQuaternion()).normalize();
        }
        lastOrientation.set(orientation);
        turnTicks = buf.readVarInt();
        turnAge = buf.readVarInt();
        sailing = buf.readBoolean();
        wheel = lastWheel = sailWheel = buf.readFloat();
        sailSetting = buf.readVarInt() - 1;
        flood = buf.readFloat();
        for (long cell : buf.readLongArray()) hull.room.add(BlockPos.of(cell));
        sailTurn.set(orientation);
        // A flying one is already where the spawn packet put it
        if (!flying && !sailing) setPos(getX(), heightAt(age), getZ());
        measure();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        ListTag list = new ListTag();
        cells.forEach((cell, state) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Pos", cell.asLong());
            entry.put("State", NbtUtils.writeBlockState(state));
            list.add(entry);
        });
        tag.put("Cells", list);
        tag.putInt("Plot", plot);
        tag.putLongArray("Drained", drained.stream().mapToLong(BlockPos::asLong).toArray());
        if (flight != null) tag.put("Flight", flight.save());
        tag.putBoolean("Loose", sailing);
        if (orphan != null) {
            tag.put("Controller", orphan);
        } else if (driver != null) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Id", driver.id().toString());
            entry.put("Data", driver.save());
            tag.put("Controller", entry);
        }
        tag.putLongArray("Room", hull.room.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putLongArray("Walls", hull.walls.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putDouble("BaseY", baseY);
        tag.putFloat("Lift", lift);
        tag.putInt("Rise", rise);
        tag.putInt("Hold", hold);
        tag.putInt("Age", age);
        tag.putDouble("PivotX", pivot().x);
        tag.putDouble("PivotY", pivot().y);
        tag.putDouble("PivotZ", pivot().z);
        tag.put("Orientation", write(orientation));
        tag.put("TurnFrom", write(turnFrom));
        tag.put("TurnTo", write(turnTo));
        tag.putInt("TurnTicks", turnTicks);
        tag.putInt("TurnAge", turnAge);
    }

    private static ListTag write(Quaterniond q) {
        ListTag list = new ListTag();
        for (double value : new double[]{q.x, q.y, q.z, q.w}) list.add(DoubleTag.valueOf(value));
        return list;
    }

    private static void read(CompoundTag tag, String name, Quaterniond into) {
        ListTag list = tag.getList(name, Tag.TAG_DOUBLE);
        if (list.size() == 4) into.set(list.getDouble(0), list.getDouble(1), list.getDouble(2), list.getDouble(3));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        var blocks = level().holderLookup(Registries.BLOCK);
        cells.clear();
        for (Tag element : tag.getList("Cells", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            cells.put(BlockPos.of(entry.getLong("Pos")),
                    NbtUtils.readBlockState(blocks, entry.getCompound("State")));
        }
        plot = tag.contains("Plot") ? tag.getInt("Plot") : -1;
        if (tag.contains("Flight")) setFlight(StructureFlight.load(tag.getCompound("Flight")));
        for (long inside : tag.getLongArray("Drained")) drained.add(BlockPos.of(inside));
        baseY = tag.getDouble("BaseY");
        lift = Mth.clamp(tag.getFloat("Lift"), 0, 200);
        rise = Math.max(1, tag.getInt("Rise"));
        hold = tag.getInt("Hold");
        age = tag.getInt("Age");
        read(tag, "Orientation", orientation);
        for (long cell : tag.getLongArray("Room")) hull.room.add(BlockPos.of(cell));
        for (long cell : tag.getLongArray("Walls")) hull.walls.add(BlockPos.of(cell));
        sailing = tag.getBoolean("Loose") || tag.contains("Ship") || tag.contains("Controller");
        if (tag.contains("Ship")) {
            // Saved before ships were controllers
            driver = new ShipPhysics();
            driver.load(tag.getCompound("Ship"));
        } else if (tag.contains("Controller")) {
            CompoundTag entry = tag.getCompound("Controller");
            ResourceLocation id = ResourceLocation.parse(entry.getString("Id"));
            driver = id.equals(ShipPhysics.ID) ? new ShipPhysics() : PrismPhysics.createController(id);
            if (driver == null) orphan = entry;
            else driver.load(entry.getCompound("Data"));
        }
        if (driver instanceof ShipPhysics ship) {
            wheel = lastWheel = ship.wheel();
            sailSetting = ship.sail();
        }
        lastOrientation.set(orientation);
        read(tag, "TurnFrom", turnFrom);
        read(tag, "TurnTo", turnTo);
        turnTicks = tag.getInt("TurnTicks");
        turnAge = tag.getInt("TurnAge");
        measure();
        pivot = tag.contains("PivotX")
                ? new Vec3(tag.getDouble("PivotX"), tag.getDouble("PivotY"), tag.getDouble("PivotZ")) : middle();
        // The box depends on the orientation
        setPos(getX(), getY(), getZ());
    }
}
