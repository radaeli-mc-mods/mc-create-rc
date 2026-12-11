package com.radaeli.create_rc.neoforge;

import com.radaeli.create_rc.client.ClientConfig;
import com.radaeli.create_rc.client.ClientHooks;
import com.radaeli.create_rc.fpv.FpvCommands;
import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.camera.CameraLinkHandler;
import com.radaeli.create_rc.fpv.camera.CameraRegistry;
import com.radaeli.create_rc.fpv.goggles.GogglesPoseService;
import com.radaeli.create_rc.fpv.net.FpvNetworking;
import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.integration.ftbchunks.FtbChunksClaims;
import com.radaeli.create_rc.loading.LoadingCommands;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.loading.LoadingService;
import com.radaeli.create_rc.pairing.PairingHandler;
import com.radaeli.create_rc.permissions.RcuAccessNetworking;
import com.radaeli.create_rc.pilot.PilotLink;
import com.radaeli.create_rc.pilot.PilotNetworking;
import com.radaeli.create_rc.range.RemoteReach;
import com.radaeli.create_rc.rcu.RcuCommands;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.registry.ModSounds;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.transmitter.TransmitterPoseService;
import com.radaeli.create_rc.transmitter.config.TransmitterImport;
import com.radaeli.create_rc.transmitter.net.TransmitterNetworking;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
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

    public CreateRcMod(IEventBus modBus, ModContainer modContainer) {
        ModContent.register(modBus);
        ModSounds.register(modBus);
        modBus.addListener(CreateRcMod::addToCreativeTabs);
        modBus.addListener(PilotNetworking::register);
        modBus.addListener(FpvNetworking::register);
        modBus.addListener(RcuAccessNetworking::register);
        modBus.addListener(TransmitterNetworking::register);
        NeoForge.EVENT_BUS.addListener(RcuRegistry::onServerTickPost);
        // Before the sessions are checked, so that a camera moved this tick is already where it went.
        NeoForge.EVENT_BUS.addListener(CameraRegistry::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(PilotLink::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(SessionRegistry::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(LoadingService::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(FpvService::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(GogglesPoseService::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(GogglesPoseService::onStartTracking);
        NeoForge.EVENT_BUS.addListener(GogglesPoseService::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(TransmitterPoseService::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(TransmitterPoseService::onStartTracking);
        NeoForge.EVENT_BUS.addListener(TransmitterPoseService::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(FpvService::onContainerOpen);
        NeoForge.EVENT_BUS.addListener(RemoteReach::onServerTickPost);
        NeoForge.EVENT_BUS.addListener(CreateRcMod::onServerStopping);
        NeoForge.EVENT_BUS.addListener(CreateRcMod::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(PairingHandler::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(TransmitterImport::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(PairingHandler::onItemTooltip);
        NeoForge.EVENT_BUS.addListener(CameraLinkHandler::onRightClickBlock);
        NeoForge.EVENT_BUS.addListener(SessionRegistry::onPlayerLoggedOut);
        NeoForge.EVENT_BUS.addListener(FpvService::onChangedDimension);
        NeoForge.EVENT_BUS.addListener(FpvService::onRespawn);
        NeoForge.EVENT_BUS.addListener(SessionRegistry::onLivingDeath);
        PilotLink.register();
        LoadingService.register();
        FpvService.register();
        GogglesPoseService.register();
        // Optional integrations. Tweaked Controllers is wired by its mixin and Curios by FpvGoggles; both only
        // when installed. FTB Chunks adds its claims to the authorisation.
        if (Integrations.ftbChunks()) {
            FtbChunksClaims.register();
        }
        modContainer.registerConfig(ModConfig.Type.SERVER, LoadingConfig.SPEC);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modContainer.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
            ClientHooks.register(modBus);
        }
        LOGGER.info("{} initialized on NeoForge", MOD_ID);
    }

    private static void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ModContent.REMOTE_CONTROL_UNIT_ITEM);
            event.accept(ModContent.FPV_CAMERA_ITEM);
            event.accept(ModContent.FPV_GOGGLES);
            event.accept(ModContent.BASIC_CONTROLLER);
            event.accept(ModContent.INTERMEDIATE_CONTROLLER);
            event.accept(ModContent.ADVANCED_CONTROLLER);
            event.accept(ModContent.COPPER_ANTENNA);
            event.accept(ModContent.BRASS_ANTENNA);
            event.accept(ModContent.DISH_ANTENNA);
            event.accept(ModContent.AETHER_ANTENNA);
        }
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        RcuRegistry.onServerStopping();
        SessionRegistry.onServerStopping(event);
        PilotLink.onServerStopping();
        LoadingService.onServerStopping(event.getServer());
        FpvService.onServerStopping(event.getServer());
        GogglesPoseService.onServerStopping();
        TransmitterPoseService.onServerStopping();
        CameraRegistry.onServerStopping();
        RemoteReach.onServerStopping();
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        RcuCommands.register(event.getDispatcher());
        LoadingCommands.register(event.getDispatcher());
        FpvCommands.register(event.getDispatcher());
    }
}
