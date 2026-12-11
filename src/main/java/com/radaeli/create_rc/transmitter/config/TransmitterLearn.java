package com.radaeli.create_rc.transmitter.config;

import com.radaeli.create_rc.loading.LoadedBlocks;
import com.radaeli.create_rc.permissions.RcuAccessService;
import com.radaeli.create_rc.registry.ModSounds;
import com.radaeli.create_rc.transmitter.TransmitterSignals;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * Learning a Redstone Link (C9, D2 of the post-phase-12 plan): with a transmitter in hand (not worn, not raised) the
 * player right-clicks a Redstone Link. The click is taken on both sides, so Create does not retune the link to the held
 * item and the transmitter is not put on; the server reads the link's frequency pair and sends a
 * {@link ConfigPayloads.LearnOffer}, which opens the choosing screen on the client with the tier's drawing. The control
 * the player picks there comes back as a {@link ConfigPayloads.Learn}, and {@link #learn} writes the link's pair to it
 * on the transmitter in that hand. There is no mode: the player walks freely, and each click on a link is one whole
 * binding.
 *
 * <p>The server decides every {@link #learn}: the hand must still hold a transmitter, the slot must exist on its tier,
 * the link must be within reach and still a link with a frequency, read again then.
 */
public final class TransmitterLearn {
    /** What a learn did. */
    public enum Outcome { LEARNED, NO_TRANSMITTER, UNKNOWN_SLOT, OUT_OF_REACH, NO_LINK, NO_FREQUENCY }

    private TransmitterLearn() {
    }

    /**
     * A right-click with a transmitter in hand on a Redstone Link. Registered with the highest priority, ahead of
     * Create's own handler, which would otherwise set the link's frequency from the held item.
     */
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (TransmitterBindings.tierOf(held) == null
                || !event.getLevel().getBlockState(event.getPos()).is(AllBlocks.REDSTONE_LINK.get())) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getEntity() instanceof ServerPlayer player) {
            offer(player, event.getPos(), event.getHand());
        }
    }

    /** Sends the choosing screen for the link at {@code link}, or tells the player why there is none. */
    public static void offer(ServerPlayer player, BlockPos link, InteractionHand hand) {
        ItemStack transmitter = player.getItemInHand(hand);
        TransmitterTier tier = TransmitterBindings.tierOf(transmitter);
        if (tier == null) {
            return;
        }
        FrequencyPair pair = pairAt(player.serverLevel(), link);
        if (pair == null || pair.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.create_rc.transmitter.learn_failed."
                    + (pair == null ? "no_link" : "no_frequency")), true);
            return;
        }
        PacketDistributor.sendToPlayer(player, new ConfigPayloads.LearnOffer(link.immutable(),
                hand == InteractionHand.MAIN_HAND, tier.ordinal(), pair, TransmitterBindings.of(transmitter)));
    }

    /** The pair of the Redstone Link at {@code pos}, or {@code null} when there is no link there. */
    @Nullable
    public static FrequencyPair pairAt(ServerLevel level, BlockPos pos) {
        if (!(LoadedBlocks.entity(level, pos) instanceof SmartBlockEntity smart)) {
            return null;
        }
        LinkBehaviour behaviour = smart.getBehaviour(LinkBehaviour.TYPE);
        return behaviour == null ? null : FrequencyPair.of(behaviour.getNetworkKey());
    }

    /** Writes the pair of the Redstone Link at {@code link} to {@code slotRef} of the transmitter in {@code hand}. */
    public static Outcome learn(ServerPlayer player, BlockPos link, InteractionHand hand, String slotRef) {
        ItemStack transmitter = player.getItemInHand(hand);
        TransmitterTier tier = TransmitterBindings.tierOf(transmitter);
        if (tier == null) {
            return Outcome.NO_TRANSMITTER;
        }
        ControlLayout layout = ControlLayout.of(tier);
        var slot = layout.slot(slotRef);
        if (slot.isEmpty()) {
            return Outcome.UNKNOWN_SLOT;
        }
        ServerLevel level = player.serverLevel();
        if (!RcuAccessService.withinReach(player, level, link)) {
            return Outcome.OUT_OF_REACH;
        }
        FrequencyPair pair = pairAt(level, link);
        if (pair == null) {
            return Outcome.NO_LINK;
        }
        if (pair.isEmpty()) {
            return Outcome.NO_FREQUENCY;
        }
        TransmitterBindings bindings = TransmitterBindings.of(transmitter);
        TransmitterBindings.store(transmitter, bindings.withPair(layout, slot.get(), pair));
        // The pair that was on the slot may be held down: it stops being driven.
        TransmitterSignals.release(player.server, player.getUUID());
        level.playSound(null, player.blockPosition(), ModSounds.PAIRING_BIND.get(), SoundSource.PLAYERS, 0.5F, 1.4F);
        return Outcome.LEARNED;
    }

    /** {@link #learn} and the action-bar answer the player sees. */
    public static void handle(ServerPlayer player, ConfigPayloads.Learn payload) {
        InteractionHand hand = payload.mainHand() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        Outcome outcome = learn(player, payload.link(), hand, payload.slot());
        player.displayClientMessage(outcome == Outcome.LEARNED
                ? Component.translatable("message.create_rc.transmitter.learned",
                Component.translatable("transmitter.create_rc.slot." + payload.slot()))
                : Component.translatable("message.create_rc.transmitter.learn_failed." + outcome.name().toLowerCase()),
                true);
    }
}
