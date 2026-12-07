package com.radaeli.create_rc.fpv.camera;

/**
 * Field of view steps (PRD 9.4): a camera keeps a default, and a player may override it while observing, in
 * fixed steps. An override is a setting, not a zoom: it changes in whole steps, with no animation.
 */
public final class FovSteps {
    public static final int MIN = 30;
    public static final int MAX = 110;
    public static final int DEFAULT = 70;
    public static final int STEP = 5;

    private FovSteps() {
    }

    public static int clamp(int fov) {
        return Math.max(MIN, Math.min(MAX, fov));
    }

    /** {@code current} moved by {@code steps} whole steps, snapped to the step grid and kept in range. */
    public static int step(int current, int steps) {
        int value = clamp(current);
        if (steps == 0) {
            return value;
        }
        // From a value off the grid, the first step lands on the grid line in that direction.
        int base = steps > 0 ? Math.floorDiv(value, STEP) * STEP : -Math.floorDiv(-value, STEP) * STEP;
        return clamp(base + steps * STEP);
    }

    /** The field of view a player sees: their override for this camera, or the camera's own. */
    public static int effective(int cameraDefault, Integer override) {
        return clamp(override == null ? cameraDefault : override);
    }
}
