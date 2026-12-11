package com.radaeli.create_rc.range;

import com.radaeli.create_rc.rcu.UpgradeImpact.Emphasis;
import com.radaeli.create_rc.rcu.UpgradeImpact.Line;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AntennaImpactTest {
    private static final String KEY = "upgrade.create_rc.antenna.";

    @Test
    void emptySlotShowsTheNativeRange() {
        List<Line> lines = AntennaImpact.describe(0, RangeSettings.DEFAULTS, 256);
        assertEquals(KEY + "native", lines.get(0).valueKey());
        assertEquals(List.of("256"), lines.get(0).args());
        assertEquals(Emphasis.MUTED, lines.get(0).emphasis());
        assertTrue(lines.get(0).spans());
        assertTrue(lines.get(1).spans());
    }

    @Test
    void antennaInBlocksShowsItsRangeAndWhatItDoes() {
        List<Line> lines = AntennaImpact.describe(2, RangeSettings.DEFAULTS, 256);
        assertEquals(2, lines.size());
        assertEquals(KEY + "range", lines.get(0).labelKey());
        assertEquals(KEY + "blocks", lines.get(0).valueKey());
        assertEquals(List.of("2048"), lines.get(0).args());
        assertEquals(KEY + "applies", lines.get(1).valueKey());
        assertTrue(lines.get(1).spans());
    }

    @Test
    void unlimitedAntennaSaysItCrossesDimensions() {
        List<Line> lines = AntennaImpact.describe(4, RangeSettings.DEFAULTS, 256);
        assertEquals(KEY + "unlimited.crosses", lines.get(0).valueKey());
    }

    @Test
    void unlimitedAntennaKeptToItsDimensionIsJustUnlimited() {
        RangeSettings settings = new RangeSettings(512, 2048, 4096, true, 16384, 0.3, false);
        assertEquals(KEY + "unlimited", AntennaImpact.describe(4, settings, 256).get(0).valueKey());
    }

    @Test
    void limitedAetherAntennaUsesItsBlocks() {
        RangeSettings settings = new RangeSettings(512, 2048, 4096, false, 10000, 0.0, true);
        assertEquals(List.of("10000"), AntennaImpact.describe(4, settings, 256).get(0).args());
    }
}
