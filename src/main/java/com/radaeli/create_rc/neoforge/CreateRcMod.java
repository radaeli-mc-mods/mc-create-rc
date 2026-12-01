package com.radaeli.create_rc.neoforge;

import com.radaeli.create_rc.rcu.RcuCommands;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** NeoForge mod entry point. */
@Mod(CreateRcMod.MOD_ID)
public final class CreateRcMod {
    public static final String MOD_ID = "create_rc";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public CreateRcMod(IEventBus modBus) {
        ModContent.register(modBus);
        modBus.addListener(CreateRcMod::addToCreativeTabs);
        NeoForge.EVENT_BUS.addListener(RcuRegistry::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(CreateRcMod::onServerStopping);
        NeoForge.EVENT_BUS.addListener(CreateRcMod::onRegisterCommands);
        LOGGER.info("{} initialized on NeoForge", MOD_ID);
    }

    private static void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ModContent.REMOTE_CONTROL_UNIT_ITEM);
        }
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        RcuRegistry.onServerStopping();
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        RcuCommands.register(event.getDispatcher());
    }
}
