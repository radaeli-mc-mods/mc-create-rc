package com.radaeli.create_rc.fpv.stream;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteViewOrderTest {
    @Test
    void hasASquareOfEntriesStartingAtTheCentre() {
        for (int radius = 0; radius <= 8; radius++) {
            int[][] offsets = RemoteViewOrder.offsets(radius);
            int side = 2 * radius + 1;
            assertEquals(side * side, offsets.length, "radius " + radius);
            assertArrayEquals(new int[]{0, 0}, offsets[0]);
        }
    }

    @Test
    void distanceNeverDecreases() {
        int[][] offsets = RemoteViewOrder.offsets(7);
        int previous = 0;
        for (int[] o : offsets) {
            int distance = o[0] * o[0] + o[1] * o[1];
            assertTrue(distance >= previous, "order broken at " + o[0] + "," + o[1]);
            previous = distance;
        }
    }

    @Test
    void everyOffsetAppearsOnceAndStaysInTheSquare() {
        int radius = 5;
        Set<Long> seen = new HashSet<>();
        for (int[] o : RemoteViewOrder.offsets(radius)) {
            assertTrue(Math.abs(o[0]) <= radius && Math.abs(o[1]) <= radius);
            assertTrue(seen.add(((long) o[0] << 32) ^ (o[1] & 0xffffffffL)), "duplicate " + o[0] + "," + o[1]);
        }
    }

    @Test
    void orderIsDeterministicAndTiesBreakByDxThenDz() {
        assertArrayEquals(RemoteViewOrder.offsets(4), RemoteViewOrder.offsets(4));
        int[][] offsets = RemoteViewOrder.offsets(1);
        assertArrayEquals(new int[]{0, 0}, offsets[0]);
        assertArrayEquals(new int[]{-1, 0}, offsets[1]);
        assertArrayEquals(new int[]{0, -1}, offsets[2]);
        assertArrayEquals(new int[]{0, 1}, offsets[3]);
        assertArrayEquals(new int[]{1, 0}, offsets[4]);
    }

    @Test
    void aNegativeRadiusIsTreatedAsZero() {
        assertEquals(1, RemoteViewOrder.offsets(-3).length);
    }
}
