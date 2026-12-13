package com.radaeli.create_rc.rcu;

import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.permissions.RcuAccess;
import com.radaeli.create_rc.permissions.RcuAccessService;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * The two ways a player changes an RCU's upgrades: the upgrades menu, opened from the RCU home, and an upgrade
 * installed straight from the hand. Both ask for the same permission as configuring the RCU (the owner, or an
 * operator), and both are decided on the server.
 */
public final class RcuUpgradeService {
    private RcuUpgradeService() {
    }

    /** Whether {@code player} may change the upgrades of an RCU owned by {@code owner}. */
    static boolean mayChange(ServerPlayer player, UUID owner) {
        return RcuAccess.mayConfigure(owner, player.getUUID(), player.hasPermissions(Commands.LEVEL_GAMEMASTERS));
    }

    /** Opens the upgrades menu of the installation {@code rcuId} for {@code player}. */
    public static boolean open(ServerPlayer player, UUID rcuId) {
        MinecraftServer server = player.server;
        Optional<RcuEntry> entry = PermissionService.entry(server, RcuRegistry.resolve(server, rcuId));
        if (entry.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.create_rc.session.unknown_rcu"), true);
            return false;
        }
        ServerLevel level = RcuRegistry.levelOf(server, entry.get());
        BlockPos pos = RcuRegistry.blockPosOf(entry.get());
        RemoteControlUnitBlockEntity unit = level == null ? null : RcuRegistry.unitAt(level, pos);
        if (unit == null) {
            player.displayClientMessage(Component.translatable("command.create_rc.access.no_unit", pos.toShortString()), true);
            return false;
        }
        if (player.level() != level || !RcuAccessService.withinReach(player, level, pos)) {
            player.displayClientMessage(Component.translatable("command.create_rc.access.out_of_reach", pos.toShortString()), true);
            return false;
        }
        if (!mayChange(player, entry.get().owner())) {
            player.displayClientMessage(Component.translatable("command.create_rc.access.no_permission"), true);
            return false;
        }
        UUID id = entry.get().id();
        player.openMenu(new SimpleMenuProvider((menuId, inventory, ignored) -> new RcuUpgradesMenu(menuId, inventory, unit, id),
                Component.translatable("container.create_rc.rcu_upgrades")), buffer -> {
            buffer.writeBlockPos(pos);
            buffer.writeUUID(id);
        });
        // The menu's report of what the upgrades do comes from the server's config, in a refresh of the home's data.
        RcuAccessService.sendRefresh(player, entry.get(), unit);
        return true;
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
