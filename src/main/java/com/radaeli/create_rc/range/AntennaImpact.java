package com.radaeli.create_rc.range;

import com.radaeli.create_rc.rcu.UpgradeImpact;
import com.radaeli.create_rc.rcu.UpgradeImpact.Emphasis;
import com.radaeli.create_rc.rcu.UpgradeImpact.Line;

import java.util.List;

/**
 * What the antenna slot of an RCU does, for the RCU home: the range the fitted antenna gives (marked when it crosses
 * dimensions) and what the antenna is for; or, with the slot empty, the native range that is left. Pure.
 */
public final class AntennaImpact {
    private static final String KEY = "upgrade.create_rc.antenna.";

    private AntennaImpact() {
    }

    /**
     * @param level       the antenna's level (1 to 4), or 0 for an empty slot
     * @param settings    the admin's range settings
     * @param nativeRange Create's own link range, in blocks
     */
    public static List<Line> describe(int level, RangeSettings settings, int nativeRange) {
        LinkRange range = AntennaRanges.of(level, settings);
        if (range.isNone()) {
            return List.of(
                    Line.note(KEY + "native", Emphasis.MUTED, nativeRange),
                    Line.note(KEY + "empty_hint", Emphasis.MUTED));
        }
        // An unlimited antenna kept to its own dimension is stored as Integer.MAX_VALUE blocks. Only an unlimited
        // range crosses dimensions, so that is the only value that says so.
        Line reach;
        if (range.isUnlimited()) {
            reach = Line.of(KEY + "range", KEY + "unlimited.crosses", Emphasis.POSITIVE);
        } else if (range.blocks() == Integer.MAX_VALUE) {
            reach = Line.of(KEY + "range", KEY + "unlimited", Emphasis.POSITIVE);
        } else {
            reach = Line.of(KEY + "range", KEY + "blocks", Emphasis.POSITIVE, range.blocks());
        }
        return List.of(reach, Line.note(KEY + "applies", Emphasis.MUTED));
    }
}
