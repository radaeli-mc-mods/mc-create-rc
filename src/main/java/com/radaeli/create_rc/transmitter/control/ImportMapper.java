package com.radaeli.create_rc.transmitter.control;

import com.radaeli.create_rc.transmitter.TransmitterTier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

/**
 * Where the commands of another controller go on a transmitter (C7, C10, C11). Pure: it works on source numbers and
 * slot ids, the game code moves the frequency pairs.
 *
 * <ul>
 *     <li><b>Linked Controller</b>, six buttons in Create's order W S A D Space Shift: the four directions go to the
 *     left stick, whose keys they are on every tier, and Space and Shift keep their keys on the T1's switches of the same
 *     names or on two face buttons of the T2 and T3.</li>
 *     <li><b>Tweaked Controllers</b>, fifteen buttons and ten axis directions in GLFW's gamepad order: each goes to the
 *     same position of the gamepad. The Guide button, which the layouts have no place for, takes M1 where there
 *     is one. A T1 has only the d-pad, A, B, the shoulders and the left stick; the rest is left out.</li>
 *     <li><b>Linked Typewriter</b>, one entry per GLFW key: first the direction of the left stick or the body button
 *     whose default key is that key, then the free body buttons in order, then the free keypad keys. Each keeps its
 *     original key.</li>
 * </ul>
 * What does not fit is reported by its source number, never dropped silently.
 */
public final class ImportMapper {
    /** Which part of a slot a command lands on. */
    public enum Part { BUTTON, AXIS_POSITIVE, AXIS_NEGATIVE }

    /**
     * A command placed.
     *
     * @param source the number of the command in its origin
     * @param id     the button id or the axis id
     * @param key    the key the slot takes, or {@link KeyRef#NONE} to keep the slot's own
     */
    public record Placement(int source, Part part, String id, KeyRef key) {
        /** The slot reference a payload would use. */
        public String slotRef() {
            return switch (part) {
                case BUTTON -> id;
                case AXIS_POSITIVE -> id + "+";
                case AXIS_NEGATIVE -> id + "-";
            };
        }
    }

    public record Result(List<Placement> placements, List<Integer> leftOut) {
    }

    /** Create's order of the six Linked Controller buttons: W, S, A, D, Space, Shift. */
    public static final int LINKED_BUTTONS = 6;
    private static final int[] LINKED_KEYS = {GlfwKeys.W, GlfwKeys.S, GlfwKeys.A, GlfwKeys.D, GlfwKeys.SPACE,
            GlfwKeys.LEFT_SHIFT};
    /** The buttons Space and Shift go to. */
    private static final String[] LINKED_T1 = {"space", "shift"};
    private static final String[] LINKED_PAD = {"face_down", "face_right"};

    /** Tweaked's layout: buttons are GLFW's 15, then ten axis directions. */
    public static final int TWEAKED_BUTTONS = GlfwKeys.PAD_BUTTONS;
    public static final int TWEAKED_DIRECTIONS = 10;
    public static final int TWEAKED_SOURCES = TWEAKED_BUTTONS + TWEAKED_DIRECTIONS;

    private ImportMapper() {
    }

    /**
     * @param present whether the source {@code i} (0 to 5) has a frequency; the others are not placed nor left out
     */
    public static Result linked(ControlLayout layout, IntPredicate present) {
        List<Placement> placements = new ArrayList<>();
        List<Integer> leftOut = new ArrayList<>();
        String[] ids = layout.tier() == TransmitterTier.BASIC ? LINKED_T1 : LINKED_PAD;
        for (int i = 0; i < LINKED_BUTTONS; i++) {
            if (!present.test(i)) {
                continue;
            }
            Placement placement = i >= 4 ? new Placement(i, Part.BUTTON, ids[i - 4], KeyRef.key(LINKED_KEYS[i]))
                    : leftStick(layout, i, LINKED_KEYS[i]);
            if (placement == null) {
                leftOut.add(i);
            } else {
                placements.add(placement);
            }
        }
        return new Result(placements, leftOut);
    }

    /** The direction of the left stick whose default key is {@code glfwKey}, or {@code null}. */
    private static Placement leftStick(ControlLayout layout, int source, int glfwKey) {
        KeyRef key = KeyRef.key(glfwKey);
        for (ControlLayout.Axis axis : layout.axes()) {
            if (axis.id().startsWith("left_")) {
                if (key.equals(axis.defaultPositive())) {
                    return new Placement(source, Part.AXIS_POSITIVE, axis.id(), key);
                }
                if (key.equals(axis.defaultNegative())) {
                    return new Placement(source, Part.AXIS_NEGATIVE, axis.id(), key);
                }
            }
        }
        return null;
    }

