package com.radaeli.create_rc.poc;

import com.radaeli.create_rc.poc.control.RemoteSignalRouter;
import com.radaeli.create_rc.poc.gametest.RemoteRoutingTests;
import com.radaeli.create_rc.poc.gametest.SubLevelLoadingTests;
import com.radaeli.create_rc.poc.gametest.TweakedControllerTests;
import com.radaeli.create_rc.poc.loading.SubLevelLoader;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Development-only entry point for the phase 0 proofs of concept. */
@Mod(CreateRcPocMod.MOD_ID)
public final class CreateRcPocMod {
    public static final String MOD_ID = "create_rc_poc";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public CreateRcPocMod(IEventBus modBus) {
        TickTimer.register();
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            RemoteSignalRouter.INSTANCE.tick(event.getServer());
            SubLevelLoader.INSTANCE.tick(event.getServer());
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent event) -> {
            RemoteSignalRouter.INSTANCE.clear();
            SubLevelLoader.INSTANCE.shutdown(event.getServer());
        });
        modBus.addListener((RegisterGameTestsEvent event) -> {
            event.register(RemoteRoutingTests.class);
            event.register(SubLevelLoadingTests.class);
            if (ModList.get().isLoaded("create_tweaked_controllers")) {
                event.register(TweakedControllerTests.class);
            }
        });
        LOGGER.info("Phase 0 proofs of concept loaded");
    }
}
