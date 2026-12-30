package com.radaeli.create_rc.fpv.goggles;

/**
 * How the FPV Goggles move between their rest position, pushed up on the forehead, and the piloting position in
 * front of the eyes. Each motion is a pure timeline, in ticks, sampled the same way on every client: in third
 * person (the arm and the hinge) and in first person (the arm and the screen that comes down with the goggles).
 *
 * <ul>
 *     <li>{@link #LOWER}: the free hand reaches the goggles, lifts them a little off the forehead, brings them down
 *     over the eyes, and goes back.</li>
 *     <li>{@link #RAISE}: the reverse, from the eyes to the forehead.</li>
 *     <li>{@link #RAISE_FORCED}: the session ended without the player asking; the goggles go up by themselves,
 *     no arm.</li>
 *     <li>{@link #TAP}: the server refused to start a view; the hand touches the goggles and goes back, with a
 *     small nudge of the hinge, and the goggles stay up.</li>
 *     <li>{@link #SET_DOWN} and {@link #SET_UP}: no animation, for players seen after the motion happened.</li>
 *     <li>{@link #PUT_ON_RIGHT} and {@link #PUT_ON_LEFT}: put on from that hand. Both arms and the strap move, which
 *     {@link GogglesPutOn} samples; the goggles end at rest on the forehead.</li>
 * </ul>
 *
 * <p>Sampled values: {@code hinge} 0 at rest and 1 over the eyes (slightly below 0 when lifted off the forehead),
 * {@code reach} how far the arm left its own pose for the goggles (0 to 1), {@code curtain} how much of the
 * screen the goggles cover in first person (0 to 1). Pure: no Minecraft classes.
 */
public enum GogglesMotion {
    LOWER(22F, 14F),
    RAISE(17F, 11F),
    RAISE_FORCED(7F, 7F),
    TAP(16F, 7F),
    SET_DOWN(0F, -1F),
    SET_UP(0F, -1F),
    PUT_ON_RIGHT(GogglesPutOn.LENGTH, GogglesPutOn.STRAP_ON_TICK),
    PUT_ON_LEFT(GogglesPutOn.LENGTH, GogglesPutOn.STRAP_ON_TICK);

    /** The lowering waits here, the hand on the goggles, until the server answers the key (client prediction). */
    public static final float GRAB_TICK = 8F;
    /** A refused start turns into a tap from here on: the shared reach is over. */
    public static final float TOUCH_TICK = 6F;
    /** How far the hand lifts the goggles off the forehead before bringing them down, in hinge units. */
    public static final float UNLATCH = 0.06F;
    /** How far the tap nudges the hinge down. */
    public static final float NUDGE = 0.1F;

    private final float length;
    private final float lockTick;

    GogglesMotion(float length, float lockTick) {
        this.length = length;
        this.lockTick = lockTick;
    }

    /** Duration in ticks; 0 for the motions without animation. */
    public float length() {
        return length;
    }

    /** Whether the motion plays an animation at all. */
    public boolean animated() {
        return length > 0F;
    }

    /** Whether the goggles end over the eyes. */
    public boolean endsDown() {
        return this == LOWER || this == SET_DOWN;
    }

    /** Whether the goggles are being put on from the hand, posed by {@link GogglesPutOn}. */
    public boolean putsOn() {
        return this == PUT_ON_RIGHT || this == PUT_ON_LEFT;
    }

    /** Whether the motion takes the goggles up from the eyes. */
    public boolean raises() {
        return this == RAISE || this == RAISE_FORCED;
    }

    /** When the goggles click into their new position (or the tap lands), for the sound; negative for none. */
    public float lockTick() {
        return lockTick;
    }

    /** The pose at {@code ticks} since the motion started; clamped to the motion's length. */
    public Frame sample(float ticks) {
        float t = Math.max(0F, Math.min(ticks, length));
        float hinge;
        float reach;
        switch (this) {
            case LOWER -> {
                reach = t < 6F ? ease(t / 6F) : t < 16F ? 1F : 1F - ease((t - 16F) / 6F);
                if (t < 6F) {
                    hinge = 0F;
                } else if (t < GRAB_TICK) {
                    hinge = -UNLATCH * (float) Math.sin(Math.PI * (t - 6F) / 2F);
                } else if (t < 14F) {
                    hinge = ease((t - GRAB_TICK) / 6F);
                } else {
                    hinge = 1F;
                }
            }
            case RAISE -> {
                reach = t < 5F ? ease(t / 5F) : t < 11F ? 1F : 1F - ease((t - 11F) / 6F);
                hinge = t < 5F ? 1F : t < 11F ? 1F - ease((t - 5F) / 6F) : 0F;
            }
            case RAISE_FORCED -> {
                reach = 0F;
                hinge = 1F - ease(t / 7F);
            }
            case TAP -> {
                reach = t < 6F ? ease(t / 6F) : t < 10F ? 1F : 1F - ease((t - 10F) / 6F);
                hinge = t >= 6F && t < 10F ? NUDGE * (float) Math.sin(Math.PI * (t - 6F) / 4F) : 0F;
            }
            case SET_DOWN -> {
                reach = 0F;
                hinge = 1F;
            }
            default -> {
                reach = 0F;
                hinge = 0F;
            }
        }
        return new Frame(hinge, reach, curtain(hinge));
    }

    /**
     * The earliest time at which this raising motion has the hinge at {@code hinge} or below, so a raise that
     * interrupts another motion carries on from where the goggles are instead of jumping. 0 for any other motion.
     */
    public float timeAtHinge(float hinge) {
        if (!raises()) {
            return 0F;
        }
        float low = 0F;
        float high = length;
        for (int i = 0; i < 24; i++) {
            float mid = (low + high) / 2F;
            if (sample(mid).hinge() <= hinge) {
                high = mid;
            } else {
                low = mid;
            }
        }
        return high;
    }

    /** How much of the screen the goggles cover in first person, from the hinge. */
    public static float curtain(float hinge) {
        if (hinge <= 0F) {
            return 0F;
        }
        if (hinge >= 1F) {
            return 1F;
        }
        return (float) Math.pow(hinge, 1.5);
    }

    /** Cubic ease in and out on [0, 1]. */
    static float ease(float x) {
        float v = Math.max(0F, Math.min(1F, x));
        return v < 0.5F ? 4F * v * v * v : 1F - (float) Math.pow(-2F * v + 2F, 3) / 2F;
    }

    /** One sampled pose. */
    public record Frame(float hinge, float reach, float curtain) {
        public static final Frame UP = new Frame(0F, 0F, 0F);
        public static final Frame DOWN = new Frame(1F, 0F, 1F);
    }
}
