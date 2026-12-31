package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.client.FirstPersonArms;
import com.radaeli.create_rc.client.transmitter.TransmitterArms;
import com.radaeli.create_rc.fpv.camera.FovSteps;
import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.fpv.stream.RemoteGear;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.registry.ModContent;
import com.simibubi.create.content.equipment.goggles.GogglesItem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client events of the remote view: the FPV and HUD editor keys, ticking, heartbeats, hand and FOV while observing, blocked
 * inventories, warming the remote renderer while goggles are worn, and cleanup on logout.
 */
public final class FpvClient {
    private static int heartbeatCountdown;
    private static int echoCountdown;

    private FpvClient() {
    }

    public static void register(IEventBus modBus) {
        RemoteGear.source(RemoteView::gearOf);
        modBus.addListener(FpvClient::onClientSetup);
        modBus.addListener(FpvKeys::onRegisterKeyMappings);
        modBus.addListener(FpvClient::onRegisterReloadListeners);
        modBus.addListener(FpvGogglesLayer::registerModels);
        modBus.addListener(FpvGogglesLayer::addLayers);
        modBus.addListener(FpvCameraRenderer::registerModels);
        modBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                event -> event.registerBlockEntityRenderer(ModContent.FPV_CAMERA_ENTITY.get(), FpvCameraRenderer::new));
        modBus.addListener(ReachHud::register);
        modBus.addListener(FpvHud::register);
        NeoForge.EVENT_BUS.addListener(FpvClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(FpvClient::onScreenOpening);
        NeoForge.EVENT_BUS.addListener(FpvClient::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(FpvClient::onRenderHand);
        NeoForge.EVENT_BUS.addListener(FpvClient::onComputeFov);
    }

    /** The create_rc:bound item property: the goggles' and the transmitters' sprites light up once bound to an RCU. */
    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            // Worn, they show what Create's own goggles do; not over the view of a camera, which looks elsewhere.
            GogglesItem.addIsWearingPredicate(player -> !FpvHud.hasSession() && !FpvGoggles.worn(player).isEmpty());
            ResourceLocation bound = ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "bound");
            for (var item : java.util.List.of(ModContent.FPV_GOGGLES.get(), ModContent.BASIC_CONTROLLER.get(),
                    ModContent.INTERMEDIATE_CONTROLLER.get(), ModContent.ADVANCED_CONTROLLER.get())) {
                ItemProperties.register(item, bound,
                        (stack, level, entity, seed) -> PairableItems.boundRcu(stack) != null ? 1.0F : 0.0F);
            }
        });
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        while (FpvKeys.TOGGLE.consumeClick()) {
            toggle();
        }
        cameraKeys();
        hudEditorKey();
        RemoteView.tick();
        FpvHud.tick();
        GogglesPoses.tick();
        warmRenderer();
        if (!RemoteView.isOpen() && !FpvHud.hasSession()) {
            heartbeatCountdown = 0;
            echoCountdown = 0;
            return;
        }
        if (--heartbeatCountdown <= 0) {
            heartbeatCountdown = FpvPayloads.Activity.HEARTBEAT_INTERVAL_TICKS;
            PacketDistributor.sendToServer(new FpvPayloads.Activity(FpvPayloads.Activity.Action.HEARTBEAT));
        }
        if (--echoCountdown <= 0) {
            echoCountdown = FpvPayloads.Echo.INTERVAL_TICKS;
            PacketDistributor.sendToServer(new FpvPayloads.Echo(Util.getMillis()));
        }
    }

    /**
     * Camera switching (PRD 9.5) and the player's own field of view (PRD 9.4), only while a view is open. The
     * server picks the camera; the field of view is this client's own, in whole steps, never a zoom.
     */
    private static void cameraKeys() {
        boolean open = RemoteView.isOpen();
        while (FpvKeys.CAMERA_PREVIOUS.consumeClick()) {
            if (open) {
                PacketDistributor.sendToServer(new FpvPayloads.Activity(FpvPayloads.Activity.Action.CAMERA_PREVIOUS));
            }
        }
        while (FpvKeys.CAMERA_NEXT.consumeClick()) {
            if (open) {
                PacketDistributor.sendToServer(new FpvPayloads.Activity(FpvPayloads.Activity.Action.CAMERA_NEXT));
            }
        }
        int steps = 0;
        boolean reset = false;
        while (FpvKeys.FOV_DECREASE.consumeClick()) {
            steps--;
        }
        while (FpvKeys.FOV_INCREASE.consumeClick()) {
            steps++;
        }
        while (FpvKeys.FOV_RESET.consumeClick()) {
            reset = true;
        }
        FpvPayloads.CameraView camera = RemoteView.camera();
        if (!open || camera == null || steps == 0 && !reset) {
            return;
        }
        int before = Math.round(RemoteView.fov());
        if (reset) {
            FovOverrides.set(camera.cameraId(), null);
        } else if (FovSteps.step(before, steps) != before) {
            FovOverrides.set(camera.cameraId(), FovSteps.step(before, steps));
        }
        FpvClientPayloads.playFov(Integer.signum(Math.round(RemoteView.fov()) - before));
        FpvHud.fovChanged();
    }

    /** The HUD editor opens only with the real HUD on screen: in a session, the goggles over the eyes. */
    private static void hudEditorKey() {
        boolean asked = false;
        while (FpvKeys.HUD_EDITOR.consumeClick()) {
            asked = true;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (asked && minecraft.screen == null && FpvHud.hasSession() && !GogglesPoses.holdsOwnView()) {
            minecraft.setScreen(new HudEditorScreen());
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
        boolean stopping = RemoteView.isOpen() || FpvHud.hasSession();
        // The goggles play their motion first; a key pressed while they still move is ignored.
        if (!GogglesPoses.toggle(stopping)) {
            return;
        }
        if (stopping) {
            RemoteView.cancelLocally();
            FpvHud.dismiss();
        } else {
            RemoteView.expectView();
            FpvHud.expect();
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
        ChunkIsland.reset();
        RemoteView.expectView();
        ReachHud.clear();
        FpvHud.clear();
        GogglesPoses.clear();
        heartbeatCountdown = 0;
        echoCountdown = 0;
    }

    /**
     * The camera has no hands in view; otherwise the transmitter may be in view with the hands on it (and the right
     * one may leave it for the goggles), or the free hand may be handling the goggles.
     */
    private static void onRenderHand(RenderHandEvent event) {
        FirstPersonArms.capture(event);
        if (RemoteView.isRendering()) {
            event.setCanceled(true);
        } else if (!TransmitterArms.renderFirstPerson(event)) {
            GogglesArms.renderFirstPerson(event);
        }
    }

    /** The camera's own field of view replaces the player's while the remote view is shown (PRD 9.4). */
    private static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (RemoteView.isRendering()) {
            event.setFOV(RemoteView.fov());
        }
    }
}
