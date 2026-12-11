package com.radaeli.create_rc.range;

import org.jetbrains.annotations.Nullable;

/**
 * The four antennas an RCU can carry (PROPOSTA-ALCANCE-E-CONTROLE 4.1). The number is what the installation
 * index stores ({@code 0} means no antenna), and what the RCU block state shows. Pure.
 */
public enum AntennaTier {
    COPPER(1, "copper_antenna"),
    BRASS(2, "brass_antenna"),
    DISH(3, "dish_antenna"),
    AETHER(4, "aether_antenna");

    private final int level;
    private final String itemId;

    AntennaTier(int level, String itemId) {
        this.level = level;
        this.itemId = itemId;
    }

    /** 1 to 4. */
    public int level() {
        return level;
    }

    /** The path of the antenna item in this mod's namespace. */
    public String itemId() {
        return itemId;
    }

    /** The tier of a stored level, or {@code null} for 0 (no antenna) and anything unknown. */
    @Nullable
    public static AntennaTier ofLevel(int level) {
        for (AntennaTier tier : values()) {
            if (tier.level == level) {
                return tier;
            }
        }
        return null;
    }
}
