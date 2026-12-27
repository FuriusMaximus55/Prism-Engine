package com.furiusmax.prismengine;

import com.furiusmax.prismengine.client.RemoteFiles;
import com.furiusmax.prismengine.client.ClientActions;
import com.furiusmax.prismengine.client.anim.PlayerAnimations;
import com.furiusmax.prismengine.client.PrismShots;
import com.furiusmax.prismengine.client.RemotePrisms;
import com.furiusmax.prismengine.network.PrismPayloads;
import com.furiusmax.prismengine.server.PrismServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Entry point shared by clients and dedicated servers
 */
@Mod(PrismEngine.ID)
public class PrismCommon {
    public PrismCommon(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            // Optional, so clients and servers without the mod can still connect
            var registrar = e.registrar("9").optional();
            // Client classes are only touched inside the lambdas, which never run on a dedicated server
            registrar.playToClient(PrismPayloads.Add.TYPE, PrismPayloads.Add.CODEC,
                    (payload, context) -> RemotePrisms.add(payload));
            registrar.playToClient(PrismPayloads.Remove.TYPE, PrismPayloads.Remove.CODEC,
                    (payload, context) -> RemotePrisms.remove(payload.id()));
            registrar.playToClient(PrismPayloads.Reset.TYPE, PrismPayloads.Reset.CODEC,
                    (payload, context) -> RemotePrisms.reset());
            registrar.playToClient(PrismPayloads.FileData.TYPE, PrismPayloads.FileData.CODEC,
                    (payload, context) -> RemoteFiles.receive(payload));
            registrar.playToClient(PrismPayloads.FileRemove.TYPE, PrismPayloads.FileRemove.CODEC,
                    (payload, context) -> RemoteFiles.remove(payload.path()));
            registrar.playToClient(PrismPayloads.FilesClear.TYPE, PrismPayloads.FilesClear.CODEC,
                    (payload, context) -> RemoteFiles.clear());
            registrar.playToClient(PrismPayloads.Shot.TYPE, PrismPayloads.Shot.CODEC,
                    (payload, context) -> PrismShots.add(payload));
            registrar.playToClient(PrismPayloads.ShotMove.TYPE, PrismPayloads.ShotMove.CODEC,
                    (payload, context) -> PrismShots.move(payload));
            registrar.playToClient(PrismPayloads.ShotEnd.TYPE, PrismPayloads.ShotEnd.CODEC,
                    (payload, context) -> PrismShots.end(payload));
            registrar.playToClient(PrismPayloads.Action.TYPE, PrismPayloads.Action.CODEC,
                    (payload, context) -> ClientActions.run(payload));
            registrar.playToClient(PrismPayloads.Anim.TYPE, PrismPayloads.Anim.CODEC,
                    (payload, context) -> PlayerAnimations.receive(payload));
            registrar.playToServer(PrismPayloads.CastIgni.TYPE, PrismPayloads.CastIgni.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) PrismServer.castIgni(player, payload);
            });
            registrar.playToServer(PrismPayloads.ChargeExample.TYPE, PrismPayloads.ChargeExample.CODEC,
                    (payload, context) -> {
                        if (context.player() instanceof ServerPlayer player) {
                            PrismServer.chargeExample(player, payload.start());
                        }
                    });
        });
        PrismServer.register();
    }
}
