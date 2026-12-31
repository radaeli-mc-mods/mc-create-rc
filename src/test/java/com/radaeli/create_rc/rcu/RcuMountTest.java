package com.radaeli.create_rc.rcu;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RcuMountTest {
    private static final int[][] FACINGS = {{0, 1, 0}, {0, -1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    @Test
    void theTopPointsAwayFromTheFaceItIsMountedOn() {
        for (int[] f : FACINGS) {
            Vector3d top = RcuMount.turn(f[0], f[1], f[2]).transform(new Vector3d(0, 1, 0));
            assertEquals(0, top.distance(f[0], f[1], f[2]), 1e-9);
        }
    }

    @Test
    void theDipolesStaySideBySideOnAWall() {
        for (int[] f : FACINGS) {
            assertEquals(0, RcuMount.turn(f[0], f[1], f[2]).transform(new Vector3d(1, 0, 0)).y, 1e-9);
        }
    }

    /** The antenna of an RCU on a wall sticks straight out of it, in the middle, on whole pixels. */
    @Test
    void theAntennaStaysInTheMiddle() {
        List<double[]> mast = List.of(new double[]{7, 15, 7, 9, 28, 9});
        assertArrayEquals(new double[]{7, 15, 7, 9, 28, 9}, RcuMount.turned(mast, RcuMount.turn(0, 1, 0)).get(0));
        assertArrayEquals(new double[]{7, -12, 7, 9, 1, 9}, RcuMount.turned(mast, RcuMount.turn(0, -1, 0)).get(0));
        assertArrayEquals(new double[]{7, 7, -12, 9, 9, 1}, RcuMount.turned(mast, RcuMount.turn(0, 0, -1)).get(0));
        assertArrayEquals(new double[]{15, 7, 7, 28, 9, 9}, RcuMount.turned(mast, RcuMount.turn(1, 0, 0)).get(0));
    }
}
