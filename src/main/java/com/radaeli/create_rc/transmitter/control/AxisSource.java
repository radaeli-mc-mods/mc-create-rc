package com.radaeli.create_rc.transmitter.control;

/**
 * Where an axis reads its value from. {@link Kind#KEYS} uses the axis's two keys (and, with a gamepad plugged in,
 * the gamepad stick of the same position); the mouse kinds use the relative motion of the mouse on one axis; and
 * {@link Kind#GAMEPAD_AXIS} reads the GLFW gamepad axis {@code gamepadAxis} (0 to 5) whatever the position.
 *
 * @param gamepadAxis the GLFW gamepad axis, meaningful only for {@link Kind#GAMEPAD_AXIS}
 */
public record AxisSource(Kind kind, int gamepadAxis) {
    public enum Kind { KEYS, MOUSE_X, MOUSE_Y, GAMEPAD_AXIS }

    public static final int GAMEPAD_AXES = 6;
    public static final AxisSource KEYS = new AxisSource(Kind.KEYS, 0);

    private static final Kind[] KINDS = Kind.values();

    public AxisSource {
        gamepadAxis = Math.max(0, Math.min(GAMEPAD_AXES - 1, gamepadAxis));
    }

    public static AxisSource of(int kindOrdinal, int gamepadAxis) {
        Kind kind = kindOrdinal >= 0 && kindOrdinal < KINDS.length ? KINDS[kindOrdinal] : Kind.KEYS;
        return new AxisSource(kind, kind == Kind.GAMEPAD_AXIS ? gamepadAxis : 0);
    }

    public boolean usesMouse() {
        return kind == Kind.MOUSE_X || kind == Kind.MOUSE_Y;
    }
}
