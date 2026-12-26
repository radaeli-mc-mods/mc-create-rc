package com.radaeli.create_rc.rcu;

import com.radaeli.create_rc.permissions.RcuAccess;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Who may change an RCU's upgrades, and installing one straight from the hand; the other way is the RCU's own screen
 * ({@link RcuMenu}). Both ask for the same permission as configuring the RCU (the owner, or an operator), and both
 * are decided on the server.
 */
public final class RcuUpgradeService {
    private RcuUpgradeService() {
    }

    /** Whether {@code player} may change the upgrades of an RCU owned by {@code owner}. */
    static boolean mayChange(ServerPlayer player, UUID owner) {
        return RcuAccess.mayConfigure(owner, player.getUUID(), player.hasPermissions(Commands.LEVEL_GAMEMASTERS));
    }

    /**
     * Installs the upgrade in {@code hand} into its slot of the RCU. One already there goes to the player (the hand,
     * if it is empty now, otherwise the inventory), so nothing is lost.
     */
    public static boolean install(ServerPlayer player, ServerLevel level, BlockPos pos,
                                  RemoteControlUnitBlockEntity unit, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        Optional<UpgradeType> type = UpgradeType.of(held);
        if (type.isEmpty()) {
            return false;
        }
        if (!mayChange(player, unit.owner())) {
            player.displayClientMessage(Component.translatable("command.create_rc.access.no_permission"), true);
            return false;
        }
        RcuUpgradeContainer upgrades = unit.upgrades();
        int slot = type.get().slot();
        ItemStack previous = upgrades.getItem(slot);
        if (ItemStack.isSameItemSameComponents(previous, held)) {
            player.displayClientMessage(Component.translatable(
                    "message.create_rc.rcu." + type.get().name().toLowerCase(Locale.ROOT) + "_same"), true);
            return false;
        }
        ItemStack installed = held.copyWithCount(1);
        held.consume(1, player);
        upgrades.setItem(slot, installed);
        if (!previous.isEmpty()) {
            if (held.isEmpty()) {
                player.setItemInHand(hand, previous);
            } else {
                player.getInventory().placeItemBackInInventory(previous);
            }
        }
        level.playSound(null, pos, SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, 1.0F, 1.2F);
        return true;
    }
}
