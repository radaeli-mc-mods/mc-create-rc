package com.radaeli.create_rc.range;

/**
 * How much interference covers a live FPV image, from the link's quality. Pure.
 *
 * <p>Nothing while the link is clear. Entering the degradation zone brings a light static at once, which grows with
 * the square of the loss, slowly at first and fast near the limit, until it covers almost all of the image. Beyond
 * the limit there is no image: the signal screen is full static.
 */
public final class SignalNoise {
    /** The share of the image covered as soon as the link degrades. */
    public static final float LIGHT = 0.1F;
    /** The share covered at the very limit of the range. */
    public static final float HEAVY = 0.95F;

    private SignalNoise() {
    }

    /**
     * @param quality the link's quality, 1 outside the degradation zone and 0 at the limit
     * @return 0 to {@link #HEAVY}
     */
    public static float amount(float quality) {
        if (quality >= 1F) {
            return 0F;
        }
        float loss = Math.min(1F, 1F - quality);
        return LIGHT + (HEAVY - LIGHT) * loss * loss;
    }
}
