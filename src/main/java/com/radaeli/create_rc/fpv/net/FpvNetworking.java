package com.radaeli.create_rc.fpv.net;

import com.radaeli.create_rc.client.fpv.FpvClientPayloads;
import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.stream.RemoteViewTracker;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Registers the FPV payloads. Client handlers are only bound on the physical client, so a dedicated server
 * never loads the client package (plan phase 5: rendering code stays off the server).
 */
public final class FpvNetworking {
    private static final String PROTOCOL_VERSION = "11";

    private FpvNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(CreateRcMod.MOD_ID + "_fpv").versioned(PROTOCOL_VERSION);
        boolean client = FMLEnvironment.dist.isClient();
        registrar.playToClient(FpvPayloads.Start.TYPE, FpvPayloads.Start.STREAM_CODEC,
                client ? FpvClientPayloads::start : ignored());
        registrar.playToClient(FpvPayloads.Island.TYPE, FpvPayloads.Island.STREAM_CODEC,
                client ? FpvClientPayloads::island : ignored());
        registrar.playToClient(FpvPayloads.Camera.TYPE, FpvPayloads.Camera.STREAM_CODEC,
                client ? FpvClientPayloads::camera : ignored());
        registrar.playToClient(FpvPayloads.Stop.TYPE, FpvPayloads.Stop.STREAM_CODEC,
                client ? FpvClientPayloads::stop : ignored());
        registrar.playToClient(RemoteBatchPayload.TYPE, RemoteBatchPayload.STREAM_CODEC,
                client ? FpvClientPayloads::batch : ignored());
        registrar.playToClient(FpvPayloads.ReachStatus.TYPE, FpvPayloads.ReachStatus.STREAM_CODEC,
                client ? FpvClientPayloads::reachStatus : ignored());
        registrar.playToClient(FpvPayloads.Status.TYPE, FpvPayloads.Status.STREAM_CODEC,
                client ? FpvClientPayloads::status : ignored());
        registrar.playToClient(FpvPayloads.GogglesPose.TYPE, FpvPayloads.GogglesPose.STREAM_CODEC,
                client ? FpvClientPayloads::goggles : ignored());
        registrar.playBidirectional(FpvPayloads.Echo.TYPE, FpvPayloads.Echo.STREAM_CODEC,
                new DirectionalPayloadHandler<>(client ? FpvClientPayloads::echo : ignored(), FpvNetworking::echo));
        registrar.playToServer(FpvPayloads.Activity.TYPE, FpvPayloads.Activity.STREAM_CODEC,
                FpvNetworking::activity);
        registrar.playToServer(FpvPayloads.ChunksMissing.TYPE, FpvPayloads.ChunksMissing.STREAM_CODEC,
                FpvNetworking::chunksMissing);
    }

    private static <T extends CustomPacketPayload> IPayloadHandler<T> ignored() {
        return (payload, context) -> {
        };
    }

    private static void activity(FpvPayloads.Activity payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> FpvService.activity(player, payload.action()));
        }
    }

    /** Answered from the server thread, so the measured latency includes the wait for the next tick. */
    private static void echo(FpvPayloads.Echo payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> PacketDistributor.sendToPlayer(player, payload));
        }
    }

    private static void chunksMissing(FpvPayloads.ChunksMissing payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> RemoteViewTracker.INSTANCE.resend(payload.session(), player, payload.chunks()));
        }
    }
}
