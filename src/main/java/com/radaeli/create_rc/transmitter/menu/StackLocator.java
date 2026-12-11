package com.radaeli.create_rc.transmitter.menu;

import com.radaeli.create_rc.transmitter.TransmitterItem;
import com.radaeli.create_rc.transmitter.Transmitters;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Where the transmitter a menu is about is carried. The menu keeps the place, not the stack: both sides look the stack
 * up in the player's own inventory every time, so what the player sees is the stack the server edits, and a menu whose
 * transmitter has left that place closes ({@link TransmitterConfigMenu#stillValid}).
 */
public enum StackLocator {
    MAIN_HAND,
    OFF_HAND,
    /** The chestplate slot or a Curios body slot, whichever {@link Transmitters#worn} finds. */
    WORN;

    private static final StackLocator[] ALL = values();

    /** The stack at this place, or {@link ItemStack#EMPTY}. */
    public ItemStack resolve(Player player) {
        return switch (this) {
            case MAIN_HAND -> player.getItemInHand(InteractionHand.MAIN_HAND);
            case OFF_HAND -> player.getItemInHand(InteractionHand.OFF_HAND);
            case WORN -> Transmitters.worn(player);
        };
    }

    /** The first place the player carries a transmitter, the hands first; or {@code null}. */
    @Nullable
    public static StackLocator find(Player player, boolean handsFirst) {
        if (handsFirst) {
            if (player.getMainHandItem().getItem() instanceof TransmitterItem) {
                return MAIN_HAND;
            }
            if (player.getOffhandItem().getItem() instanceof TransmitterItem) {
                return OFF_HAND;
            }
        }
        return Transmitters.worn(player).isEmpty() ? null : WORN;
    }

    public static StackLocator byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < ALL.length ? ALL[ordinal] : WORN;
    }
}
