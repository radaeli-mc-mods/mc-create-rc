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
        assertTrue(LocalViewRule.local(true, true, 5, 5, 5, 5, 12, false));
    }

    @Test
    void enteringNeedsSixChunksOfMarginFromTheEdge() {
        assertTrue(local(100 + 6, -50, 12, false));
        assertFalse(local(100 + 7, -50, 12, false));
        assertFalse(local(100 + 12, -50, 12, false));
    }

    @Test
    void theTrackedAreaIsACircleSoTheCornersAreRemote() {
        // Chebyshev 6 would pass a square, but the corner is 8.5 chunks away.
        assertFalse(local(100 + 6, -50 + 6, 12, false));
        assertTrue(local(100 + 4, -50 + 4, 12, false));
    }

    @Test
    void leavingStartsFourChunksBeforeTheEdge() {
        assertTrue(local(100 + 8, -50, 12, true));
        assertFalse(local(100 + 9, -50, 12, true));
        assertFalse(local(100 - 14, -50, 12, true));
    }

    @Test
    void betweenTheThresholdsTheCurrentModeIsKept() {
        assertTrue(local(100 + 7, -50, 12, true));
        assertFalse(local(100 + 7, -50, 12, false));
        assertTrue(local(100 + 8, -50, 12, true));
        assertFalse(local(100 + 8, -50, 12, false));
    }

    @Test
    void anotherDimensionIsAlwaysRemote() {
        assertFalse(LocalViewRule.local(true, false, 100, -50, 100, -50, 12, true));
        assertFalse(LocalViewRule.local(true, false, 100, -50, 100, -50, 12, false));
    }

    @Test
    void theSwitchTurnsItOff() {
        assertFalse(LocalViewRule.local(false, true, 100, -50, 100, -50, 12, true));
        assertFalse(LocalViewRule.local(false, true, 100, -50, 100, -50, 12, false));
    }

    @Test
    void aShortViewDistanceNeverEntersLocal() {
        assertFalse(local(100, -50, 6, false));
        assertTrue(local(100, -50, 7, false));
        assertFalse(local(100 + 2, -50, 7, false));
    }

    @Test
    void aShortViewDistanceNeverStaysLocal() {
        assertFalse(local(100, -50, 4, true));
        assertTrue(local(100, -50, 5, true));
    }
}
