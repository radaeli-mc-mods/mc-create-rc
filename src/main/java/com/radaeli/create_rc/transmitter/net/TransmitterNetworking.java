package com.radaeli.create_rc.transmitter.net;

import com.radaeli.create_rc.client.transmitter.TransmitterClientPayloads;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.transmitter.TransmitterPoseService;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers the transmitter payloads; client handlers only on the physical client. */
public final class TransmitterNetworking {
    private static final String PROTOCOL_VERSION = "1";

    private TransmitterNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(CreateRcMod.MOD_ID + "_transmitter").versioned(PROTOCOL_VERSION);
        boolean client = FMLEnvironment.dist.isClient();
        registrar.playToServer(TransmitterPayloads.Toggle.TYPE, TransmitterPayloads.Toggle.STREAM_CODEC,
                TransmitterNetworking::toggle);
        registrar.playToClient(TransmitterPayloads.Pose.TYPE, TransmitterPayloads.Pose.STREAM_CODEC,
                client ? TransmitterClientPayloads::pose : ignored());
        registrar.playBidirectional(TransmitterPayloads.Sticks.TYPE, TransmitterPayloads.Sticks.STREAM_CODEC,
                new DirectionalPayloadHandler<>(client ? TransmitterClientPayloads::sticks : ignored(),
                        TransmitterNetworking::sticks));
    }

    private static <T extends CustomPacketPayload> IPayloadHandler<T> ignored() {
        return (payload, context) -> {
        };
    }

    private static void toggle(TransmitterPayloads.Toggle payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> TransmitterPoseService.toggle(player));
        }
    }

    private static void sticks(TransmitterPayloads.Sticks payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> TransmitterPoseService.sticks(player, payload.state()));
        }
    }
}
