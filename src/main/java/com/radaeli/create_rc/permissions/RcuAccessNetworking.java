package com.radaeli.create_rc.permissions;

import com.radaeli.create_rc.client.rcu.RcuAccessClientPayloads;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.rcu.RcuRegistry;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Registers the payloads of the RCU's screen; client handlers stay off the dedicated server. */
public final class RcuAccessNetworking {
    private static final String PROTOCOL_VERSION = "4";

    private RcuAccessNetworking() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(CreateRcMod.MOD_ID + "_access").versioned(PROTOCOL_VERSION);
        boolean client = FMLEnvironment.dist.isClient();
        registrar.playToClient(RcuAccessPayloads.Snapshot.TYPE, RcuAccessPayloads.Snapshot.STREAM_CODEC,
                client ? RcuAccessClientPayloads::snapshot : ignored());
        registrar.playToClient(RcuAccessPayloads.UnitName.TYPE, RcuAccessPayloads.UnitName.STREAM_CODEC,
                client ? RcuAccessClientPayloads::unitName : ignored());
        registrar.playToServer(RcuAccessPayloads.Rename.TYPE, RcuAccessPayloads.Rename.STREAM_CODEC,
                RcuAccessNetworking::rename);
        registrar.playToServer(RcuAccessPayloads.AskName.TYPE, RcuAccessPayloads.AskName.STREAM_CODEC,
                RcuAccessNetworking::askName);
        registrar.playToServer(RcuAccessPayloads.SetMode.TYPE, RcuAccessPayloads.SetMode.STREAM_CODEC,
                RcuAccessNetworking::setMode);
        registrar.playToServer(RcuAccessPayloads.SetRedstoneOutput.TYPE,
                RcuAccessPayloads.SetRedstoneOutput.STREAM_CODEC, RcuAccessNetworking::setRedstoneOutput);
        registrar.playToServer(RcuAccessPayloads.AddAllowed.TYPE, RcuAccessPayloads.AddAllowed.STREAM_CODEC,
                RcuAccessNetworking::addAllowed);
        registrar.playToServer(RcuAccessPayloads.RevokeAllowed.TYPE, RcuAccessPayloads.RevokeAllowed.STREAM_CODEC,
                RcuAccessNetworking::revokeAllowed);
    }

    private static <T extends CustomPacketPayload> IPayloadHandler<T> ignored() {
        return (payload, context) -> {
        };
    }

    private static void rename(RcuAccessPayloads.Rename payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> RcuAccessService.rename(player, payload.rcuId(), payload.name()));
        }
    }

    private static void askName(RcuAccessPayloads.AskName payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> context.reply(new RcuAccessPayloads.UnitName(payload.rcuId(),
                    RcuRegistry.nameOf(player.server, payload.rcuId()))));
        }
    }

    private static void setMode(RcuAccessPayloads.SetMode payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> RcuAccessService.setMode(player, payload.rcuId(), payload.modeOrdinal()));
        }
    }

    private static void setRedstoneOutput(RcuAccessPayloads.SetRedstoneOutput payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> RcuAccessService.setRedstoneOutput(player, payload.rcuId(), payload.enabled()));
        }
    }

    private static void addAllowed(RcuAccessPayloads.AddAllowed payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> RcuAccessService.addAllowed(player, payload.rcuId(), payload.playerName()));
        }
    }

    private static void revokeAllowed(RcuAccessPayloads.RevokeAllowed payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) {
            context.enqueueWork(() -> RcuAccessService.revokeAllowed(player, payload.rcuId(), payload.targetPlayer()));
        }
    }
}
