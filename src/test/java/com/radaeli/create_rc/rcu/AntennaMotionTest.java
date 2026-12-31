package com.radaeli.create_rc.rcu;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AntennaMotionTest {
    private static final double EPSILON = 1e-6;

    @Test
    void yawTurnsNorthTowardsThePlayer() {
        assertEquals(0.0, AntennaMotion.yaw(0, -5), EPSILON);
        assertEquals(90.0, AntennaMotion.yaw(-5, 0), EPSILON);
        assertEquals(-90.0, AntennaMotion.yaw(5, 0), EPSILON);
        assertEquals(180.0, Math.abs(AntennaMotion.yaw(0, 5)), EPSILON);
    }

    @Test
    void theLeanStopsAtEightDegrees() {
        assertEquals(0.0, AntennaMotion.pitch(0, 5), EPSILON);
        assertEquals(Math.toDegrees(Math.atan2(0.5, 10)), AntennaMotion.pitch(0.5, 10), EPSILON);
        assertEquals(8.0, AntennaMotion.pitch(50, 1), EPSILON);
        assertEquals(-8.0, AntennaMotion.pitch(-50, 0), EPSILON);
    }

    @Test
    void itLooksOnceASecondAndNeverWhileMoving() {
        AntennaMotion.Aim aim = new AntennaMotion.Aim();
        aim.place(0, 0);
        int looks = 0;
        for (double now = 100; now < 200; now += 0.25) {
            looks += aim.due(now, 0) ? 1 : 0;
        }
        assertEquals(5, looks);
        assertTrue(aim.due(200, 0));
        aim.turnTo(170, 0, 200);
        assertTrue(aim.moving(221));
        assertFalse(aim.due(221, 0), "still sweeping");
        assertTrue(aim.due(240, 0));
    }

    /** Someone connecting is followed at once, not at the end of the second. */
    @Test
    void itCanBeHurried() {
        AntennaMotion.Aim aim = new AntennaMotion.Aim();
        assertTrue(aim.due(100, 0));
        assertFalse(aim.due(101, 0));
        aim.hurry();
        assertTrue(aim.due(102, 0));
        assertFalse(aim.due(103, 0));
    }

    @Test
    void theSweepIsSmoothSettlesAndTakesTheShortWay() {
        AntennaMotion.Aim aim = new AntennaMotion.Aim();
        aim.place(170, -8);
        aim.turnTo(-150, 8, 0);
        double end = AntennaMotion.sweepTicks(40);
        double last = 0;
        double lastStep = 0;
        double peak = 0;
        for (double now = 0; now <= end + 1; now += 0.05) {
            double turned = AntennaMotion.wrap(aim.yaw(now) - 170);
            double step = (turned - last) / 0.05;
            assertTrue(Math.abs(step - lastStep) < 0.12, "no jolt at " + now);
            assertTrue(turned > -EPSILON, "never the long way");
            assertTrue(Math.abs(aim.pitch(now)) <= AntennaMotion.MAX_PITCH + EPSILON);
            peak = Math.max(peak, turned);
            last = turned;
            lastStep = step;
        }
        assertTrue(peak > 40.5 && peak < 43, "a touch past: " + peak);
        assertEquals(-150, aim.yaw(end), EPSILON);
        assertEquals(8, aim.pitch(end), EPSILON);
    }

    @Test
    void aTinyCorrectionIsNotWorthAMove() {
        AntennaMotion.Aim aim = new AntennaMotion.Aim();
        aim.place(10, 0);
        aim.turnTo(10.5, 0.5, 50);
        assertFalse(aim.moving(51));
        assertEquals(10, aim.yaw(60), EPSILON);
    }

    @Test
    void theHoopGathersSpeedWhateverTheFrameRate() {
        AntennaMotion.Rotor fast = new AntennaMotion.Rotor();
        AntennaMotion.Rotor slow = new AntennaMotion.Rotor();
        fast.advance(0, 2);
        slow.advance(0, 2);
        double early = fast.advance(1, 2);
        assertTrue(early > 0 && early < 0.2, "starts gently: " + early);
        for (double now = 1.1; now < 30; now += 0.1) {
            fast.advance(now, 2);
        }
        assertEquals(slow.advance(30, 2), fast.advance(30, 2), 1e-3);
        double before = fast.advance(200, 2);
        assertEquals(2.0, AntennaMotion.wrap(fast.advance(201, 2) - before), 1e-3);
    }

    @Test
    void theCrystalGrowsOnceSeatedAndFloatsInsideTheHoop() {
        assertEquals(0F, AntennaMotion.crystalScale(-1F));
        assertEquals(0F, AntennaMotion.crystalScale(0.0001F), 1e-3F);
        assertEquals(1F, AntennaMotion.crystalScale(Float.POSITIVE_INFINITY));
        for (double now = 0; now < 200; now += 0.5) {
            assertTrue(Math.abs(AntennaMotion.crystalLift(now)) <= AntennaMotion.CRYSTAL_FLOAT);
            assertTrue(AntennaMotion.crystalGlow(now) <= 1F);
        }
        assertEquals(AntennaMotion.crystalLift(89.999), AntennaMotion.crystalLift(90), 1e-3F);
        assertEquals(0.0, AntennaMotion.hoopSpeed(-1F, true));
    }
}
