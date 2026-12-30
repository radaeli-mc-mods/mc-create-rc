package com.radaeli.create_rc.transmitter.control;

import com.radaeli.create_rc.transmitter.TransmitterTier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The inputs of each transmitter tier, as tables: the buttons and axes in a fixed order, a stable index for each
 * button (its bit in the input mask), and the keyboard and gamepad defaults of each slot. The ids are the cube names
 * of the models (blockbench/transmitter-t*), without their {@code btn_} or {@code trig_} prefix, so the renderer and
 * the bindings talk about the same parts. Pure.
 *
 * <ul>
 *     <li>T1: {@code w a s d} (the d-pad) and {@code q shift space e} (the switches), and the stick {@code left}.</li>
 *     <li>T2: sixteen buttons ({@code m1 lb rb m2}, the d-pad, the face buttons, {@code select start}, the stick
 *     clicks {@code l3 r3}), two sticks and two triggers.</li>
 *     <li>T3: the T2 inputs in the same order, then {@code c1 c2 fn1 fn2 paddle_1 paddle_2}, then the forty
 *     {@code key_N} of the keypad, row by row (columns 1 to 4 on the left half, 5 to 8 on the right).</li>
 * </ul>
 *
 * <p>An axis has two directions, the {@code +} slot and the {@code -} slot (a trigger has only {@code +}); a slot is
 * addressed by a string, a button id or {@code <axis>+} / {@code <axis>-}, which is what the editing payloads send.
 *
 * <p>When a tier is replaced by the next one the bindings keep their place on the controller ({@link #upgraded}), and
 * a default key is given up if a carried slot already uses it ({@link #dropConflicting}).
 */
public final class ControlLayout {
    /** A button: its id, its bit in the mask, its default key, the gamepad button that drives it (-1 for none). */
    public record Button(String id, int index, KeyRef defaultKey, int gamepadButton, boolean keypad) {
    }

    /**
     * An axis.
     *
     * @param positiveOnly   a trigger: only the {@code +} direction exists
     * @param gamepadAxis    the GLFW axis that drives it by default (-1 for none)
     * @param gamepadInverted GLFW reports up as negative, so the vertical sticks are read upside down
     * @param gamepadTrigger the GLFW axis rests at -1 and rises to 1, which is 0 to 15 here
     */
    public record Axis(String id, int index, boolean positiveOnly, KeyRef defaultNegative, KeyRef defaultPositive,
                       int gamepadAxis, boolean gamepadInverted, boolean gamepadTrigger, Travel defaultTravel) {
    }

    public enum SlotKind { BUTTON, AXIS_POSITIVE, AXIS_NEGATIVE }

    /** One place a frequency pair (and a key) can sit: a button, or one direction of an axis. */
    public record Slot(SlotKind kind, String id) {
        /** The string that names it in payloads: {@code w}, {@code left_x+}, {@code left_x-}. */
        public String ref() {
            return switch (kind) {
                case BUTTON -> id;
                case AXIS_POSITIVE -> id + "+";
                case AXIS_NEGATIVE -> id + "-";
            };
        }

        public boolean isAxis() {
            return kind != SlotKind.BUTTON;
        }
    }

    public static final int KEYPAD_KEYS = 40;
    public static final String KEYPAD_PREFIX = "key_";

    private static final Map<TransmitterTier, ControlLayout> LAYOUTS = new EnumMap<>(TransmitterTier.class);

    private final TransmitterTier tier;
    private final List<Button> buttons;
    private final List<Axis> axes;
    private final Map<String, Button> buttonsById = new HashMap<>();
    private final Map<String, Axis> axesById = new HashMap<>();
    private final int bodyButtons;

    private ControlLayout(TransmitterTier tier, List<Button> buttons, List<Axis> axes) {
        this.tier = tier;
        this.buttons = List.copyOf(buttons);
        this.axes = List.copyOf(axes);
        int body = 0;
        for (Button button : buttons) {
            buttonsById.put(button.id(), button);
            if (!button.keypad()) {
                body++;
            }
        }
        this.bodyButtons = body;
        for (Axis axis : axes) {
            axesById.put(axis.id(), axis);
        }
    }

    public static ControlLayout of(TransmitterTier tier) {
        return LAYOUTS.get(tier);
    }

    public TransmitterTier tier() {
        return tier;
    }

    /** Every button in index order; the body first, then the keypad. */
    public List<Button> buttons() {
        return buttons;
    }

    public List<Axis> axes() {
        return axes;
    }

    public int buttonCount() {
        return buttons.size();
    }

    /** Buttons that are on the body (not the keypad). */
    public int bodyButtonCount() {
        return bodyButtons;
    }

    public int axisCount() {
        return axes.size();
    }

    public Button button(String id) {
        return buttonsById.get(id);
    }

    public Axis axis(String id) {
        return axesById.get(id);
    }

    /** The bit of the button {@code id} in the input mask, or -1. */
    public int buttonIndex(String id) {
        Button button = buttonsById.get(id);
        return button == null ? -1 : button.index();
    }

    public int axisIndex(String id) {
        Axis axis = axesById.get(id);
        return axis == null ? -1 : axis.index();
    }

    /** The slot a payload names, or empty when this tier has no such slot. */
    public Optional<Slot> slot(String ref) {
        if (ref == null || ref.isEmpty()) {
            return Optional.empty();
        }
        if (buttonsById.containsKey(ref)) {
            return Optional.of(new Slot(SlotKind.BUTTON, ref));
        }
        char last = ref.charAt(ref.length() - 1);
        if (last == '+' || last == '-') {
            String id = ref.substring(0, ref.length() - 1);
            Axis axis = axesById.get(id);
            if (axis != null && (last == '+' || !axis.positiveOnly())) {
                return Optional.of(new Slot(last == '+' ? SlotKind.AXIS_POSITIVE : SlotKind.AXIS_NEGATIVE, id));
            }
        }
        return Optional.empty();
    }

    /** Every slot in order: the buttons, then each axis's {@code +} and {@code -}. */
    public List<Slot> slots() {
        List<Slot> slots = new ArrayList<>();
        for (Button button : buttons) {
            slots.add(new Slot(SlotKind.BUTTON, button.id()));
        }
        for (Axis axis : axes) {
            slots.add(new Slot(SlotKind.AXIS_POSITIVE, axis.id()));
            if (!axis.positiveOnly()) {
                slots.add(new Slot(SlotKind.AXIS_NEGATIVE, axis.id()));
            }
        }
        return Collections.unmodifiableList(slots);
    }

    /** The keypad key {@code number} (1 to 40) as a button id. */
    public static String keypadId(int number) {
        return KEYPAD_PREFIX + number;
    }

    /* Upgrades. */

    /** Where T1's buttons go when it becomes a T2 (DESIGN-CONTROLE D2, "same relative place"). */
    private static final Map<String, String> T1_TO_T2 = Map.of(
            "w", "face_up", "a", "face_left", "s", "face_down", "d", "face_right",
            "q", "m1", "shift", "lb", "space", "rb", "e", "m2");

    /**
     * The id the button {@code id} of tier {@code from} has on tier {@code to} (a higher or equal tier), or
     * {@code null} when it has no place there. T1 to T2 follows {@link #T1_TO_T2}; T2 to T3 keeps every id.
     */
    public static String upgradedButton(TransmitterTier from, TransmitterTier to, String id) {
        if (from.ordinal() > to.ordinal()) {
            return null;
        }
        String current = id;
        TransmitterTier tier = from;
        while (tier.ordinal() < to.ordinal()) {
            if (tier == TransmitterTier.BASIC) {
                current = T1_TO_T2.get(current);
                if (current == null) {
                    return null;
                }
            }
            tier = TransmitterTier.values()[tier.ordinal() + 1];
        }
        return of(to).button(current) == null ? null : current;
    }

    /** The axis id on {@code to} of the axis {@code id} of {@code from}: the sticks keep their names. */
    public static String upgradedAxis(TransmitterTier from, TransmitterTier to, String id) {
        if (from.ordinal() > to.ordinal()) {
            return null;
        }
        return of(to).axis(id) == null ? null : id;
    }

    /** Every button of {@code from} with its place on {@code to}, in {@code from}'s order. */
    public static Map<String, String> upgradeMap(TransmitterTier from, TransmitterTier to) {
        Map<String, String> map = new LinkedHashMap<>();
        for (Button button : of(from).buttons()) {
            String target = upgradedButton(from, to, button.id());
            if (target != null) {
                map.put(button.id(), target);
            }
        }
        return map;
    }

    /**
     * A default key the controller gives up when a carried binding already uses it: the carried slot was bound by the
     * player (or came with an import), the default is only a suggestion. Returns {@code defaultKey} if free, otherwise
     * {@link KeyRef#NONE}.
     */
    public static KeyRef dropConflicting(KeyRef defaultKey, Set<KeyRef> carriedKeys) {
        return !defaultKey.isNone() && carriedKeys.contains(defaultKey) ? KeyRef.NONE : defaultKey;
    }

    static {
        LAYOUTS.put(TransmitterTier.BASIC, basic());
        LAYOUTS.put(TransmitterTier.INTERMEDIATE, intermediate());
        LAYOUTS.put(TransmitterTier.ADVANCED, advanced());
    }

    private static ControlLayout basic() {
        List<Button> buttons = new ArrayList<>();
        // The stick has WASD, as the left stick of every tier; the d-pad, on the right, has I J K L, the keys of the
        // face buttons in the same place on the T2 and T3 (its ids are the names of the model's cubes, not its keys). The
        // four switches are Q, Shift, Space and E. On a gamepad its own d-pad, A, B and the shoulders stand in for them.
        add(buttons, "w", GlfwKeys.I, GlfwKeys.PAD_UP);
        add(buttons, "a", GlfwKeys.J, GlfwKeys.PAD_LEFT);
        add(buttons, "s", GlfwKeys.K, GlfwKeys.PAD_DOWN);
        add(buttons, "d", GlfwKeys.L, GlfwKeys.PAD_RIGHT);
        add(buttons, "q", GlfwKeys.Q, GlfwKeys.PAD_LB);
        add(buttons, "shift", GlfwKeys.LEFT_SHIFT, GlfwKeys.PAD_B);
        add(buttons, "space", GlfwKeys.SPACE, GlfwKeys.PAD_A);
        add(buttons, "e", GlfwKeys.E, GlfwKeys.PAD_RB);
        List<Axis> axes = new ArrayList<>();
        axes.add(stick("left_x", 0, GlfwKeys.A, GlfwKeys.D, GlfwKeys.PAD_LEFT_X, false));
        axes.add(stick("left_y", 1, GlfwKeys.S, GlfwKeys.W, GlfwKeys.PAD_LEFT_Y, true));
        return new ControlLayout(TransmitterTier.BASIC, buttons, axes);
    }

    private static List<Button> gamepadButtons() {
        List<Button> buttons = new ArrayList<>();
        add(buttons, "m1", GlfwKeys.Z, -1);
        add(buttons, "lb", GlfwKeys.Q, GlfwKeys.PAD_LB);
        add(buttons, "rb", GlfwKeys.E, GlfwKeys.PAD_RB);
        add(buttons, "m2", GlfwKeys.C, -1);
        add(buttons, "dpad_up", GlfwKeys.T, GlfwKeys.PAD_UP);
        add(buttons, "dpad_left", GlfwKeys.F, GlfwKeys.PAD_LEFT);
        add(buttons, "dpad_down", GlfwKeys.G, GlfwKeys.PAD_DOWN);
        add(buttons, "dpad_right", GlfwKeys.H, GlfwKeys.PAD_RIGHT);
        add(buttons, "face_up", GlfwKeys.I, GlfwKeys.PAD_Y);
        add(buttons, "face_left", GlfwKeys.J, GlfwKeys.PAD_X);
        add(buttons, "face_down", GlfwKeys.K, GlfwKeys.PAD_A);
        add(buttons, "face_right", GlfwKeys.L, GlfwKeys.PAD_B);
        // Backspace and Enter: no job in the game while the transmitter is up (Tab opens the player list, Esc pauses).
        add(buttons, "select", GlfwKeys.BACKSPACE, GlfwKeys.PAD_BACK);
        add(buttons, "start", GlfwKeys.ENTER, GlfwKeys.PAD_START);
        add(buttons, "l3", GlfwKeys.X, GlfwKeys.PAD_L3);
        add(buttons, "r3", GlfwKeys.V, GlfwKeys.PAD_R3);
        return buttons;
    }

    private static List<Axis> gamepadAxes() {
        List<Axis> axes = new ArrayList<>();
        axes.add(stick("left_x", 0, GlfwKeys.A, GlfwKeys.D, GlfwKeys.PAD_LEFT_X, false));
        axes.add(stick("left_y", 1, GlfwKeys.S, GlfwKeys.W, GlfwKeys.PAD_LEFT_Y, true));
        axes.add(stick("right_x", 2, GlfwKeys.LEFT, GlfwKeys.RIGHT, GlfwKeys.PAD_RIGHT_X, false));
        axes.add(stick("right_y", 3, GlfwKeys.DOWN, GlfwKeys.UP, GlfwKeys.PAD_RIGHT_Y, true));
        axes.add(new Axis("trigger_left", 4, true, KeyRef.NONE, KeyRef.key(GlfwKeys.LEFT_CONTROL),
                GlfwKeys.PAD_LEFT_TRIGGER, false, true, Travel.POSITIVE));
        axes.add(new Axis("trigger_right", 5, true, KeyRef.NONE, KeyRef.key(GlfwKeys.SPACE),
                GlfwKeys.PAD_RIGHT_TRIGGER, false, true, Travel.POSITIVE));
        return axes;
    }

    private static ControlLayout intermediate() {
        return new ControlLayout(TransmitterTier.INTERMEDIATE, gamepadButtons(), gamepadAxes());
    }

    private static ControlLayout advanced() {
        List<Button> buttons = gamepadButtons();
        add(buttons, "c1", GlfwKeys.NUM_1, -1);
        add(buttons, "c2", GlfwKeys.NUM_2, -1);
        add(buttons, "fn1", GlfwKeys.NUM_3, -1);
        add(buttons, "fn2", GlfwKeys.NUM_4, -1);
        add(buttons, "paddle_1", GlfwKeys.NUM_5, -1);
        add(buttons, "paddle_2", GlfwKeys.NUM_6, -1);
        for (int key = 1; key <= KEYPAD_KEYS; key++) {
            buttons.add(new Button(keypadId(key), buttons.size(), KeyRef.NONE, -1, true));
        }
        return new ControlLayout(TransmitterTier.ADVANCED, buttons, gamepadAxes());
    }

    private static void add(List<Button> buttons, String id, int key, int gamepad) {
        buttons.add(new Button(id, buttons.size(), KeyRef.key(key), gamepad, false));
    }

    private static Axis stick(String id, int index, int negativeKey, int positiveKey, int gamepadAxis, boolean inverted) {
        return new Axis(id, index, false, KeyRef.key(negativeKey), KeyRef.key(positiveKey), gamepadAxis, inverted,
                false, Travel.FULL);
    }
}
