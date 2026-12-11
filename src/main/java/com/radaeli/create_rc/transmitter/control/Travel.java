package com.radaeli.create_rc.transmitter.control;

/**
 * How far an axis may go. The value of an axis is an integer of at most 15 either way, the strength a Redstone Link
 * carries: {@link #FULL} uses both directions, {@link #POSITIVE} and {@link #NEGATIVE} only one (a trigger).
 */
public enum Travel {
    FULL(-ControlSignals.MAX, ControlSignals.MAX),
    POSITIVE(0, ControlSignals.MAX),
    NEGATIVE(-ControlSignals.MAX, 0);

    private final int min;
    private final int max;

    Travel(int min, int max) {
        this.min = min;
        this.max = max;
    }

    public int min() {
        return min;
    }

    public int max() {
        return max;
    }

    public int clamp(int value) {
        return Math.max(min, Math.min(max, value));
    }

    private static final Travel[] ALL = values();

    public static Travel byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < ALL.length ? ALL[ordinal] : FULL;
    }
}
