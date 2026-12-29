package com.furiusmax.prismengine.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets riders of a platform stay in the air without the flying kick
 */
@Mixin(ServerGamePacketListenerImpl.class)
public interface ConnectionFlightAccessor {
    @Accessor("aboveGroundTickCount")
    void prismengine$setAboveGroundTicks(int ticks);
}
