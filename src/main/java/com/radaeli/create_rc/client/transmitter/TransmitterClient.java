package com.radaeli.create_rc.client.transmitter;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client events of the worn transmitter: its key and input, ticking, models, layer and cleanup on logout. */
public final class TransmitterClient {
    private TransmitterClient() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(TransmitterInput::onRegisterKeyMappings);
        modBus.addListener(TransmitterRenderer::registerModels);
        modBus.addListener(TransmitterLayer::addLayers);
        NeoForge.EVENT_BUS.addListener(TransmitterInput::onClientTickPre);
        NeoForge.EVENT_BUS.addListener(TransmitterClient::onClientTickPost);
        NeoForge.EVENT_BUS.addListener(TransmitterInput::onMovementInput);
        NeoForge.EVENT_BUS.addListener(TransmitterInput::onInteraction);
        NeoForge.EVENT_BUS.addListener(TransmitterInput::onScroll);
        NeoForge.EVENT_BUS.addListener(TransmitterController::onKey);
        NeoForge.EVENT_BUS.addListener(TransmitterController::onMouse);
        NeoForge.EVENT_BUS.addListener(TransmitterController::onTurn);
        NeoForge.EVENT_BUS.addListener(TransmitterLearnMode::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(TransmitterLearnMode::onRightClickItem);
        NeoForge.EVENT_BUS.addListener(TransmitterClient::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(TransmitterArms::onCameraAngles);
    }

    private static void onClientTickPost(ClientTickEvent.Post event) {
        TransmitterInput.onClientTickPost(event);
        TransmitterPoses.tick();
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        TransmitterPoses.clear();
        TransmitterController.clear();
        TransmitterLearnMode.clear();
        TransmitterReports.clear();
        TransmitterArms.clear();
    }
}
