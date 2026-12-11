package com.radaeli.create_rc.range;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LinkQualityTest {
    private static final LinkRange THOUSAND = LinkRange.blocks(1000);
    private static final double ZONE = 0.15;

    private static LinkQuality at(double distance) {
        return LinkQuality.of(THOUSAND, true, distance, ZONE);
    }

    @Test
    void theLinkIsPerfectUntilTheZoneStarts() {
        for (double distance : new double[]{0, 500, 850}) {
            LinkQuality quality = at(distance);
            assertTrue(quality.inRange());
            assertEquals(1F, quality.quality());
            assertEquals(4, quality.bars());
            assertFalse(quality.warning());
        }
    }

    @Test
    void theQualityFallsLinearlyInsideTheZone() {
        assertEquals(0.5F, at(925).quality(), 1e-6F);
        assertEquals(1F / 3F, at(950).quality(), 1e-6F);
        assertTrue(at(851).quality() < 1F);
    }

    @Test
    void theQualityReachesZeroAtTheLimitWhereTheLinkStillHolds() {
        LinkQuality limit = at(1000);
        assertTrue(limit.inRange());
        assertEquals(0F, limit.quality());
        assertEquals(1, limit.bars());
        assertTrue(limit.warning());
    }

    @Test
    void beyondTheLimitTheLinkIsOut() {
        assertSame(LinkQuality.OUT_OF_RANGE, at(1000.5));
        assertEquals(0, at(5000).bars());
        assertFalse(at(5000).inRange());
        assertFalse(at(5000).warning());
    }

    @Test
    void theBarsFallFromThreeToOneInsideTheZone() {
        // The zone is 150 blocks, from 850: four bars outside it, the quality in thirds, rounded up, inside.
        assertEquals(4, at(850).bars());
        assertEquals(3, at(851).bars());
        assertEquals(3, at(890).bars());
        assertEquals(2, at(930).bars());
        assertEquals(1, at(990).bars());
        int previous = 4;
        for (int distance = 850; distance <= 1000; distance += 5) {
            int bars = at(distance).bars();
            assertTrue(bars <= previous, "the bars rose at " + distance);
            previous = bars;
        }
    }

    @Test
    void theWarningStartsHalfwayIntoTheZone() {
        assertFalse(at(851).warning());
        assertFalse(at(920).warning());
        assertTrue(at(925).warning());
        assertTrue(at(999).warning());
    }

    @Test
    void anUnlimitedRangeHasNoZoneAndCrossesDimensions() {
        LinkQuality far = LinkQuality.of(LinkRange.UNLIMITED, true, 50_000_000, ZONE);
        assertSame(LinkQuality.FULL, far);
        assertSame(LinkQuality.FULL, LinkQuality.of(LinkRange.UNLIMITED, false, Double.POSITIVE_INFINITY, ZONE));
    }

    @Test
    void aRangeInBlocksNeverReachesAnotherDimension() {
        assertSame(LinkQuality.OUT_OF_RANGE, LinkQuality.of(THOUSAND, false, Double.POSITIVE_INFINITY, ZONE));
    }

    @Test
    void noRangeReachesNothing() {
        assertSame(LinkQuality.OUT_OF_RANGE, LinkQuality.of(LinkRange.NONE, true, 0, ZONE));
    }

    @Test
    void aZeroZoneHasNoDegradation() {
        LinkQuality edge = LinkQuality.of(THOUSAND, true, 1000, 0);
        assertEquals(1F, edge.quality());
        assertFalse(edge.warning());
        assertFalse(LinkQuality.of(THOUSAND, true, 1001, 0).inRange());
    }

    @Test
    void theZoneIsClampedToNinetyPercent() {
        // A zone of 1.0 would start at distance 0; it is cut to 0.9, so the first 10% are still perfect.
        assertEquals(1F, LinkQuality.of(THOUSAND, true, 100, 1.0).quality());
        assertTrue(LinkQuality.of(THOUSAND, true, 101, 1.0).quality() < 1F);
    }

    @Test
    void thePercentIsRoundedForTheNetwork() {
        assertEquals(100, LinkQuality.FULL.percent());
        assertEquals(0, LinkQuality.OUT_OF_RANGE.percent());
        assertEquals(50, at(925).percent());
        assertEquals(99, at(850.1).percent(), "a link just inside the zone is not clear");
    }

    @Test
    void anUnlimitedAntennaKeptInOneDimensionHasNoVisibleZone() {
        LinkRange sameDimension = LinkRange.blocks(Integer.MAX_VALUE);
        assertEquals(1F, LinkQuality.of(sameDimension, true, 10_000_000, ZONE).quality());
    }
}
