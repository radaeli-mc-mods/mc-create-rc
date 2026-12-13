package com.radaeli.create_rc.rcu;

import com.radaeli.create_rc.fpv.gps.GpsImpact;
import com.radaeli.create_rc.fpv.gps.GpsModuleItem;
import com.radaeli.create_rc.range.AntennaImpact;
import com.radaeli.create_rc.range.AntennaItem;
import com.radaeli.create_rc.range.RangeSettings;
import com.radaeli.create_rc.registry.ModTags;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The kinds of upgrade an RCU takes, each with a slot of its own and one item at most (PROPOSTA A4). A new kind is a new constant with what it accepts and how it describes its impact, and the
 * container, the menu, the saved data and the RCU home follow from it.
 */
public enum UpgradeType {
    ANTENNA,
    GPS;

    /** The index of this type's slot in the RCU's upgrade container. */
    public int slot() {
        return ordinal();
    }

    /** The type whose slot takes {@code stack}, if it is an upgrade. */
    public static Optional<UpgradeType> of(ItemStack stack) {
        for (UpgradeType type : values()) {
            if (type.accepts(stack)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }

    /** The translation key of the type's name, as the RCU home titles its card. */
    public String translationKey() {
        return "upgrade.create_rc." + name().toLowerCase(Locale.ROOT);
    }

    /** Whether {@code stack} may sit in this type's slot. */
    public boolean accepts(ItemStack stack) {
        return switch (this) {
            case ANTENNA -> stack.is(ModTags.ANTENNAS);
            case GPS -> stack.getItem() instanceof GpsModuleItem;
        };
    }

    /**
     * What {@code installed} does to the installation, or what the empty slot leaves when it is empty. Server side:
     * the values come from the admin's config.
     */
    public List<UpgradeImpact.Line> impact(ItemStack installed, RangeSettings range, int nativeRange) {
        return switch (this) {
            case ANTENNA -> AntennaImpact.describe(
                    installed.getItem() instanceof AntennaItem antenna ? antenna.tier().level() : 0, range, nativeRange);
            case GPS -> GpsImpact.describe(!installed.isEmpty());
        };
    }
}
