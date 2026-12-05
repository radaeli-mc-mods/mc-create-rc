package com.radaeli.create_rc.loading;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoadRegionTest {
    @Test
    void distanceCoversTheExtentPlusRadiusPlusTheTicketMargin() {
        assertEquals(0 + 4 + 2, LoadRegion.distanceFor(0, 4));
        assertEquals(1 + 4 + 2, LoadRegion.distanceFor(1, 4));
        assertEquals(1 + 4 + 2, LoadRegion.distanceFor(16, 4));
        assertEquals(2 + 4 + 2, LoadRegion.distanceFor(16.5, 4));
        assertEquals(3 + 0 + 2, LoadRegion.distanceFor(48, 0));
    }

    @Test
    void negativeInputsAreTreatedAsZero() {
        assertEquals(2, LoadRegion.distanceFor(-10, -3));
    }

    @Test
    void anchorChunkUsesFloorForNegativeCoordinates() {
        Set<LoadRegion.Anchor> anchors = LoadRegion.anchors(-0.5, -16.0, 0, 0, 0, 4, 2);

        LoadRegion.Anchor anchor = anchors.iterator().next();
        assertEquals(-1, anchor.chunkX());
        assertEquals(-1, anchor.chunkZ());
        assertEquals(-2, LoadRegion.anchorAt(-16.01, 0, 6).chunkX());
        assertEquals(0, LoadRegion.anchorAt(15.99, 0, 6).chunkX());
        assertEquals(1, LoadRegion.anchorAt(16.0, 0, 6).chunkX());
    }

    @Test
    void aSlowOrStillStructureHasNoAnticipationAnchor() {
        assertEquals(1, LoadRegion.anchors(8, 8, 4, 0, 0, 4, 2).size());
        assertEquals(1, LoadRegion.anchors(8, 8, 4, 0.5, 0.5, 4, 2).size());
    }

    @Test
    void aFastStructureGetsAnAnchorAheadAlongItsVelocity() {
        Set<LoadRegion.Anchor> east = LoadRegion.anchors(8, 8, 4, 20, 0, 4, 2);
        Set<LoadRegion.Anchor> west = LoadRegion.anchors(8, 8, 4, -20, 0, 4, 2);
        Set<LoadRegion.Anchor> south = LoadRegion.anchors(8, 8, 4, 0, 20, 4, 2);

        assertEquals(2, east.size());
        assertTrue(east.contains(new LoadRegion.Anchor(0, 0, 7)));
        assertTrue(east.contains(new LoadRegion.Anchor(2, 0, 7)), "two chunks east");
        assertTrue(west.contains(new LoadRegion.Anchor(-2, 0, 7)), "two chunks west");
        assertTrue(south.contains(new LoadRegion.Anchor(0, 2, 7)), "two chunks south");
    }

    @Test
    void anticipationIsIndependentOfSpeedMagnitudeOnceAboveTheThreshold() {
        assertEquals(LoadRegion.anchors(8, 8, 4, 2, 0, 4, 3), LoadRegion.anchors(8, 8, 4, 200, 0, 4, 3));
    }

    @Test
    void zeroAnticipationDisablesTheAheadAnchor() {
        assertEquals(1, LoadRegion.anchors(8, 8, 4, 50, 50, 4, 0).size());
    }

    @Test
    void movingWithinOneChunkProducesEqualAnchors() {
        assertEquals(LoadRegion.anchors(1, 1, 4, 0, 0, 4, 2), LoadRegion.anchors(14.9, 3, 4, 0, 0, 4, 2));
        assertEquals(LoadRegion.anchors(-15, -15, 4, 0, 0, 4, 2), LoadRegion.anchors(-1, -1, 4, 0, 0, 4, 2));
    }
}
