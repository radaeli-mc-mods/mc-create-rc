package com.radaeli.create_rc.transmitter;

/**
 * The two sticks of a transmitter as keys drive them for now: each axis is -1, 0 or 1 (WASD for the left stick,
 * the arrow keys for the right). The state travels as one byte, two bits per axis, and every client eases the drawn
 * sticks towards it, so a key press tilts the stick over a few frames instead of snapping it. Pure.
 */
public final class StickInput {
    /** The time constant of the easing, in seconds: about 95% of the way in three of them. */
    public static final float EASE_SECONDS = 0.05F;
    public static final byte CENTRED = 0;

    private StickInput() {
    }

    /** One axis from its two keys; both or neither held gives 0. */
    public static int axis(boolean negative, boolean positive) {
        return (positive ? 1 : 0) - (negative ? 1 : 0);
    }

    /** The four axes, each -1, 0 or 1, in one byte: left x, left y, right x, right y. */
    public static byte pack(int leftX, int leftY, int rightX, int rightY) {
        return (byte) (code(leftX) | code(leftY) << 2 | code(rightX) << 4 | code(rightY) << 6);
    }

    /** The axis {@code index} (0 left x, 1 left y, 2 right x, 3 right y) of a packed state. */
    public static int unpack(byte packed, int index) {
        int bits = (packed >> (index * 2)) & 0b11;
        return bits == 1 ? 1 : bits == 2 ? -1 : 0;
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

    private static int code(int value) {
        return value > 0 ? 1 : value < 0 ? 2 : 0;
    }
}
