package com.radaeli.create_rc.pairing;

import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;
import java.util.UUID;

/**
 * Applies a pairing attempt on the server. The item is read from the player's hand on the server, and
 * the RCU identity is read from the block entity: the client's word is never used. Only the binding
 * component changes; frequencies and the rest of the item's data are left alone.
 */
public final class PairingService {
    private PairingService() {
    }

    /**
     * Pairs the pairable item in {@code hand} with the RCU at {@code pos}, and reports the outcome to the
     * player in the action bar.
     */
    public static PairingRules.Outcome pair(ServerPlayer player, ServerLevel level, BlockPos pos, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        UUID current = PairableItems.boundRcu(stack);

        UUID target = level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit ? unit.rcuId() : null;
        if (RcuRegistry.isRetired(level.getServer(), target)) {
            // The block was merged into another RCU: nothing new is bound to it (D06).
            player.displayClientMessage(Component.translatable("message.create_rc.rcu.retired"), true);
            return PairingRules.Outcome.UNKNOWN_RCU;
        }
        Optional<RcuEntry> entry = target == null ? Optional.empty()
                : PermissionService.entry(level.getServer(), target);
        boolean allowed = entry.isPresent()
                && PermissionService.allowsExternally(player, level, pos)
                && PermissionService.mayUse(entry.get(), player.getUUID());

        PairingRules.Outcome outcome = PairingRules.decide(current, target, entry.isPresent(), allowed);
        if (outcome == PairingRules.Outcome.CREATED || outcome == PairingRules.Outcome.REPLACED) {
            stack.set(ModContent.RCU_BINDING.get(), new RcuBinding(target));
            level.playSound(null, pos, ModSounds.PAIRING_BIND.get(), SoundSource.BLOCKS, 0.45F, 1.0F);
        }
        player.displayClientMessage(feedback(outcome, current, target), true);
        return outcome;
    }

    static String shortId(UUID id) {
        return id.toString().substring(0, 8);
    }

    private static Component feedback(PairingRules.Outcome outcome, UUID previous, UUID target) {
        return switch (outcome) {
            case CREATED -> Component.translatable("message.create_rc.pairing.created", shortId(target));
            case REPLACED -> Component.translatable("message.create_rc.pairing.replaced",
                    shortId(previous), shortId(target));
            case UNCHANGED -> Component.translatable("message.create_rc.pairing.unchanged", shortId(target));
            case DENIED -> Component.translatable("message.create_rc.pairing.denied");
            case UNKNOWN_RCU -> Component.translatable("message.create_rc.pairing.unknown");
        };
    }
}
