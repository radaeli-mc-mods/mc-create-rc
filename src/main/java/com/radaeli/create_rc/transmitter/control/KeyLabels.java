package com.radaeli.create_rc.transmitter.control;

import java.util.Locale;

/**
 * The few characters that stand for an input on a control of the flat transmitter drawing, where a key's full name does
 * not fit. Keys whose name is long have a fixed abbreviation by GLFW code; the others keep the name the client gives
 * them, which follows the keyboard layout. Pure: no Minecraft classes.
 */
public final class KeyLabels {
    private static final int MAX_LENGTH = 3;
    private static final int F1 = 290;
    private static final int F25 = 314;
    private static final int KEYPAD_0 = 320;
    private static final int KEYPAD_9 = 329;

    private KeyLabels() {
    }

    /** The label of {@code key}, {@code displayName} being what the client calls it; empty for no key. */
    public static String shortName(KeyRef key, String displayName) {
        if (key == null || key.isNone()) {
            return "";
        }
        if (key.type() == KeyRef.MOUSE) {
            return switch (key.code()) {
                case 0 -> "LMB";
                case 1 -> "RMB";
                case 2 -> "MMB";
                default -> "M" + (key.code() + 1);
            };
        }
        if (key.type() == KeyRef.KEYSYM) {
            String fixed = fixed(key.code());
            if (fixed != null) {
                return fixed;
            }
        }
        String name = displayName.strip().toUpperCase(Locale.ROOT);
        return name.length() <= MAX_LENGTH ? name : name.substring(0, MAX_LENGTH);
    }

    /**
     * The label of a direction of an axis that reads {@code source} instead of keys: the mouse direction that pushes it,
     * or {@code PAD} for a gamepad stick. Empty for {@link AxisSource.Kind#KEYS}, which shows the direction's key.
     */
    public static String sourceName(AxisSource source, boolean positive) {
        return switch (source.kind()) {
            case KEYS -> "";
            case MOUSE_X, MOUSE_Y -> "M" + mouseArrow(source, positive);
            case GAMEPAD_AXIS -> "PAD";
        };
    }

    /** Where the mouse moves to push this direction of a mouse axis: up is the + of the vertical one. */
    public static String mouseArrow(AxisSource source, boolean positive) {
        return switch (source.kind()) {
            case MOUSE_X -> positive ? "→" : "←";
            case MOUSE_Y -> positive ? "↑" : "↓";
            default -> "";
        };
    }

    private static String fixed(int code) {
        if (code >= F1 && code <= F25) {
            return "F" + (code - F1 + 1);
        }
        if (code >= KEYPAD_0 && code <= KEYPAD_9) {
            return "N" + (code - KEYPAD_0);
        }
        return switch (code) {
            case GlfwKeys.SPACE -> "SPC";
            case 256 -> "ESC";
            case GlfwKeys.ENTER -> "ENT";
            case 258 -> "TAB";
            case GlfwKeys.BACKSPACE -> "BSP";
            case 260 -> "INS";
            case 261 -> "DEL";
            case GlfwKeys.RIGHT -> "→";
            case GlfwKeys.LEFT -> "←";
            case GlfwKeys.DOWN -> "↓";
            case GlfwKeys.UP -> "↑";
            case 266 -> "PGU";
            case 267 -> "PGD";
            case 268 -> "HOM";
            case 269 -> "END";
            case 280 -> "CAP";
            case 281 -> "SCR";
            case 282 -> "NUM";
            case 283 -> "PRT";
            case 284 -> "PSE";
            case 330 -> "N.";
            case 331 -> "N/";
            case 332 -> "N*";
            case 333 -> "N-";
            case 334 -> "N+";
            case 335 -> "NEN";
            case 336 -> "N=";
            case GlfwKeys.LEFT_SHIFT -> "LSH";
            case GlfwKeys.LEFT_CONTROL -> "LCT";
            case 342 -> "LAL";
            case 343 -> "LWN";
            case 344 -> "RSH";
            case 345 -> "RCT";
            case 346 -> "RAL";
            case 347 -> "RWN";
            case 348 -> "MNU";
            default -> null;
        };
    }
}
