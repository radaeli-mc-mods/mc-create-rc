package com.radaeli.create_rc.range;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AntennaRangesTest {
    private static final RangeSettings DEFAULTS = RangeSettings.DEFAULTS;

    @Test
    void withoutAnAntennaThereIsNoExtension() {
        assertSame(LinkRange.NONE, AntennaRanges.of(0, DEFAULTS));
        assertSame(LinkRange.NONE, AntennaRanges.of(-1, DEFAULTS));
        assertSame(LinkRange.NONE, AntennaRanges.of(5, DEFAULTS));
    }

    @Test
    void eachTierGivesItsConfiguredBlocks() {
        assertEquals(LinkRange.blocks(512), AntennaRanges.of(1, DEFAULTS));
        assertEquals(LinkRange.blocks(2048), AntennaRanges.of(2, DEFAULTS));
        assertEquals(LinkRange.blocks(4096), AntennaRanges.of(3, DEFAULTS));
        RangeSettings custom = new RangeSettings(100, 200, 300, true, 400, 0.15, true);
        assertEquals(LinkRange.blocks(100), AntennaRanges.of(1, custom));
        assertEquals(LinkRange.blocks(200), AntennaRanges.of(2, custom));
        assertEquals(LinkRange.blocks(300), AntennaRanges.of(3, custom));
    }

    @Test
    void theHigherTiersReachFurther() {
        for (int level = 1; level < 3; level++) {
            assertTrue(AntennaRanges.of(level + 1, DEFAULTS).max(AntennaRanges.of(level, DEFAULTS))
                    .equals(AntennaRanges.of(level + 1, DEFAULTS)));
        }
        assertTrue(AntennaRanges.of(4, DEFAULTS).isUnlimited());
    }

    @Test
    void theLastTierIsUnlimitedAndCrossesDimensionsByDefault() {
        LinkRange range = AntennaRanges.of(4, DEFAULTS);
        assertTrue(range.isUnlimited());
        assertTrue(range.reaches(false, Double.POSITIVE_INFINITY));
    }

    @Test
    void theLastTierMayStayInItsDimension() {
        RangeSettings settings = new RangeSettings(512, 2048, 4096, true, 16384, 0.15, false);
        LinkRange range = AntennaRanges.of(4, settings);
        assertFalse(range.isUnlimited());
        assertTrue(range.reaches(true, 5_000_000));
        assertFalse(range.reaches(false, Double.POSITIVE_INFINITY));
    }

    @Test
    void theLastTierMayHaveALimit() {
        RangeSettings settings = new RangeSettings(512, 2048, 4096, false, 9000, 0.15, true);
        LinkRange range = AntennaRanges.of(4, settings);
        assertEquals(LinkRange.blocks(9000), range);
        assertFalse(range.reaches(true, 9001));
        assertFalse(range.reaches(false, 10));
    }

    @Test
    void theZoneIsKeptInItsBounds() {
        assertEquals(0.9, new RangeSettings(1, 1, 1, true, 1, 5, true).degradationZone());
        assertEquals(0, new RangeSettings(1, 1, 1, true, 1, -1, true).degradationZone());
    }

    @Test
    void tiersAreFoundByLevel() {
        assertNull(AntennaTier.ofLevel(0));
        assertNull(AntennaTier.ofLevel(5));
        for (AntennaTier tier : AntennaTier.values()) {
            assertSame(tier, AntennaTier.ofLevel(tier.level()));
        }
        assertEquals("copper_antenna", AntennaTier.COPPER.itemId());
        assertEquals("aether_antenna", AntennaTier.AETHER.itemId());
    }
}
