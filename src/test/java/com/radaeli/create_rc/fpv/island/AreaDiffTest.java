package com.radaeli.create_rc.fpv.island;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.radaeli.create_rc.fpv.island.AreaDiff.Circle;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AreaDiffTest {
    private static Set<Long> chunksOf(List<Circle> area) {
        Set<Long> chunks = new HashSet<>();
        for (Circle circle : area) {
            for (int x = circle.centerX() - circle.radius() - 2; x <= circle.centerX() + circle.radius() + 2; x++) {
                for (int z = circle.centerZ() - circle.radius() - 2; z <= circle.centerZ() + circle.radius() + 2; z++) {
                    if (AreaDiff.contains(area, x, z)) {
                        chunks.add(AreaDiff.pack(x, z));
                    }
                }
            }
        }
        return chunks;
    }

    /** The diff must be exactly the symmetric difference, every chunk once. */
    private static void check(List<Circle> old, List<Circle> next) {
        Set<Long> oldChunks = chunksOf(old);
        Set<Long> newChunks = chunksOf(next);
        Set<Long> added = new HashSet<>();
        Set<Long> removed = new HashSet<>();
        int[] reports = {0};
        AreaDiff.diff(old, next, chunk -> {
            reports[0]++;
            added.add(chunk);
        }, chunk -> {
            reports[0]++;
            removed.add(chunk);
        });
        Set<Long> expectedAdded = new HashSet<>(newChunks);
        expectedAdded.removeAll(oldChunks);
        Set<Long> expectedRemoved = new HashSet<>(oldChunks);
        expectedRemoved.removeAll(newChunks);
        assertEquals(expectedAdded, added);
        assertEquals(expectedRemoved, removed);
        assertEquals(added.size() + removed.size(), reports[0], "a chunk was reported twice");
    }

    @Test
    void aCircleAgreesWithVanillasDistanceRule() {
        // Worked by hand from ChunkTrackingView.isWithinDistance(..., includeOuter = true) for view distance 2.
        Circle circle = new Circle(0, 0, 2);
        assertTrue(circle.contains(0, 0));
        assertTrue(circle.contains(3, 0));
        assertTrue(circle.contains(-2, 1));
        assertTrue(circle.contains(2, 2));
        assertTrue(!circle.contains(4, 0));
        assertTrue(!circle.contains(3, 3));
    }

    @Test
    void anIdenticalAreaReportsNothing() {
        List<Circle> area = List.of(new Circle(0, 0, 8), new Circle(100, 100, 8));
        check(area, List.of(new Circle(0, 0, 8), new Circle(100, 100, 8)));
    }

    @Test
    void addingADistantIslandSendsOnlyTheIsland() {
        List<Circle> body = List.of(new Circle(0, 0, 8));
        List<Circle> both = List.of(new Circle(0, 0, 8), new Circle(200, -50, 8));
        check(body, both);
        check(both, body);
    }

    @Test
    void movingTheIslandOneChunkSendsOnlyTheEdges() {
        List<Circle> before = List.of(new Circle(0, 0, 8), new Circle(200, 0, 8));
        List<Circle> after = List.of(new Circle(0, 0, 8), new Circle(201, 0, 8));
        check(before, after);
        int[] count = {0};
        AreaDiff.diff(before, after, chunk -> count[0]++, chunk -> count[0]++);
        assertTrue(count[0] < 80, "a one chunk move reported " + count[0] + " chunks");
    }

    @Test
    void movingTheBodyWhileTheIslandStaysLeavesTheIslandAlone() {
        List<Circle> before = List.of(new Circle(0, 0, 8), new Circle(200, 0, 8));
        List<Circle> after = List.of(new Circle(1, 0, 8), new Circle(200, 0, 8));
        Set<Long> island = chunksOf(List.of(new Circle(200, 0, 8)));
        AreaDiff.diff(before, after, chunk -> assertTrue(!island.contains(chunk)),
                chunk -> assertTrue(!island.contains(chunk)));
        check(before, after);
    }

    @Test
    void anIslandOverlappingTheBodyCountsItsSharedChunksOnce() {
        List<Circle> body = List.of(new Circle(0, 0, 8));
        List<Circle> overlapping = List.of(new Circle(0, 0, 8), new Circle(5, 3, 8));
        check(body, overlapping);
        check(overlapping, body);
        check(overlapping, List.of(new Circle(0, 0, 8), new Circle(-6, 2, 8)));
    }

    @Test
    void fromAndToNothing() {
        List<Circle> area = List.of(new Circle(3, 4, 6), new Circle(40, 40, 6));
        check(List.of(), area);
        check(area, List.of());
    }

    @Test
    void aResizedIslandChangesOnlyItsRing() {
        check(List.of(new Circle(0, 0, 8), new Circle(90, 90, 8)), List.of(new Circle(0, 0, 8), new Circle(90, 90, 6)));
    }

    @Test
    void negativeCoordinatesPackAndUnpack() {
        long packed = AreaDiff.pack(-7, -300);
        assertEquals(-7, AreaDiff.unpackX(packed));
        assertEquals(-300, AreaDiff.unpackZ(packed));
    }
}
