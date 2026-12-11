package com.radaeli.create_rc.transmitter.upgrade;

import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;

/**
 * What a tier upgrade does to the item (C5): the new transmitter takes everything the old one carried. Its bindings
 * are mapped to the new tier ({@link TransmitterBindings#upgraded}: every command keeps its part of the controller
 * and the keys the player chose), and every other component goes along as it was: the RCU it is bound to (so the
 * player does not pair again), a custom name, and whatever other mods put on the item. Kept apart from the recipe so
 * a test can run it on any two stacks.
 */
public final class TransmitterUpgrades {
    private TransmitterUpgrades() {
    }

    /**
     * The transmitter in the grid that {@code result} replaces: the first one of a lower tier than the result's, or
     * {@link ItemStack#EMPTY} when the grid has none.
     */
    public static ItemStack source(CraftingInput input, ItemStack result) {
        TransmitterTier to = TransmitterBindings.tierOf(result);
        if (to == null) {
            return ItemStack.EMPTY;
        }
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            TransmitterTier from = TransmitterBindings.tierOf(stack);
            if (from != null && from.ordinal() < to.ordinal()) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** {@code fresh}, a new transmitter of the higher tier, with everything {@code old} carried. */
    public static ItemStack carry(ItemStack old, ItemStack fresh) {
        TransmitterTier from = TransmitterBindings.tierOf(old);
        TransmitterTier to = TransmitterBindings.tierOf(fresh);
        if (from == null || to == null) {
            return fresh;
        }
        ItemStack result = fresh.copy();
        result.applyComponents(old.getComponentsPatch());
        // The patch brought the old bindings along; they only mean something on the old tier.
        TransmitterBindings.store(result, TransmitterBindings.of(old).upgraded(from, to));
        return result;
    }
}
