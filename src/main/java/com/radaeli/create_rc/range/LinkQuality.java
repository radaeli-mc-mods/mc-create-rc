package com.radaeli.create_rc.range;

/**
 * How good a link is at a given distance, for the HUD and for the out-of-range failsafe. Pure.
 *
 * <p>The quality is 1 until the degradation zone starts (the last fraction of the range), then falls linearly to
 * 0 at the limit. The link is still up at the limit; one step beyond it, it is out of range. An unlimited range
 * has no zone. The bars are 0 out of range, 4 outside the zone and 3 down to 1 inside it, so a link that still
 * holds always shows a bar. The warning starts halfway into the zone.
 *
 * @param inRange the range reaches the target
 * @param quality 0 to 1
 * @param bars    0 to {@link #MAX_BARS}
 * @param warning the link is weak: halfway into the degradation zone or further
 */
public record LinkQuality(boolean inRange, float quality, int bars, boolean warning) {
    public static final int MAX_BARS = 4;
    /** At this quality or below the link is weak. */
    private static final double WEAK_QUALITY = 0.5;

    /** A link that does not reach, or has no range at all. */
    public static final LinkQuality OUT_OF_RANGE = new LinkQuality(false, 0F, 0, false);
    /** A perfect link. */
    public static final LinkQuality FULL = new LinkQuality(true, 1F, MAX_BARS, false);

    /**
     * @param zone the degradation zone as a fraction of the range, clamped to 0..0.9
     */
    public static LinkQuality of(LinkRange range, boolean sameDimension, double distance, double zone) {
        if (!range.reaches(sameDimension, distance)) {
            return OUT_OF_RANGE;
        }
        if (range.isUnlimited()) {
            return FULL;
        }
        double fraction = Math.max(0, Math.min(0.9, zone));
        double limit = range.blocks();
        double zoneStart = limit * (1 - fraction);
        if (fraction <= 0 || distance <= zoneStart) {
            return FULL;
        }
        double quality = Math.max(0, Math.min(1, (limit - distance) / (limit - zoneStart)));
        int bars = Math.max(1, Math.min(MAX_BARS - 1, (int) Math.ceil(quality * (MAX_BARS - 1))));
        return new LinkQuality(true, (float) quality, bars, quality <= WEAK_QUALITY);
    }

    /** The quality as 0..100, for the network. Only a clear link is 100: the receiver reads degradation from it. */
    public int percent() {
        return quality >= 1F ? 100 : Math.min(99, Math.round(quality * 100F));
    }
}
