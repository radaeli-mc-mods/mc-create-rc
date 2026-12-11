package com.radaeli.create_rc.transmitter.control;

/**
 * The value of one axis driven by keys or by the mouse, in the steps the Aeroworks controls use (PROPOSTA 2): a key
 * does not set the value, it moves it. Pure, so the feel can be tested without a game.
 *
 * <ul>
 *     <li><b>Keys.</b> A press moves the value one step towards that key's end of the travel at once, and while the
 *     key is held it keeps stepping at an interval that shrinks as the sensitivity grows ({@link #stepIntervalMs}).
 *     Holding the key of the other side while the value is on the wrong side re-centres twice as fast.</li>
 *     <li><b>Mouse.</b> Motion is relative: pixels under the dead zone are dropped, the rest add up and every
 *     {@link #PIXELS_PER_STEP} pixels (scaled by the sensitivity) become a step.</li>
 *     <li><b>Spring-back.</b> With it on, once nothing has pushed the axis for {@code springDelayMs} the value walks
 *     back to 0, a step per interval.</li>
 * </ul>
 * Time is milliseconds, passed by the caller, so the same code serves a tick or a frame.
 */
public final class AxisDriver {
    public static final int MIN_SENSITIVITY = 1;
    public static final int MAX_SENSITIVITY = 10;
    public static final int DEFAULT_SENSITIVITY = 5;
    /** Mouse pixels (at the default sensitivity) that make one step. */
    public static final double PIXELS_PER_STEP = 12.0;
    /** Longest the axis waits before it springs back. */
    public static final int MAX_SPRING_DELAY_MS = 2000;
    public static final int DEFAULT_SPRING_DELAY_MS = 120;
    public static final int MAX_DEAD_ZONE = 10;
    public static final int DEFAULT_DEAD_ZONE = 2;

    private int min;
    private int max;
    private int sensitivity;
    private boolean springBack;
    private int springDelayMs;

    private int value;
    private int heldDirection;
    private double stepClock;
    private double idleMs;
    private double mouseResidual;
    private double springClock;

    public AxisDriver(Travel travel, int sensitivity, boolean springBack, int springDelayMs) {
        configure(travel, sensitivity, springBack, springDelayMs);
    }

    /** Takes new settings, keeping the value inside the travel. */
    public void configure(Travel travel, int sensitivity, boolean springBack, int springDelayMs) {
        this.min = travel.min();
        this.max = travel.max();
        this.sensitivity = clampSensitivity(sensitivity);
        this.springBack = springBack;
        this.springDelayMs = Math.max(0, Math.min(MAX_SPRING_DELAY_MS, springDelayMs));
        this.value = Math.max(min, Math.min(max, value));
    }

    public int value() {
        return value;
    }

    public void reset() {
        value = 0;
        heldDirection = 0;
        stepClock = 0;
        idleMs = 0;
        mouseResidual = 0;
        springClock = 0;
    }

    public static int clampSensitivity(int sensitivity) {
        return Math.max(MIN_SENSITIVITY, Math.min(MAX_SENSITIVITY, sensitivity));
    }

    /**
     * How long a held key waits between two steps: 250 ms divided by the sensitivity, never under 10 ms. At the default
     * sensitivity of 5 that is a step every 50 ms, from 0 to 15 in three quarters of a second.
     */
    public static int stepIntervalMs(int sensitivity) {
        return Math.max(10, 250 / clampSensitivity(sensitivity));
    }

    /**
     * Advances by {@code dtMs} with the state of the two keys.
     *
     * @param negativeDown      the negative key is held now
     * @param positiveDown      the positive key is held now
     * @param negativePressed   the negative key went down since the last call, even if it is up again (a quick tap)
     * @param positivePressed   likewise for the positive key
     * @return the new value
     */
    public int keys(boolean negativeDown, boolean positiveDown, boolean negativePressed, boolean positivePressed,
                    int dtMs) {
        int direction = positiveDown == negativeDown ? 0 : positiveDown ? 1 : -1;
        boolean both = positiveDown && negativeDown;
        boolean pushed = false;
        if (direction != 0) {
            if (direction != heldDirection) {
                step(direction, true);
                stepClock = 0;
            } else {
                stepClock += dtMs;
                int interval = intervalToward(direction);
                while (stepClock >= interval) {
                    stepClock -= interval;
                    step(direction, true);
                }
            }
            pushed = true;
        } else {
            stepClock = 0;
            // A tap shorter than the call: the key came and went between two calls, which is still a step.
            if (positivePressed != negativePressed) {
                step(positivePressed ? 1 : -1, true);
                pushed = true;
            } else if (both || positivePressed) {
                pushed = true;
            }
        }
        heldDirection = direction;
        spring(pushed, dtMs);
        return value;
    }

    /**
     * Advances by {@code dtMs} with the mouse motion since the last call on this axis, in pixels (positive towards
     * the positive end).
     *
     * @param deadZone motion of a call under this many pixels (0 to {@link #MAX_DEAD_ZONE}) is dropped
     */
    public int mouse(double deltaPixels, int deadZone, int dtMs) {
        double threshold = Math.max(0, Math.min(MAX_DEAD_ZONE, deadZone));
        boolean moved = deltaPixels != 0.0 && Math.abs(deltaPixels) >= threshold;
        if (moved) {
            mouseResidual += deltaPixels * sensitivity / DEFAULT_SENSITIVITY;
            int steps = (int) (mouseResidual / PIXELS_PER_STEP);
            if (steps != 0) {
                mouseResidual -= steps * PIXELS_PER_STEP;
                nudge(steps);
            }
        }
        spring(moved, dtMs);
        return value;
    }

    /** Moves the value by whole steps, inside the travel. */
    public void nudge(int steps) {
        value = Math.max(min, Math.min(max, value + steps));
    }

    private int intervalToward(int direction) {
        int interval = stepIntervalMs(sensitivity);
        // Going back through the centre from the wrong side is twice as fast.
        return value * direction < 0 ? Math.max(5, interval / 2) : interval;
    }

    private void step(int direction, boolean resetsSpring) {
        value = Math.max(min, Math.min(max, value + direction));
        if (resetsSpring) {
            idleMs = 0;
            springClock = 0;
        }
    }

    private void spring(boolean pushed, int dtMs) {
        if (pushed) {
            idleMs = 0;
            springClock = 0;
            return;
        }
        if (!springBack || value == 0) {
            idleMs = 0;
            springClock = 0;
            return;
        }
        idleMs += dtMs;
        if (idleMs < springDelayMs) {
            return;
        }
        springClock += dtMs;
        int interval = stepIntervalMs(sensitivity);
        while (springClock >= interval && value != 0) {
            springClock -= interval;
            value += value > 0 ? -1 : 1;
        }
    }
}
