package com.furiusmax.prismengine.api.physics;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/**
 * Server events of physics bodies, posted on the NeoForge event bus
 */
public abstract class PhysicsBodyEvent extends Event {
    private final PhysicsBody body;

    protected PhysicsBodyEvent(PhysicsBody body) {
        this.body = body;
    }

    /** @return the body it is about */
    public PhysicsBody body() {
        return body;
    }

    /** Blocks are about to become a body. Cancel to keep them in the world */
    public static final class Assembling extends Event implements ICancellableEvent {
        private final ServerLevel level;
        private final Set<BlockPos> blocks;

        public Assembling(ServerLevel level, Set<BlockPos> blocks) {
            this.level = level;
            this.blocks = blocks;
        }

        public ServerLevel level() {
            return level;
        }

        /** @return read only view of the blocks about to leave the world */
        public Set<BlockPos> blocks() {
            return blocks;
        }
    }

    /** A body was assembled. The place to give it a controller */
    public static final class Assembled extends PhysicsBodyEvent {
        public Assembled(PhysicsBody body) {
            super(body);
        }
    }

    /** A body is about to turn back into blocks */
    public static final class Disassembled extends PhysicsBodyEvent {
        public Disassembled(PhysicsBody body) {
            super(body);
        }
    }

    /** A player is using one of its blocks. Cancel to do something else with the click */
    public static final class Use extends PhysicsBodyEvent implements ICancellableEvent {
        private final ServerPlayer player;
        private final BlockPos cell;

        public Use(PhysicsBody body, ServerPlayer player, BlockPos cell) {
            super(body);
            this.player = player;
            this.cell = cell;
        }

        public ServerPlayer player() {
            return player;
        }

        public BlockPos cell() {
            return cell;
        }
    }

    /** It ran into the terrain */
    public static final class Collided extends PhysicsBodyEvent {
        private final double speed;

        public Collided(PhysicsBody body, double speed) {
            super(body);
            this.speed = speed;
        }

        /** @return blocks a tick it was going at */
        public double speed() {
            return speed;
        }
    }

    /** Someone got on a body that has a controller. Also posted again after a world reload */
    public static final class Boarded extends PhysicsBodyEvent {
        private final Entity passenger;

        public Boarded(PhysicsBody body, Entity passenger) {
            super(body);
            this.passenger = passenger;
        }

        public Entity passenger() {
            return passenger;
        }
    }

    /** Someone has been off a body that has a controller for most of a second */
    public static final class Left extends PhysicsBodyEvent {
        private final Entity passenger;

        public Left(PhysicsBody body, Entity passenger) {
            super(body);
            this.passenger = passenger;
        }

        public Entity passenger() {
            return passenger;
        }
    }
}
