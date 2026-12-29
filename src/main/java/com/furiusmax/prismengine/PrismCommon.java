package com.furiusmax.prismengine;

import com.furiusmax.prismengine.client.RemoteFiles;
import com.furiusmax.prismengine.client.ClientActions;
import com.furiusmax.prismengine.client.anim.PlayerAnimations;
import com.furiusmax.prismengine.client.PrismShots;
import com.furiusmax.prismengine.client.RemotePrisms;
import com.furiusmax.prismengine.network.PrismPayloads;
import com.furiusmax.prismengine.client.physics.ClientHelm;
import com.furiusmax.prismengine.client.physics.StructureMining;
import com.furiusmax.prismengine.physics.PrismBodies;
import com.furiusmax.prismengine.ai.PrismAI;
import com.furiusmax.prismengine.physics.PrismBlockTypes;
import com.furiusmax.prismengine.physics.PrismStructure;
import com.furiusmax.prismengine.physics.StructurePayloads;
import com.furiusmax.prismengine.server.PrismServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Entry point shared by clients and dedicated servers
 */
@Mod(PrismEngine.ID)
public class PrismCommon {
    public PrismCommon(IEventBus modBus, ModContainer container) {
        // Here and not in the client, a dedicated server reads it too
        container.registerConfig(ModConfig.Type.COMMON, PrismConfig.SPEC);
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            // Optional, so clients and servers without the mod can still connect
            var registrar = e.registrar("19").optional();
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
            registrar.playToClient(StructurePayloads.Changed.TYPE, StructurePayloads.Changed.CODEC,
                    (payload, context) -> StructureMining.changed(payload));
            registrar.playToClient(StructurePayloads.Event.TYPE, StructurePayloads.Event.CODEC,
                    (payload, context) -> StructureMining.event(payload));
            registrar.playToClient(StructurePayloads.Sail.TYPE, StructurePayloads.Sail.CODEC,
                    (payload, context) -> ClientHelm.sail(payload));
            registrar.playToClient(StructurePayloads.Helm.TYPE, StructurePayloads.Helm.CODEC,
                    (payload, context) -> ClientHelm.helm(payload));
            registrar.playToServer(StructurePayloads.Steer.TYPE, StructurePayloads.Steer.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) PrismStructure.steer(player, payload);
            });
            registrar.playToClient(StructurePayloads.Kinetic.TYPE, StructurePayloads.Kinetic.CODEC,
                    (payload, context) -> ClientHelm.kinetic(payload));
            registrar.playToServer(StructurePayloads.Reach.TYPE, StructurePayloads.Reach.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) {
                    PrismStructure.reach(player, Integer.signum(payload.steps()));
                }
            });
            registrar.playToClient(StructurePayloads.Turn.TYPE, StructurePayloads.Turn.CODEC,
                    (payload, context) -> StructureMining.turn(payload));
            registrar.playToClient(StructurePayloads.Motion.TYPE, StructurePayloads.Motion.CODEC,
                    (payload, context) -> StructureMining.motion(payload));
            registrar.playToServer(StructurePayloads.Core.TYPE, StructurePayloads.Core.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) payload.apply(player);
            });
            registrar.playToClient(StructurePayloads.CoreMenu.TYPE, StructurePayloads.CoreMenu.CODEC,
                    (payload, context) -> com.furiusmax.prismengine.client.physics.ShipScreen.open(payload));
            registrar.playToServer(StructurePayloads.Dress.TYPE, StructurePayloads.Dress.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) PrismStructure.dress(player, payload);
            });
            registrar.playToServer(StructurePayloads.Mine.TYPE, StructurePayloads.Mine.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) PrismStructure.mine(player, payload);
            });
            registrar.playToServer(StructurePayloads.Use.TYPE, StructurePayloads.Use.CODEC, (payload, context) -> {
                if (context.player() instanceof ServerPlayer player) PrismStructure.use(player, payload);
            });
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
        PrismBodies.register(modBus);
        PrismBlockTypes.register(modBus);
        PrismAI.register();
    }
}
