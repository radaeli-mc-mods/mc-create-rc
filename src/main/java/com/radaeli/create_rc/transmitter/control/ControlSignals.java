package com.radaeli.create_rc.transmitter.control;

import java.util.Map;

/**
 * The arithmetic between what the transmitter reads and what a Redstone Link carries. Pure.
 *
 * <p>Every button is one bit of a {@code long} (the T3 has 22 body buttons and 40 keypad keys, 62 in all), every
 * axis an integer of -15 to 15. An axis drives two frequency pairs, one for each direction, each with the strength of
 * the value in that direction (decision C4): 7 is 7 on the positive pair and 0 on the negative one, -4 is 0 and 4.
 */
public final class ControlSignals {
    public static final int MAX = 15;
    /** The most buttons a mask can carry. */
    public static final int MAX_BUTTONS = 63;

    private ControlSignals() {
    }

    /** The strength on the positive pair of an axis with this value. */
    public static int positive(int value) {
        return Math.max(0, Math.min(MAX, value));
    }

    /** The strength on the negative pair of an axis with this value. */
    public static int negative(int value) {
        return Math.max(0, Math.min(MAX, -value));
    }

    public static int clampAxis(int value) {
        return Math.max(-MAX, Math.min(MAX, value));
    }

    public static boolean bit(long mask, int index) {
        return index >= 0 && index < 64 && (mask >>> index & 1L) != 0L;
    }

    public static long with(long mask, int index, boolean on) {
        if (index < 0 || index >= MAX_BUTTONS) {
            return mask;
        }
        return on ? mask | 1L << index : mask & ~(1L << index);
    }

    /** The mask with only the first {@code count} bits kept: a server drops what a tier does not have. */
    public static long limit(long mask, int count) {
        return count >= MAX_BUTTONS ? mask & (1L << MAX_BUTTONS) - 1L : mask & (1L << count) - 1L;
    }

    /** Records {@code strength} for {@code key}, keeping the stronger when two slots share a frequency. */
    public static <K> void merge(Map<K, Integer> strengths, K key, int strength) {
        strengths.merge(key, strength, Math::max);
    }
}
