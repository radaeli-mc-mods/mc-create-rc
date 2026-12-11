package com.radaeli.create_rc.client.transmitter;

import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import com.radaeli.create_rc.transmitter.net.TransmitterPayloads;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client handlers of the transmitter payloads, on the client thread. */
public final class TransmitterClientPayloads {
    private TransmitterClientPayloads() {
    }

    public static void pose(TransmitterPayloads.Pose payload, IPayloadContext context) {
        context.enqueueWork(() -> TransmitterPoses.apply(payload.player(), payload.motion(), payload.rightHand()));
    }

    /** Another player's input; the local player's own is never echoed back. */
    public static void input(TransmitterPayloads.Input payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            var own = Minecraft.getInstance().player;
            if (own == null || !own.getUUID().equals(payload.player())) {
                TransmitterPoses.setInput(payload.player(), payload.buttons(), payload.axes());
            }
        });
    }

    /** What an import left out; kept for the screen. */
    public static void importReport(ConfigPayloads.ImportReport payload, IPayloadContext context) {
        context.enqueueWork(() -> TransmitterReports.importReport(payload));
    }

    /** What a discovery found; kept for the screen. */
    public static void discoveryResult(ConfigPayloads.DiscoveryResult payload, IPayloadContext context) {
        context.enqueueWork(() -> TransmitterReports.discovery(payload));
    }
}
