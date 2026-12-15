package com.radaeli.create_rc.fpv;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LocalViewRuleTest {
    private static boolean local(int x, int z, int view, boolean now) {
        return LocalViewRule.local(true, true, x, z, 100, -50, view, now);
    }

    @Test
    void aCameraAtTheCenterIsLocal() {
        assertTrue(LocalViewRule.local(true, true, 5, 5, 5, 5, 10, false));
    }

    @Test
    void enteringNeedsTwoChunksOfMarginFromTheEdge() {
        assertTrue(local(100 + 8, -50, 10, false));
        assertFalse(local(100 + 9, -50, 10, false));
        assertFalse(local(100 + 10, -50, 10, false));
    }

    @Test
    void theTrackedAreaIsACircleSoTheCornersAreRemote() {
        // Chebyshev 8 would pass a square, but the corner is 11.3 chunks away.
        assertFalse(local(100 + 8, -50 + 8, 10, false));
        assertTrue(local(100 + 5, -50 + 5, 10, false));
    }

    @Test
    void leavingNeedsTheCameraBeyondOneChunkOfMargin() {
        assertTrue(local(100 + 9, -50, 10, true));
        assertFalse(local(100 + 10, -50, 10, true));
        assertFalse(local(100 - 12, -50, 10, true));
    }

    @Test
    void betweenTheThresholdsTheCurrentModeIsKept() {
        assertTrue(local(100 + 9, -50, 10, true));
        assertFalse(local(100 + 9, -50, 10, false));
    }

    @Test
    void anotherDimensionIsAlwaysRemote() {
        assertFalse(LocalViewRule.local(true, false, 100, -50, 100, -50, 10, true));
        assertFalse(LocalViewRule.local(true, false, 100, -50, 100, -50, 10, false));
    }

    @Test
    void theSwitchTurnsItOff() {
        assertFalse(LocalViewRule.local(false, true, 100, -50, 100, -50, 10, true));
        assertFalse(LocalViewRule.local(false, true, 100, -50, 100, -50, 10, false));
    }

    @Test
    void aTinyViewDistanceNeverEntersLocal() {
        assertFalse(local(100, -50, 2, false));
        assertTrue(local(100, -50, 3, false));
        assertFalse(local(100 + 2, -50, 3, false));
    }

    @Test
    void aTinyViewDistanceNeverStaysLocal() {
        assertFalse(local(100, -50, 1, true));
    }
}
