package com.radaeli.create_rc.range;

/**
 * Which {@link LinkRange} an antenna tier gives. Pure.
 *
 * <p>An unlimited antenna that may not cross dimensions is a range of {@link Integer#MAX_VALUE} blocks: no real
 * distance exceeds it, and, being measured in blocks, it never reaches another dimension.
 */
public final class AntennaRanges {
    private AntennaRanges() {
    }

    /** The range of an installation whose antenna has {@code level}; {@link LinkRange#NONE} without one. */
    public static LinkRange of(int level, RangeSettings settings) {
        return switch (level) {
            case 1 -> LinkRange.blocks(settings.tier1Blocks());
            case 2 -> LinkRange.blocks(settings.tier2Blocks());
            case 3 -> LinkRange.blocks(settings.tier3Blocks());
            case 4 -> {
                if (!settings.tier4Unlimited()) {
                    yield LinkRange.blocks(settings.tier4Blocks());
                }
                yield settings.unlimitedCrossesDimensions() ? LinkRange.UNLIMITED : LinkRange.blocks(Integer.MAX_VALUE);
            }
            default -> LinkRange.NONE;
        };
    }
}
