package com.radaeli.create_rc.labels;

import com.radaeli.create_rc.client.labels.LabelScreen;
import com.radaeli.create_rc.loading.LoadedBlocks;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.permissions.RcuAccessService;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.registry.ModSounds;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.config.TransmitterLearn;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * The Label Gun: right-clicking a Redstone Link with it opens a dialog with the link's signal and its label
 * ({@link LinkLabelBehaviour}). The server decides every label: the player must still hold the gun, be near a link they
 * may change, and the text is cleaned.
 */
public final class LabelService {
    private static final String PROTOCOL_VERSION = "1";

    /** What writing a label did. */
    public enum Outcome { LABELLED, CLEARED, NO_GUN, OUT_OF_REACH, NOT_ALLOWED, NO_LINK }

    private LabelService() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(CreateRcMod.MOD_ID + "_labels").versioned(PROTOCOL_VERSION);
        registrar.playToClient(LabelPayloads.Offer.TYPE, LabelPayloads.Offer.STREAM_CODEC, (payload, context) -> {
            if (FMLEnvironment.dist.isClient()) {
                context.enqueueWork(() -> LabelScreen.open(payload));
            }
        });
        registrar.playToServer(LabelPayloads.SetLabel.TYPE, LabelPayloads.SetLabel.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                context.enqueueWork(() -> handle(player, payload));
            }
        });
    }

    /** Registered ahead of Create's own handler, which would tune the link to the gun. */
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getItemStack().is(ModContent.LABEL_GUN)
                || !event.getLevel().getBlockState(event.getPos()).is(AllBlocks.REDSTONE_LINK.get())) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player) {
            offer(player, event.getPos());
        }
    }

    private static void offer(ServerPlayer player, BlockPos link) {
        ServerLevel level = player.serverLevel();
        FrequencyPair pair = TransmitterLearn.pairAt(level, link);
        if (pair == null || !mayLabel(player, level, link)) {
            tell(player, pair == null ? Outcome.NO_LINK : Outcome.NOT_ALLOWED);
            return;
        }
        PacketDistributor.sendToPlayer(player, new LabelPayloads.Offer(link.immutable(), pair,
                LinkLabelBehaviour.labelOf(LoadedBlocks.entity(level, link))));
    }

    private static boolean mayLabel(ServerPlayer player, ServerLevel level, BlockPos link) {
        return player.mayBuild() && PermissionService.allowsExternally(player, level, link);
    }

    /** Writes {@code label} on the Redstone Link at {@code link}. */
    public static Outcome label(ServerPlayer player, BlockPos link, String label) {
        if (!player.isHolding(ModContent.LABEL_GUN.get())) {
            return Outcome.NO_GUN;
        }
        ServerLevel level = player.serverLevel();
        if (!RcuAccessService.withinReach(player, level, link)) {
            return Outcome.OUT_OF_REACH;
        }
        LinkLabelBehaviour behaviour = BlockEntityBehaviour.get(LoadedBlocks.entity(level, link), LinkLabelBehaviour.TYPE);
        if (behaviour == null) {
            return Outcome.NO_LINK;
        }
        if (!mayLabel(player, level, link)) {
            return Outcome.NOT_ALLOWED;
        }
        behaviour.setLabel(label);
        level.playSound(null, player.blockPosition(), ModSounds.PAIRING_BIND.get(), SoundSource.PLAYERS, 0.5F, 1.8F);
        return behaviour.label().isEmpty() ? Outcome.CLEARED : Outcome.LABELLED;
    }

    private static void handle(ServerPlayer player, LabelPayloads.SetLabel payload) {
        Outcome outcome = label(player, payload.link(), payload.label());
        if (outcome == Outcome.LABELLED) {
            player.displayClientMessage(Component.translatable("message.create_rc.label.labelled",
                    SignalLabel.clean(payload.label())), true);
        } else {
            tell(player, outcome);
        }
    }

    private static void tell(ServerPlayer player, Outcome outcome) {
        player.displayClientMessage(Component.translatable(switch (outcome) {
            case LABELLED, CLEARED -> "message.create_rc.label.cleared";
            case NO_GUN -> "message.create_rc.label.no_gun";
            case OUT_OF_REACH -> "message.create_rc.label.out_of_reach";
            case NOT_ALLOWED -> "message.create_rc.label.not_allowed";
            case NO_LINK -> "message.create_rc.label.no_link";
        }), true);
    }
}
