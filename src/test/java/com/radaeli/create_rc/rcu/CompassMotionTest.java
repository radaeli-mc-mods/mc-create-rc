package com.radaeli.create_rc.rcu;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompassMotionTest {
    @Test
    void firstSeenItAlreadyPointsNorth() {
        assertEquals(35.0, new CompassMotion().follow(35, 1000), 1e-9);
    }

    @Test
    void aFittedModuleSwingsToNorthPassesItALittleAndSettles() {
        CompassMotion compass = new CompassMotion();
        compass.fit(20, 0);
        assertEquals(CompassMotion.FITTED_OFF, AntennaMotion.wrap(compass.follow(20, 0) - 20), 1e-9);
        assertTrue(CompassMotion.FITTED_OFF - AntennaMotion.wrap(compass.follow(20, 1) - 20) < 6, "starts gently");
        double past = 0;
        for (double now = 1; now < 60; now += 0.1) {
            past = Math.min(past, AntennaMotion.wrap(compass.follow(20, now) - 20));
        }
        assertTrue(past < -5 && past > -20, "past north by " + past);
        assertEquals(20, compass.follow(20, 60), 0.1);
    }

    @Test
    void theFrameRateChangesNothing() {
        CompassMotion fast = new CompassMotion();
        CompassMotion slow = new CompassMotion();
        fast.fit(0, 0);
        slow.fit(0, 0);
        for (double now = 0.05; now < 12; now += 0.05) {
            fast.follow(0, now);
        }
        assertEquals(slow.follow(0, 12), fast.follow(0, 12), 1e-6);
    }

    @Test
    void itTrailsATurningVehicleByLittleAndTakesTheShortWay() {
        CompassMotion compass = new CompassMotion();
        compass.follow(170, 0);
        for (double now = 1; now <= 100; now++) {
            double north = AntennaMotion.wrap(170 + 3 * now);
            assertTrue(Math.abs(AntennaMotion.wrap(compass.follow(north, now) - north)) < 18, "at " + now);
        }
        assertEquals(170, compass.follow(170, 1_000_000), 1e-6, "steady after a long pause");
    }

    /** On a floor the marks follow north; on a wall that north goes through, they point up. */
    @Test
    void onAWallTheMarksPointUpWhenNorthGoesThroughIt() {
        assertEquals(0, CompassMotion.towardsNorth(0, -1, 0, 0), 1e-9);
        assertEquals(-90, CompassMotion.towardsNorth(1, 0, 0, 0), 1e-9);
        // A wall facing north: its RCU's top is north, and up is somewhere on the ring.
        assertEquals(-180, CompassMotion.towardsNorth(0, 0.01, 0, 1), 1e-9);
    }
}
