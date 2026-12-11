package com.radaeli.create_rc.client.rcu;

import com.radaeli.create_rc.registry.ModContent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client registrations of the RCU block: the antenna renderer and its models, and the upgrades screen. */
public final class RcuClient {
    private RcuClient() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(RcuAntennaRenderer::registerModels);
        modBus.addListener(RcuClient::onRegisterRenderers);
        modBus.addListener(RcuClient::onRegisterScreens);
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModContent.REMOTE_CONTROL_UNIT_ENTITY.get(), RcuAntennaRenderer::new);
    }

    private static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(ModContent.RCU_UPGRADES_MENU.get(), RcuUpgradesScreen::new);
    }
}
