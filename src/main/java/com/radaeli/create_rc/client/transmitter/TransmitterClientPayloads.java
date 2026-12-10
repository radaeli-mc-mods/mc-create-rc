package com.radaeli.create_rc.client.transmitter;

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

    /** Another player's sticks; the local player's own are never echoed back. */
    public static void sticks(TransmitterPayloads.Sticks payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            var own = Minecraft.getInstance().player;
            if (own == null || !own.getUUID().equals(payload.player())) {
                TransmitterPoses.setSticks(payload.player(), payload.state());
            }
        });
    }
}
