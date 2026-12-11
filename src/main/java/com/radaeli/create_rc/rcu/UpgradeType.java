package com.radaeli.create_rc.rcu;

import com.radaeli.create_rc.registry.ModTags;
import net.minecraft.world.item.ItemStack;

/**
 * The kinds of upgrade an RCU takes, each with a slot of its own and one item at most (PROPOSTA A4). Only the
 * antenna exists now; a new kind is a new constant, and the container, the menu and the saved data follow from it.
 */
public enum UpgradeType {
    ANTENNA;

    /** The index of this type's slot in the RCU's upgrade container. */
    public int slot() {
        return ordinal();
    }

    /** Whether {@code stack} may sit in this type's slot. */
    public boolean accepts(ItemStack stack) {
        return switch (this) {
            case ANTENNA -> stack.is(ModTags.ANTENNAS);
        };
    }
}
