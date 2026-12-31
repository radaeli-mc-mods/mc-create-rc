package com.radaeli.create_rc.client.transmitter;

import com.radaeli.create_rc.client.transmitter.config.TransmitterConfigScreen;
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

    /** Opens the configuration screen, or refreshes the open one of the same session. */
    public static void view(ConfigPayloads.View payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen instanceof TransmitterConfigScreen screen && screen.isFor(payload.session())) {
                screen.update(payload);
            } else if (payload.open()) {
                minecraft.setScreen(new TransmitterConfigScreen(payload));
            }
        });
    }

    /** A Redstone Link was right-clicked with a transmitter in hand: choose the control to bind it to. */
    public static void learnOffer(ConfigPayloads.LearnOffer payload, IPayloadContext context) {
        context.enqueueWork(() -> Minecraft.getInstance().setScreen(new TransmitterLearnScreen(payload)));
    }

    /** What an import did, for the open configuration screen. */
    public static void importReport(ConfigPayloads.ImportReport payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().screen instanceof TransmitterConfigScreen screen && screen.isFor(payload.session())) {
                screen.importReport(payload);
            }
        });
    }

    /** The signals to pick from, for the open configuration screen. */
    public static void signals(ConfigPayloads.Signals payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().screen instanceof TransmitterConfigScreen screen && screen.isFor(payload.session())) {
                screen.pickSignal(payload.signals());
            }
        });
    }

    /** What a discovery found, for the open configuration screen. */
    public static void discoveryResult(ConfigPayloads.DiscoveryResult payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().screen instanceof TransmitterConfigScreen screen && screen.isFor(payload.session())) {
                screen.discoveryResult(payload);
            }
        });
    }
}
