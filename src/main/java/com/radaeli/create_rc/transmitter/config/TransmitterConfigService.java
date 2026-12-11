package com.radaeli.create_rc.transmitter.config;

import com.radaeli.create_rc.transmitter.TransmitterItem;
import com.radaeli.create_rc.transmitter.TransmitterSignals;
import com.radaeli.create_rc.transmitter.menu.StackLocator;
import com.radaeli.create_rc.transmitter.menu.TransmitterConfigMenu;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * The server side of configuring a transmitter: opening the menu, and checking every edit payload against it. An edit
 * is applied only when the player has a {@link TransmitterConfigMenu} open whose {@code containerId} is the one the
 * payload carries and whose transmitter is still where it was; anything else is ignored. After an edit the player's
 * held inputs are let go, since the pair a button sent may have changed under it.
 */
public final class TransmitterConfigService {
    private TransmitterConfigService() {
    }

    /** Opens the menu for the transmitter at {@code where}; false when there is none there. */
    public static boolean open(ServerPlayer player, StackLocator where) {
        ItemStack stack = where.resolve(player);
        if (!(stack.getItem() instanceof TransmitterItem item)) {
            return false;
        }
        player.openMenu(new SimpleMenuProvider((id, inventory, ignored) ->
                new TransmitterConfigMenu(id, inventory, where, item.tier()),
                Component.translatable("container.create_rc.transmitter_config")), buffer -> {
            buffer.writeVarInt(where.ordinal());
            buffer.writeVarInt(item.tier().ordinal());
        });
        return true;
    }

    /** The configure key: the worn transmitter's menu. */
    public static void openWorn(ServerPlayer player) {
        if (!open(player, StackLocator.WORN)) {
            player.displayClientMessage(Component.translatable("message.create_rc.transmitter.not_worn"), true);
        }
    }

    /** The open menu {@code containerId} of {@code player}, if it is a valid transmitter menu. */
    @Nullable
    public static TransmitterConfigMenu menuOf(ServerPlayer player, int containerId) {
        if (player.containerMenu instanceof TransmitterConfigMenu menu && menu.containerId == containerId
                && menu.stillValid(player)) {
            return menu;
        }
        return null;
    }

    private static void edit(ServerPlayer player, int containerId, Predicate<ItemStack> change) {
        TransmitterConfigMenu menu = menuOf(player, containerId);
        if (menu != null && change.test(menu.stack())) {
            TransmitterSignals.release(player.server, player.getUUID());
        }
    }

    public static void setFrequency(ServerPlayer player, ConfigPayloads.SetFrequency payload) {
        TransmitterConfigMenu menu = menuOf(player, payload.containerId());
        if (menu == null) {
            return;
        }
        ItemStack carried = menu.getCarried();
        ItemStack ghost = payload.clear() || carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1);
        edit(player, payload.containerId(),
                stack -> TransmitterEdits.setFrequency(stack, payload.slot(), payload.part(), ghost));
    }

    public static void setKey(ServerPlayer player, ConfigPayloads.SetKey payload) {
        edit(player, payload.containerId(), stack -> TransmitterEdits.setKey(stack, payload.slot(), payload.key()));
    }

    public static void swap(ServerPlayer player, ConfigPayloads.Swap payload) {
        edit(player, payload.containerId(), stack -> TransmitterEdits.swap(stack, payload.a(), payload.b()));
    }

    public static void setAxis(ServerPlayer player, ConfigPayloads.SetAxis payload) {
        edit(player, payload.containerId(), stack -> TransmitterEdits.setAxis(stack, payload.axis(), payload.source(),
                payload.gamepadAxis(), payload.travel(), payload.sensitivity(), payload.deadZone(),
                payload.springBack(), payload.springDelayMs()));
    }

    public static void toggle(ServerPlayer player, ConfigPayloads.ToggleButton payload) {
        edit(player, payload.containerId(), stack -> TransmitterEdits.toggle(stack, payload.slot()));
    }

    public static void clear(ServerPlayer player, ConfigPayloads.Clear payload) {
        edit(player, payload.containerId(), stack -> TransmitterEdits.clear(stack, payload.slot()));
    }

    public static void discover(ServerPlayer player, ConfigPayloads.Discover payload) {
        TransmitterConfigMenu menu = menuOf(player, payload.containerId());
        if (menu != null) {
            TransmitterDiscovery.run(player, payload.containerId(), menu.stack());
            TransmitterSignals.release(player.server, player.getUUID());
        }
    }
}
