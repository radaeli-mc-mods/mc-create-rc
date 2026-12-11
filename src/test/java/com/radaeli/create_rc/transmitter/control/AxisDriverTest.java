package com.radaeli.create_rc.transmitter.control;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class AxisDriverTest {
    private static AxisDriver driver(boolean spring) {
        return new AxisDriver(Travel.FULL, AxisDriver.DEFAULT_SENSITIVITY, spring, AxisDriver.DEFAULT_SPRING_DELAY_MS);
    }

    @Test
    void aHeldKeyStepsUpToTheLimitAndNoFurther() {
        AxisDriver axis = driver(false);
        int step = AxisDriver.stepIntervalMs(AxisDriver.DEFAULT_SENSITIVITY);
        int value = 0;
        for (int i = 0; i < 40; i++) {
            value = axis.keys(false, true, false, false, step);
        }
        assertEquals(15, value);
    }

    @Test
    void aTapBetweenTwoCallsIsOneStep() {
        AxisDriver axis = driver(false);
        assertEquals(1, axis.keys(false, false, false, true, 50));
        assertEquals(0, axis.keys(false, false, true, false, 50));
    }

    @Test
    void aReleasedAxisWithoutSpringStaysPut() {
        AxisDriver axis = driver(false);
        axis.nudge(6);
        for (int i = 0; i < 100; i++) {
            axis.keys(false, false, false, false, 50);
        }
        assertEquals(6, axis.value());
    }

    @Test
    void aReleasedAxisWithSpringReturnsToZeroAfterTheDelay() {
        AxisDriver axis = driver(true);
        axis.nudge(6);
        axis.keys(false, false, false, false, 50);
        assertEquals(6, axis.value(), "still inside the delay");
        for (int i = 0; i < 60; i++) {
            axis.keys(false, false, false, false, 50);
        }
        assertEquals(0, axis.value());
    }

    @Test
    void bothKeysTogetherCancel() {
        AxisDriver axis = driver(false);
        axis.nudge(3);
        assertEquals(3, axis.keys(true, true, false, false, 50));
    }

    @Test
    void crossingTheCentreIsFasterThanClimbing() {
        AxisDriver climbing = driver(false);
        AxisDriver crossing = driver(false);
        crossing.nudge(-10);
        climbing.keys(false, true, false, false, 0);
        crossing.keys(false, true, false, false, 0);
        int interval = AxisDriver.stepIntervalMs(AxisDriver.DEFAULT_SENSITIVITY);
        int c = climbing.keys(false, true, false, false, interval);
        int x = crossing.keys(false, true, false, false, interval);
        assertTrue(x - (-9) > c - 1, "the crossing gained more than the climbing: " + x + " vs " + c);
    }

    @Test
    void sensitivityShortensTheStep() {
        assertTrue(AxisDriver.stepIntervalMs(10) < AxisDriver.stepIntervalMs(1));
        assertEquals(AxisDriver.MAX_SENSITIVITY, AxisDriver.clampSensitivity(99));
        assertEquals(AxisDriver.MIN_SENSITIVITY, AxisDriver.clampSensitivity(-3));
    }

    @Test
    void theMouseMovesTheAxisInWholeStepsAndIgnoresItsDeadZone() {
        AxisDriver axis = driver(false);
        assertEquals(0, axis.mouse(1.0, 2, 50), "inside the dead zone");
        assertEquals(1, axis.mouse(AxisDriver.PIXELS_PER_STEP, 0, 50));
        assertEquals(-2, axis.mouse(-3 * AxisDriver.PIXELS_PER_STEP, 0, 50));
    }

    @Test
    void aTriggerTravelNeverGoesNegative() {
        AxisDriver axis = new AxisDriver(Travel.POSITIVE, 5, false, 100);
        assertEquals(0, axis.keys(true, false, true, false, 50));
        assertEquals(1, axis.keys(false, true, false, false, 50));
    }
}
