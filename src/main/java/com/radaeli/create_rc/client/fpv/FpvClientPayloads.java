package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.fpv.net.RemoteBatchPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client handlers of the FPV payloads. Everything runs on the client thread, in arrival order. */
public final class FpvClientPayloads {
    private FpvClientPayloads() {
    }

    public static void start(FpvPayloads.Start payload, IPayloadContext context) {
        context.enqueueWork(() -> RemoteView.start(payload));
    }

    public static void camera(FpvPayloads.Camera payload, IPayloadContext context) {
        context.enqueueWork(() -> RemoteView.camera(payload));
    }

    public static void stop(FpvPayloads.Stop payload, IPayloadContext context) {
        context.enqueueWork(() -> RemoteView.stop(payload));
    }

    public static void reachStatus(FpvPayloads.ReachStatus payload, IPayloadContext context) {
        context.enqueueWork(() -> ReachHud.update(payload));
    }

    public static void status(FpvPayloads.Status payload, IPayloadContext context) {
        context.enqueueWork(() -> FpvHud.status(payload));
    }

    public static void echo(FpvPayloads.Echo payload, IPayloadContext context) {
        context.enqueueWork(() -> FpvHud.echo(payload));
    }

    public static void batch(RemoteBatchPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> RemoteView.apply(payload));
    }
}
