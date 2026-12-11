package com.radaeli.create_rc.range;

/**
 * The administrator's range settings (the {@code range} section of the server config), as plain numbers so the
 * tier rules can be tested without a game.
 *
 * @param tier1Blocks               range of the copper antenna
 * @param tier2Blocks               range of the brass antenna
 * @param tier3Blocks               range of the dish antenna
 * @param tier4Unlimited            the aether antenna has no limit; otherwise it reaches {@code tier4Blocks}
 * @param tier4Blocks               range of the aether antenna when it is not unlimited
 * @param degradationZone           the last fraction of a range, 0 to 0.9, where the link degrades before it ends
 * @param unlimitedCrossesDimensions an unlimited antenna also reaches other dimensions
 */
public record RangeSettings(int tier1Blocks, int tier2Blocks, int tier3Blocks, boolean tier4Unlimited,
                            int tier4Blocks, double degradationZone, boolean unlimitedCrossesDimensions) {
    public static final RangeSettings DEFAULTS = new RangeSettings(512, 2048, 4096, true, 16384, 0.30, true);

    public RangeSettings {
        degradationZone = Math.max(0, Math.min(0.9, degradationZone));
    }
}
