package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client events of the remote view: the FPV key, ticking, heartbeats, hand and FOV while observing, blocked
 * inventories, warming the remote renderer while goggles are worn, and cleanup on logout.
 */
public final class FpvClient {
    private static int heartbeatCountdown;

    private FpvClient() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(FpvKeys::onRegisterKeyMappings);
        modBus.addListener(FpvClient::onRegisterReloadListeners);
        modBus.addListener(ReachHud::register);
        NeoForge.EVENT_BUS.addListener(FpvClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(FpvClient::onScreenOpening);
        NeoForge.EVENT_BUS.addListener(FpvClient::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(FpvClient::onRenderHand);
        NeoForge.EVENT_BUS.addListener(FpvClient::onComputeFov);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        while (FpvKeys.TOGGLE.consumeClick()) {
            toggle();
        }
        RemoteView.tick();
        warmRenderer();
        if (!RemoteView.isOpen()) {
            heartbeatCountdown = 0;
            return;
        }
        if (--heartbeatCountdown <= 0) {
            heartbeatCountdown = FpvPayloads.Activity.HEARTBEAT_INTERVAL_TICKS;
            PacketDistributor.sendToServer(new FpvPayloads.Activity(FpvPayloads.Activity.Action.HEARTBEAT));
        }
    }

    /**
     * Wearing goggles means a view may be asked for at any moment: the remote renderer is built now, once, so
     * the switch to the camera does not wait for its shaders.
     */
    private static void warmRenderer() {
        if (RemoteView.isWarm()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.level != null && !FpvGoggles.worn(minecraft.player).isEmpty()) {
            RemoteView.prewarm();
        }
    }

    /** The kept remote renderer reloads its shaders with the game's resources. */
    private static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) RemoteView::onResourcesReloaded);
    }

    /**
     * The server decides: it ends the observation if there is one, or starts one from the worn goggles. A view
     * that is open is dropped here at once, so the perspective comes back without waiting for the answer, and
     * a start that was already on its way for it is not shown.
     */
    private static void toggle() {
        if (RemoteView.isOpen()) {
            RemoteView.cancelLocally();
        } else {
            RemoteView.expectView();
        }
        PacketDistributor.sendToServer(new FpvPayloads.Activity(FpvPayloads.Activity.Action.TOGGLE));
    }

    /** No inventory opens while observing (PRD 10.3); the server closes any container it opened anyway. */
    private static void onScreenOpening(ScreenEvent.Opening event) {
        if (RemoteView.isOpen() && event.getNewScreen() instanceof AbstractContainerScreen<?>) {
            event.setCanceled(true);
        }
    }

    /** A new connection starts without a remote view; nothing from the previous server survives. */
    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        RemoteView.release();
        RemoteView.expectView();
        ReachHud.clear();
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
