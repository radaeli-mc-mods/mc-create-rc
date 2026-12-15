package com.radaeli.create_rc.transmitter;

import com.radaeli.create_rc.fpv.stream.RemoteGear;
import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.integration.curios.CuriosTransmitter;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * What both sides read about the transmitter a player wears: the vanilla chestplate slot first, then, with Curios
 * installed, a {@code body} slot. Only one transmitter is read.
 */
public final class Transmitters {
    /** Curios' own body slot, which this mod assigns to players (data/create_rc/curios/entities). */
    public static final String CURIOS_SLOT = "body";

    private Transmitters() {
    }

    public static boolean isTransmitter(ItemStack stack) {
        return stack.getItem() instanceof TransmitterItem;
    }

    /** The transmitter the player wears, or {@link ItemStack#EMPTY}. */
    public static ItemStack worn(Player player) {
        return worn(player, false);
    }

    /** The transmitter to draw on the player: the chestplate slot, or a Curios slot whose rendering is on. */
    public static ItemStack wornVisibly(Player player) {
        return worn(player, true);
    }

    /** The tier of the worn transmitter, or {@code null}. */
    public static TransmitterTier wornTier(Player player) {
        return worn(player).getItem() instanceof TransmitterItem item ? item.tier() : null;
    }

    private static ItemStack worn(Player player, boolean visibleOnly) {
        RemoteGear.Worn copy = RemoteGear.of(player);
        if (copy != null) {
            return copy.transmitter();
        }
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (isTransmitter(chest)) {
            return chest;
        }
        return Integrations.curios() ? CuriosTransmitter.worn(player, visibleOnly) : ItemStack.EMPTY;
    }
}
