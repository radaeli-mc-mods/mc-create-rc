package com.radaeli.create_rc.range;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LinkRangeTest {
    @Test
    void noneReachesNothing() {
        assertFalse(LinkRange.NONE.reaches(true, 0));
        assertFalse(LinkRange.NONE.reaches(false, Double.POSITIVE_INFINITY));
    }

    @Test
    void unlimitedReachesAnyDistanceAndOtherDimensions() {
        assertTrue(LinkRange.UNLIMITED.reaches(true, 1_000_000));
        assertTrue(LinkRange.UNLIMITED.reaches(false, Double.POSITIVE_INFINITY));
    }

    @Test
    void blocksReachUpToTheirDistanceInTheSameDimensionOnly() {
        LinkRange range = LinkRange.blocks(500);
        assertTrue(range.reaches(true, 500));
        assertFalse(range.reaches(true, 500.01));
        assertFalse(range.reaches(false, 10), "a range in blocks never crosses dimensions");
    }

    @Test
    void zeroOrNegativeBlocksAreNoExtension() {
        assertSame(LinkRange.NONE, LinkRange.blocks(0));
        assertSame(LinkRange.NONE, LinkRange.blocks(-3));
    }

    @Test
    void maxKeepsTheLongerRange() {
        assertEquals(LinkRange.blocks(800), LinkRange.blocks(300).max(LinkRange.blocks(800)));
        assertSame(LinkRange.UNLIMITED, LinkRange.blocks(300).max(LinkRange.UNLIMITED));
        assertSame(LinkRange.UNLIMITED, LinkRange.UNLIMITED.max(LinkRange.NONE));
        assertEquals(LinkRange.blocks(5), LinkRange.NONE.max(LinkRange.blocks(5)));
    }

    @Test
    void encodingRoundTrips() {
        for (LinkRange range : new LinkRange[]{LinkRange.NONE, LinkRange.UNLIMITED, LinkRange.blocks(1), LinkRange.blocks(4096)}) {
            assertEquals(range, LinkRange.decode(range.encode()));
        }
    }
}
