package com.radaeli.create_rc.fpv;

/**
 * How many failures something may survive before it is given up on, so that a retry cannot loop for ever. Plain
 * counting, free of game types.
 */
public final class FailureBudget {
    private final int allowed;
    private int failures;

    public FailureBudget(int allowed) {
        this.allowed = Math.max(0, allowed);
    }

    /** Counts one failure. Returns whether there have now been more than allowed. */
    public boolean fail() {
        if (failures <= allowed) {
            failures++;
        }
        return failures > allowed;
    }

    /** A success: the failures before it are forgiven. */
    public void reset() {
        failures = 0;
    }
}
