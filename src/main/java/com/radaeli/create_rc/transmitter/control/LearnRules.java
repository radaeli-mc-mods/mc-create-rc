package com.radaeli.create_rc.transmitter.control;

/**
 * The learn mode (C9) waits for the player to press a button or push an axis; an axis counts once it is past half
 * its travel, so a drifting stick or a touched key does not learn by accident. Pure.
 */
public final class LearnRules {
    /** An axis value from which it counts: more than half of 15. */
    public static final int AXIS_THRESHOLD = 8;

    private LearnRules() {
    }

    /** 1 or -1 for an axis past the threshold in that direction, 0 otherwise. */
    public static int direction(int axisValue) {
        return axisValue >= AXIS_THRESHOLD ? 1 : axisValue <= -AXIS_THRESHOLD ? -1 : 0;
    }

    /**
     * The first button that is down now and was not before, or -1. Several in the same instant: the lowest index.
     */
    public static int newButton(long before, long now) {
        long fresh = now & ~before;
        return fresh == 0L ? -1 : Long.numberOfTrailingZeros(fresh);
    }
}
