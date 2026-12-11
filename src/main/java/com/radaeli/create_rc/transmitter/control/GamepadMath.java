package com.radaeli.create_rc.transmitter.control;

/**
 * Turns a GLFW gamepad axis (-1 to 1) into an axis value (-15 to 15): a dead zone around the centre, a linear remap of
 * what is outside it back to the full range, the sensitivity as a gain, and the travel as the limit. Pure.
 */
public final class GamepadMath {
    /** The smallest dead zone, whatever the setting says: sticks never rest at exactly 0. */
    public static final float MIN_DEAD_ZONE = 0.1F;

    private GamepadMath() {
    }

    /** The dead zone of a setting of 0 to 10: {@code max(0.1, setting / 20)}, so up to a half. */
    public static float deadZone(int setting) {
        return Math.max(MIN_DEAD_ZONE, Math.max(0, Math.min(AxisDriver.MAX_DEAD_ZONE, setting)) / 20F);
    }

    /** A trigger rests at -1 and is fully pulled at 1; this is 0 to 1. */
    public static float trigger(float raw) {
        return Math.max(0F, Math.min(1F, (raw + 1F) / 2F));
    }

    /**
     * @param raw         the axis as the pad reports it, -1 to 1 (0 to 1 for a trigger, see {@link #trigger})
     * @param deadSetting the dead zone setting
     * @param sensitivity the gain: 5 is 1, 10 is 2
     * @param travel      the limit
     */
    public static int value(float raw, int deadSetting, int sensitivity, Travel travel) {
        float dead = deadZone(deadSetting);
        float magnitude = Math.abs(raw);
        if (magnitude <= dead) {
            return 0;
        }
        float remapped = (magnitude - dead) / (1F - dead);
        float gain = AxisDriver.clampSensitivity(sensitivity) / (float) AxisDriver.DEFAULT_SENSITIVITY;
        float scaled = Math.min(1F, remapped * gain) * ControlSignals.MAX;
        int value = Math.round(Math.copySign(scaled, raw));
        return travel.clamp(value);
    }
}
