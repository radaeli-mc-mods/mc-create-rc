package com.radaeli.create_rc.transmitter.net;

import com.radaeli.create_rc.client.transmitter.TransmitterClientPayloads;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.transmitter.TransmitterPoseService;
import com.radaeli.create_rc.transmitter.config.TransmitterConfigService;
import com.radaeli.create_rc.transmitter.config.TransmitterLearn;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers the transmitter payloads; client handlers only on the physical client. */
public final class TransmitterNetworking {
    private static final String PROTOCOL_VERSION = "5";

    private TransmitterNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(CreateRcMod.MOD_ID + "_transmitter").versioned(PROTOCOL_VERSION);
        boolean client = FMLEnvironment.dist.isClient();
        registrar.playToServer(TransmitterPayloads.Toggle.TYPE, TransmitterPayloads.Toggle.STREAM_CODEC,
                TransmitterNetworking::toggle);
        registrar.playToClient(TransmitterPayloads.Pose.TYPE, TransmitterPayloads.Pose.STREAM_CODEC,
                client ? TransmitterClientPayloads::pose : ignored());
        registrar.playBidirectional(TransmitterPayloads.Input.TYPE, TransmitterPayloads.Input.STREAM_CODEC,
                new DirectionalPayloadHandler<>(client ? TransmitterClientPayloads::input : ignored(),
                        TransmitterNetworking::input));
        registerConfig(registrar, client);
    }

    private static void registerConfig(PayloadRegistrar registrar, boolean client) {
        registrar.playToServer(ConfigPayloads.OpenConfig.TYPE, ConfigPayloads.OpenConfig.STREAM_CODEC,
                (payload, context) -> onServer(context, TransmitterConfigService::openWorn));
        registrar.playToServer(ConfigPayloads.CloseConfig.TYPE, ConfigPayloads.CloseConfig.STREAM_CODEC,
                (payload, context) -> onServer(context, player -> TransmitterConfigService.close(player, payload.session())));
        registrar.playToServer(ConfigPayloads.SetFrequency.TYPE, ConfigPayloads.SetFrequency.STREAM_CODEC,
                (payload, context) -> onServer(context, player -> TransmitterConfigService.setFrequency(player, payload)));
        registrar.playToServer(ConfigPayloads.SetKey.TYPE, ConfigPayloads.SetKey.STREAM_CODEC,
                (payload, context) -> onServer(context, player -> TransmitterConfigService.setKey(player, payload)));
        registrar.playToServer(ConfigPayloads.Swap.TYPE, ConfigPayloads.Swap.STREAM_CODEC,
                (payload, context) -> onServer(context, player -> TransmitterConfigService.swap(player, payload)));
        registrar.playToServer(ConfigPayloads.SetAxis.TYPE, ConfigPayloads.SetAxis.STREAM_CODEC,
                (payload, context) -> onServer(context, player -> TransmitterConfigService.setAxis(player, payload)));
        registrar.playToServer(ConfigPayloads.ToggleButton.TYPE, ConfigPayloads.ToggleButton.STREAM_CODEC,
                (payload, context) -> onServer(context, player -> TransmitterConfigService.toggle(player, payload)));
        registrar.playToServer(ConfigPayloads.Clear.TYPE, ConfigPayloads.Clear.STREAM_CODEC,
                (payload, context) -> onServer(context, player -> TransmitterConfigService.clear(player, payload)));
        registrar.playToServer(ConfigPayloads.Discover.TYPE, ConfigPayloads.Discover.STREAM_CODEC,
                (payload, context) -> onServer(context, player -> TransmitterConfigService.discover(player, payload)));
        registrar.playToServer(ConfigPayloads.RequestSignals.TYPE, ConfigPayloads.RequestSignals.STREAM_CODEC,
                (payload, context) -> onServer(context, player -> TransmitterConfigService.sendSignals(player, payload)));
        registrar.playToServer(ConfigPayloads.Import.TYPE, ConfigPayloads.Import.STREAM_CODEC,
                (payload, context) -> onServer(context, player -> TransmitterConfigService.importFrom(player, payload)));
        registrar.playToServer(ConfigPayloads.Learn.TYPE, ConfigPayloads.Learn.STREAM_CODEC,
                (payload, context) -> onServer(context, player -> TransmitterLearn.handle(player, payload)));
        registrar.playToClient(ConfigPayloads.View.TYPE, ConfigPayloads.View.STREAM_CODEC,
                client ? TransmitterClientPayloads::view : ignored());
        registrar.playToClient(ConfigPayloads.LearnOffer.TYPE, ConfigPayloads.LearnOffer.STREAM_CODEC,
                client ? TransmitterClientPayloads::learnOffer : ignored());
        registrar.playToClient(ConfigPayloads.ImportReport.TYPE, ConfigPayloads.ImportReport.STREAM_CODEC,
                client ? TransmitterClientPayloads::importReport : ignored());
        registrar.playToClient(ConfigPayloads.Signals.TYPE, ConfigPayloads.Signals.STREAM_CODEC,
                client ? TransmitterClientPayloads::signals : ignored());
        registrar.playToClient(ConfigPayloads.DiscoveryResult.TYPE, ConfigPayloads.DiscoveryResult.STREAM_CODEC,
                client ? TransmitterClientPayloads::discoveryResult : ignored());
    }

    private static void onServer(IPayloadContext context, java.util.function.Consumer<ServerPlayer> work) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> work.accept(player));
        }
    }

    private static <T extends CustomPacketPayload> IPayloadHandler<T> ignored() {
        return (payload, context) -> {
        };
    }

    private static void toggle(TransmitterPayloads.Toggle payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> TransmitterPoseService.toggle(player));
        }
    }

    private static void input(TransmitterPayloads.Input payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> TransmitterPoseService.input(player, payload.buttons(), payload.axes()));
        }
    }
}
