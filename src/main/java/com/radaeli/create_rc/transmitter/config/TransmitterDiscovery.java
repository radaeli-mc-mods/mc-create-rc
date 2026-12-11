package com.radaeli.create_rc.transmitter.config;

import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.range.RemoteReach;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.DiscoveryRules;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Discovery (C8): the transmitter assembles itself from the vehicle. The listening Redstone Links on the bound RCU's
 * sublevel give their frequency pairs; those the transmitter does not send yet go to its free buttons in layout order
 * (the body first, then the keypad), and the player only organises them. Create does not say whether a receiver is
 * used as a button or as an axis, so all of them arrive as buttons.
 */
public final class TransmitterDiscovery {
    /** What a discovery did. */
    public record Outcome(int found, int added, int alreadyBound, int notFit) {
        public static final Outcome NOTHING = new Outcome(0, 0, 0, 0);
    }

    private TransmitterDiscovery() {
    }

    /** Runs a discovery for {@code player}'s {@code transmitter}, which is changed in place, and reports it. */
    public static void run(ServerPlayer player, int containerId, ItemStack transmitter) {
        UUID bound = RcuRegistry.resolve(player.server, PairableItems.boundRcu(transmitter));
        if (bound == null) {
            player.displayClientMessage(Component.translatable("message.create_rc.transmitter.unbound"), true);
            return;
        }
        boolean allowed = PermissionService.entry(player.server, bound)
                .map(entry -> PermissionService.mayUse(entry, player.getUUID())).orElse(false);
        if (!allowed) {
            player.displayClientMessage(Component.translatable("message.create_rc.pairing.denied"), true);
            return;
        }
        Outcome outcome = apply(transmitter, RemoteReach.receiverPairs(player.server, bound).stream()
                .map(FrequencyPair::of).filter(pair -> !pair.isEmpty()).toList());
        PacketDistributor.sendToPlayer(player, new ConfigPayloads.DiscoveryResult(containerId, outcome.found(),
                outcome.added(), outcome.alreadyBound(), outcome.notFit()));
        player.displayClientMessage(Component.translatable("message.create_rc.transmitter.discovered",
                outcome.added(), outcome.found()), true);
    }

    /** Puts {@code found} on the free buttons of {@code transmitter}; the part of discovery that needs no world. */
    public static Outcome apply(ItemStack transmitter, List<FrequencyPair> found) {
        var tier = TransmitterBindings.tierOf(transmitter);
        if (tier == null) {
            return Outcome.NOTHING;
        }
        ControlLayout layout = ControlLayout.of(tier);
        TransmitterBindings bindings = TransmitterBindings.of(transmitter);
        final TransmitterBindings before = bindings;
        DiscoveryRules.Result<FrequencyPair> result = DiscoveryRules.assign(new ArrayList<>(found),
                pair -> before.hasPair(layout, pair), bindings.freeButtons(layout));
        for (DiscoveryRules.Assignment<FrequencyPair> assignment : result.assignments()) {
            bindings = bindings.withPair(layout, new ControlLayout.Slot(ControlLayout.SlotKind.BUTTON,
                    assignment.buttonId()), assignment.pair());
        }
        TransmitterBindings.store(transmitter, bindings);
        int distinct = (int) found.stream().distinct().count();
        return new Outcome(distinct, result.added(), result.alreadyBound(), result.notFit());
    }
}