    /**
     * @param present whether source {@code i} has a frequency; buttons are 0 to 14 (GLFW's gamepad button), axis
     *                directions {@code 15 + d} with d from {@link #directionSource}'s order
     */
    public static Result tweaked(ControlLayout layout, IntPredicate present) {
        List<Placement> placements = new ArrayList<>();
        List<Integer> leftOut = new ArrayList<>();
        for (int i = 0; i < TWEAKED_SOURCES; i++) {
            if (!present.test(i)) {
                continue;
            }
            Placement placement = i < TWEAKED_BUTTONS ? tweakedButton(layout, i) : tweakedDirection(layout, i);
            if (placement == null) {
                leftOut.add(i);
            } else {
                placements.add(placement);
            }
        }
        return new Result(placements, leftOut);
    }

    private static Placement tweakedButton(ControlLayout layout, int pad) {
        for (ControlLayout.Button button : layout.buttons()) {
            if (button.gamepadButton() == pad) {
                return new Placement(pad, Part.BUTTON, button.id(), KeyRef.NONE);
            }
        }
        if (pad == GlfwKeys.PAD_GUIDE && layout.button("m1") != null) {
            return new Placement(pad, Part.BUTTON, "m1", KeyRef.NONE);
        }
        return null;
    }

    /**
     * Tweaked's ten directions: the four stick axes, positive then negative each (left X, left Y, right X, right Y,
     * as GLFW reports them, so a positive Y is down), then the two triggers.
     */
    private static Placement tweakedDirection(ControlLayout layout, int source) {
        int direction = source - TWEAKED_BUTTONS;
        int gamepadAxis;
        boolean glfwPositive;
        if (direction < 8) {
            gamepadAxis = direction / 2;
            glfwPositive = direction % 2 == 0;
        } else {
            gamepadAxis = GlfwKeys.PAD_LEFT_TRIGGER + (direction - 8);
            glfwPositive = true;
        }
        for (ControlLayout.Axis axis : layout.axes()) {
            if (axis.gamepadAxis() == gamepadAxis) {
                boolean positive = glfwPositive != axis.gamepadInverted();
                if (!positive && axis.positiveOnly()) {
                    return null;
                }
                return new Placement(source, positive ? Part.AXIS_POSITIVE : Part.AXIS_NEGATIVE, axis.id(), KeyRef.NONE);
            }
        }
        return null;
    }

    /**
     * @param glfwKeys the key of each typewriter entry, in the order they are listed
     * @param isFree   whether a button still has no frequency (the others are not touched)
     */
    public static Result typewriter(ControlLayout layout, int[] glfwKeys, Predicate<String> isFree) {
        int n = glfwKeys.length;
        Placement[] placed = new Placement[n];
        Set<String> taken = new HashSet<>();
        // The stick's direction or the button whose own key is that key.
        for (int i = 0; i < n; i++) {
            placed[i] = leftStick(layout, i, glfwKeys[i]);
            if (placed[i] != null) {
                continue;
            }
            for (ControlLayout.Button button : layout.buttons()) {
                if (!button.keypad() && !taken.contains(button.id()) && button.defaultKey().code() == glfwKeys[i]
                        && button.defaultKey().type() == KeyRef.KEYSYM) {
                    placed[i] = new Placement(i, Part.BUTTON, button.id(), KeyRef.key(glfwKeys[i]));
                    taken.add(button.id());
                    break;
                }
            }
        }
        // Then the free body buttons, then the free keypad keys, each in layout order.
        for (int pass = 0; pass < 2; pass++) {
            boolean keypad = pass == 1;
            int next = 0;
            List<ControlLayout.Button> buttons = layout.buttons();
            for (int i = 0; i < n; i++) {
                if (placed[i] != null) {
                    continue;
                }
                while (next < buttons.size()
                        && (buttons.get(next).keypad() != keypad || taken.contains(buttons.get(next).id())
                        || !isFree.test(buttons.get(next).id()))) {
                    next++;
                }
                if (next >= buttons.size()) {
                    break;
                }
                ControlLayout.Button button = buttons.get(next++);
                placed[i] = new Placement(i, Part.BUTTON, button.id(), KeyRef.key(glfwKeys[i]));
                taken.add(button.id());
            }
        }
        List<Placement> placements = new ArrayList<>();
        List<Integer> leftOut = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (placed[i] == null) {
                leftOut.add(i);
            } else {
                placements.add(placed[i]);
            }
        }
        return new Result(placements, leftOut);
    }
}
