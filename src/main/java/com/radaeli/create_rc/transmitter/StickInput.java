package com.radaeli.create_rc.transmitter;

/**
 * The easing of what a transmitter draws: every client moves a drawn stick, trigger or key towards the value the
 * player's client reported, so a key press tilts the stick over a few frames instead of snapping it. Pure.
 */
public final class StickInput {
    /** The time constant of the easing, in seconds: about 95% of the way in three of them. */
    public static final float EASE_SECONDS = 0.05F;

    private StickInput() {
    }

    /** Moves {@code current} towards {@code target} over {@code seconds}, exponentially. */
    public static float approach(float current, float target, float seconds) {
        if (seconds <= 0F) {
            return current;
        }
        float amount = 1F - (float) Math.exp(-seconds / EASE_SECONDS);
        float next = current + (target - current) * amount;
        return Math.abs(target - next) < 1.0E-3F ? target : next;
    }
}
