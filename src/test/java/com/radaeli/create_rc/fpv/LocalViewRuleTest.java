package com.radaeli.create_rc.fpv;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LocalViewRuleTest {
    private static boolean local(int dx, int dz, int max, boolean now) {
        return LocalViewRule.local(true, true, 100 + dx, -50 + dz, 100, -50, max, now);
    }

    @Test
    void aCameraAtThePlayerIsLocal() {
        assertTrue(local(0, 0, 256, false));
    }

    @Test
    void enteringStopsSixteenChunksShortOfTheLimit() {
        assertTrue(local(240, 0, 256, false));
        assertFalse(local(241, 0, 256, false));
        assertFalse(local(256, 0, 256, false));
    }

    @Test
    void theDistanceIsEuclidean() {
        // 170,170 is 240.4 chunks away: Chebyshev would pass it, the circle does not.
        assertFalse(local(170, 170, 256, false));
        assertTrue(local(169, 169, 256, false));
    }

    @Test
    void leavingNeedsToPassTheLimit() {
        assertTrue(local(256, 0, 256, true));
        assertFalse(local(257, 0, 256, true));
        assertFalse(local(-300, 0, 256, true));
    }

    @Test
    void betweenTheThresholdsTheCurrentModeIsKept() {
        assertTrue(local(250, 0, 256, true));
        assertFalse(local(250, 0, 256, false));
    }

    @Test
    void anotherDimensionIsAlwaysRemote() {
        assertFalse(LocalViewRule.local(true, false, 100, -50, 100, -50, 256, true));
        assertFalse(LocalViewRule.local(true, false, 100, -50, 100, -50, 256, false));
    }

    @Test
    void theSwitchTurnsItOff() {
        assertFalse(LocalViewRule.local(false, true, 100, -50, 100, -50, 256, true));
        assertFalse(LocalViewRule.local(false, true, 100, -50, 100, -50, 256, false));
    }

    @Test
    void aZeroLimitIsNeverLocal() {
        assertFalse(LocalViewRule.local(true, true, 0, 0, 0, 0, 0, true));
    }

    @Test
    void aShortLimitEntersAtHalfOfIt() {
        assertEquals(4, LocalViewRule.enterLimit(8));
        assertEquals(240, LocalViewRule.enterLimit(256));
        assertTrue(local(4, 0, 8, false));
        assertFalse(local(5, 0, 8, false));
        assertTrue(local(8, 0, 8, true));
    }
}
