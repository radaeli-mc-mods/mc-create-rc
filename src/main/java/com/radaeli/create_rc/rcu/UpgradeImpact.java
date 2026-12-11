package com.radaeli.create_rc.rcu;

import java.util.List;

/**
 * What an upgrade, or its absence, does to an installation, as lines the RCU home shows on the upgrade's card. Each
 * {@link UpgradeType} describes itself on the server, where the admin's config lives; the screen only lays the lines
 * out, so a new upgrade kind needs no screen code. Pure.
 */
public final class UpgradeImpact {
    private UpgradeImpact() {
    }

    /** How a value is drawn. The order is part of the network format: append, never reorder. */
    public enum Emphasis {
        /** A plain fact. */
        NORMAL,
        /** What the upgrade adds. */
        POSITIVE,
        /** A secondary note, or what an empty slot leaves. */
        MUTED,
        /** A limit worth noticing. */
        WARNING;

        public static Emphasis ofOrdinal(int ordinal) {
            Emphasis[] values = values();
            return ordinal >= 0 && ordinal < values.length ? values[ordinal] : NORMAL;
        }
    }

    /**
     * One line of a card.
     *
     * @param labelKey translation key of the label on the left; empty for a line that spans the card
     * @param valueKey translation key of the value, formatted with {@code args}
     * @param args     the value's arguments, already formatted
     * @param emphasis how the value is drawn
     */
    public record Line(String labelKey, String valueKey, List<String> args, Emphasis emphasis) {
        public Line {
            args = List.copyOf(args);
        }

        public static Line of(String labelKey, String valueKey, Emphasis emphasis, Object... args) {
            return new Line(labelKey, valueKey, java.util.Arrays.stream(args).map(String::valueOf).toList(), emphasis);
        }

        /** A note with no label, spanning the card. */
        public static Line note(String valueKey, Emphasis emphasis, Object... args) {
            return of("", valueKey, emphasis, args);
        }

        public boolean spans() {
            return labelKey.isEmpty();
        }
    }
}
