package com.radaeli.create_rc.pilot;

import com.radaeli.create_rc.neoforge.CreateRcMod;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers the payloads of the pilot control. The server handles them on its own thread. */
public final class PilotNetworking {
    private static final String PROTOCOL_VERSION = "1";

    private PilotNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(CreateRcMod.MOD_ID).versioned(PROTOCOL_VERSION);
        registrar.playToServer(PilotActivityPayload.TYPE, PilotActivityPayload.STREAM_CODEC,
                PilotNetworking::handleOnServer);
    }

    private static void handleOnServer(PilotActivityPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        context.enqueueWork(() -> PilotActivity.handle(player.getServer(), player, payload.action()));
    }
}
