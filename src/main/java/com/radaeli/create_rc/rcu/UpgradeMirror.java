package com.radaeli.create_rc.rcu;

/**
 * What the server index copies of an RCU's upgrades, so their effect can be read while the block is not loaded.
 *
 * @param antennaTier the level (1 to 4) of the antenna, or 0 without one
 * @param gps         a GPS module is installed
 */
public record UpgradeMirror(int antennaTier, boolean gps) {
    public static final UpgradeMirror NONE = new UpgradeMirror(0, false);

    public UpgradeMirror {
        antennaTier = Math.max(0, antennaTier);
    }
}
