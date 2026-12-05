package com.radaeli.create_rc.client;

import com.radaeli.create_rc.client.fpv.FpvClient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-only event hooks. Only called on the physical client, so nothing in this package is loaded on a
 * dedicated server.
 */
public final class ClientHooks {
    private ClientHooks() {
    }

    public static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(PilotActivityTracker::onClientTick);
        NeoForge.EVENT_BUS.addListener(PilotActivityTracker::onLoggingOut);
        FpvClient.register(modBus);
    }
}
