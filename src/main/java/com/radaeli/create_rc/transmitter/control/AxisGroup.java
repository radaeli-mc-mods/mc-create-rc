package com.radaeli.create_rc.transmitter.control;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The axes the configuration screen shows and tunes together: a stick (its horizontal and vertical axes) or the pair of
 * triggers. Also what "together" means: a setting the axes share has one value, and {@code null} when they differ, which
 * the screen says instead of picking one. Pure.
 */
public record AxisGroup(Kind kind, List<ControlLayout.Axis> axes) {
    public enum Kind { LEFT, RIGHT, TRIGGERS }

    /** What moves a group, whatever the direction of each axis. */
    public enum Drive { KEYS, MOUSE, GAMEPAD }

    public AxisGroup {
        axes = List.copyOf(axes);
    }

    /** The groups of a tier, the sticks first. */
    public static List<AxisGroup> of(ControlLayout layout) {
        List<AxisGroup> groups = new ArrayList<>();
        for (Kind kind : Kind.values()) {
            List<ControlLayout.Axis> axes = layout.axes().stream().filter(axis -> kindOf(axis) == kind).toList();
            if (!axes.isEmpty()) {
                groups.add(new AxisGroup(kind, axes));
            }
        }
        return groups;
    }

    private static Kind kindOf(ControlLayout.Axis axis) {
        return axis.positiveOnly() ? Kind.TRIGGERS : axis.id().startsWith("left") ? Kind.LEFT : Kind.RIGHT;
    }

    public boolean isStick() {
        return kind != Kind.TRIGGERS;
    }

    public static boolean isHorizontal(ControlLayout.Axis axis) {
        return axis.id().endsWith("_x");
    }

    /** The source {@code drive} means for {@code axis}: the mouse along the axis, the gamepad stick in its place. */
    public static AxisSource source(ControlLayout.Axis axis, Drive drive) {
        return switch (drive) {
            case KEYS -> AxisSource.KEYS;
            case MOUSE -> AxisSource.of((isHorizontal(axis) ? AxisSource.Kind.MOUSE_X : AxisSource.Kind.MOUSE_Y).ordinal(), 0);
            case GAMEPAD -> AxisSource.of(AxisSource.Kind.GAMEPAD_AXIS.ordinal(), axis.gamepadAxis());
        };
    }

    /** What moves {@code axis}, or {@code null} for a source set apart from the usual ones, such as the other mouse axis. */
    public static Drive drive(ControlLayout.Axis axis, AxisSource source) {
        for (Drive drive : Drive.values()) {
            if (source(axis, drive).equals(source)) {
                return drive;
            }
        }
        return null;
    }

    /** The value {@code read} gives for every item, or {@code null} when they differ or one gives none. */
    public static <A, T> T shared(List<A> items, Function<A, T> read) {
        T value = null;
        for (int i = 0; i < items.size(); i++) {
            T own = read.apply(items.get(i));
            if (own == null || i > 0 && !own.equals(value)) {
                return null;
            }
            value = own;
        }
        return value;
    }
}
