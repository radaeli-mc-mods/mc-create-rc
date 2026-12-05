package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.fpv.net.FpvPayloads;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** Client events of the remote view: ticking, heartbeats, hand and FOV while observing, and cleanup on logout. */
public final class FpvClient {
    private static int heartbeatCountdown;

    private FpvClient() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(FpvClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(FpvClient::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(FpvClient::onRenderHand);
        NeoForge.EVENT_BUS.addListener(FpvClient::onComputeFov);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        RemoteView.tick();
        if (!RemoteView.isOpen()) {
            heartbeatCountdown = 0;
            return;
        }
        if (--heartbeatCountdown <= 0) {
            heartbeatCountdown = FpvPayloads.Activity.HEARTBEAT_INTERVAL_TICKS;
            PacketDistributor.sendToServer(new FpvPayloads.Activity(FpvPayloads.Activity.Action.HEARTBEAT));
        }
    }

    /** A new connection starts without a remote view; nothing from the previous server survives. */
    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        RemoteView.discard();
        heartbeatCountdown = 0;
    }

    /** The camera has no hands in view. */
    private static void onRenderHand(RenderHandEvent event) {
        if (RemoteView.isRendering()) {
            event.setCanceled(true);
        }
    }

    /** The camera's own field of view replaces the player's while the remote view is shown (PRD 9.4). */
    private static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (RemoteView.isRendering()) {
            event.setFOV(RemoteView.fov());
        }
    }
}
