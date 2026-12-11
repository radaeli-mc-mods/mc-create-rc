package com.radaeli.create_rc.transmitter.config;

import com.radaeli.create_rc.loading.LoadedBlocks;
import com.radaeli.create_rc.permissions.RcuAccessService;
import com.radaeli.create_rc.registry.ModSounds;
import com.radaeli.create_rc.transmitter.TransmitterPoseService;
import com.radaeli.create_rc.transmitter.TransmitterSignals;
import com.radaeli.create_rc.transmitter.Transmitters;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Learn mode (C9), as the Linked Controller has it: with the transmitter raised, the player right-clicks a Redstone
 * Link and then presses a button or pushes an axis; the link's frequency pair is written to that slot. The client
 * does the choosing (see the learn handler in {@code client/transmitter}); the server keeps who is learning and decides
 * every {@link #learn}: the transmitter must be raised and the player learning, the link within reach, and it is the
 * server that reads the link's pair.
 */
public final class TransmitterLearn {
    /** What a learn did. */
    public enum Outcome { LEARNED, NOT_LEARNING, NO_TRANSMITTER, UNKNOWN_SLOT, OUT_OF_REACH, NO_LINK, NO_FREQUENCY }

    private static final Set<UUID> LEARNING = new HashSet<>();

    private TransmitterLearn() {
    }

    /** Starts learn mode; only a raised transmitter can learn. */
    public static boolean start(ServerPlayer player) {
        if (!TransmitterPoseService.isActive(player.getUUID()) || Transmitters.worn(player).isEmpty()) {
            return false;
        }
        LEARNING.add(player.getUUID());
        return true;
    }

    public static void stop(UUID player) {
        LEARNING.remove(player);
    }

    public static boolean isLearning(UUID player) {
        return LEARNING.contains(player);
    }

    public static void clear() {
        LEARNING.clear();
    }

    /** Writes the pair of the Redstone Link at {@code link} to {@code slotRef} of the worn transmitter. */
    public static Outcome learn(ServerPlayer player, BlockPos link, String slotRef) {
        if (!LEARNING.contains(player.getUUID()) || !TransmitterPoseService.isActive(player.getUUID())) {
            return Outcome.NOT_LEARNING;
        }
        ItemStack transmitter = Transmitters.worn(player);
        var tier = TransmitterBindings.tierOf(transmitter);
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
        if (!(LoadedBlocks.entity(level, link) instanceof SmartBlockEntity smart)
                || smart.getBehaviour(LinkBehaviour.TYPE) == null) {
            return Outcome.NO_LINK;
        }
        FrequencyPair pair = FrequencyPair.of(smart.getBehaviour(LinkBehaviour.TYPE).getNetworkKey());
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
    public static void handle(ServerPlayer player, BlockPos link, String slotRef) {
        Outcome outcome = learn(player, link, slotRef);
        if (outcome == Outcome.NOT_LEARNING) {
            return;
        }
        player.displayClientMessage(outcome == Outcome.LEARNED
                ? Component.translatable("message.create_rc.transmitter.learned",
                Component.translatable("transmitter.create_rc.slot." + slotRef))
                : Component.translatable("message.create_rc.transmitter.learn_failed." + outcome.name().toLowerCase()),
                true);
    }
}
