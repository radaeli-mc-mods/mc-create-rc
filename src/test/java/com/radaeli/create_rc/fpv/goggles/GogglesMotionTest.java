package com.radaeli.create_rc.fpv.goggles;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GogglesMotionTest {
    private static final float EPSILON = 1.0E-4F;

    @Test
    void lowerStartsAtRestAndEndsOverTheEyesWithTheArmBack() {
        GogglesMotion.Frame start = GogglesMotion.LOWER.sample(0F);
        assertEquals(0F, start.hinge(), EPSILON);
        assertEquals(0F, start.reach(), EPSILON);
        GogglesMotion.Frame end = GogglesMotion.LOWER.sample(GogglesMotion.LOWER.length());
        assertEquals(1F, end.hinge(), EPSILON);
        assertEquals(0F, end.reach(), EPSILON);
        assertEquals(1F, end.curtain(), EPSILON);
    }

    @Test
    void lowerHoldsTheGogglesWhileTheyMove() {
        for (float t = GogglesMotion.TOUCH_TICK; t <= GogglesMotion.LOWER.lockTick(); t += 0.25F) {
            assertEquals(1F, GogglesMotion.LOWER.sample(t).reach(), EPSILON, "t=" + t);
        }
    }

    @Test
    void lowerLiftsOffTheForeheadBeforeComingDown() {
        float lowest = 0F;
        for (float t = GogglesMotion.TOUCH_TICK; t <= GogglesMotion.GRAB_TICK; t += 0.1F) {
            lowest = Math.min(lowest, GogglesMotion.LOWER.sample(t).hinge());
        }
        assertTrue(lowest < -0.03F, "the unlatch lifts the goggles");
        assertEquals(0F, GogglesMotion.LOWER.sample(GogglesMotion.GRAB_TICK).hinge(), EPSILON,
                "a prediction holding at the grab shows the goggles at rest");
        assertEquals(0F, GogglesMotion.LOWER.sample(GogglesMotion.GRAB_TICK).curtain(), EPSILON);
    }

    @Test
    void theHingeIsCoveredWhenTheLowerLocks() {
        assertEquals(1F, GogglesMotion.LOWER.sample(GogglesMotion.LOWER.lockTick()).hinge(), EPSILON);
        assertEquals(0F, GogglesMotion.RAISE.sample(GogglesMotion.RAISE.lockTick()).hinge(), EPSILON);
        assertEquals(0F, GogglesMotion.RAISE_FORCED.sample(GogglesMotion.RAISE_FORCED.lockTick()).hinge(), EPSILON);
    }

    @Test
    void raiseIsTheWayBack() {
        GogglesMotion.Frame start = GogglesMotion.RAISE.sample(0F);
        assertEquals(1F, start.hinge(), EPSILON);
        assertEquals(1F, start.curtain(), EPSILON);
        GogglesMotion.Frame end = GogglesMotion.RAISE.sample(GogglesMotion.RAISE.length());
        assertEquals(0F, end.hinge(), EPSILON);
        assertEquals(0F, end.reach(), EPSILON);
    }

    @Test
    void aForcedRaiseNeverMovesTheArm() {
        for (float t = 0F; t <= GogglesMotion.RAISE_FORCED.length(); t += 0.5F) {
            assertEquals(0F, GogglesMotion.RAISE_FORCED.sample(t).reach(), EPSILON);
        }
    }

    @Test
    void aTapLeavesTheGogglesUp() {
        float highest = 0F;
        for (float t = 0F; t <= GogglesMotion.TAP.length(); t += 0.25F) {
            GogglesMotion.Frame frame = GogglesMotion.TAP.sample(t);
            highest = Math.max(highest, frame.hinge());
            assertTrue(frame.curtain() < 0.1F, "a tap only peeks");
        }
        assertTrue(highest > 0.05F, "the nudge is visible");
        assertEquals(0F, GogglesMotion.TAP.sample(GogglesMotion.TAP.length()).hinge(), EPSILON);
    }

    @Test
    void aTapContinuesALowerHeldAtTheGrab() {
        GogglesMotion.Frame held = GogglesMotion.LOWER.sample(GogglesMotion.TOUCH_TICK);
        GogglesMotion.Frame tap = GogglesMotion.TAP.sample(GogglesMotion.TOUCH_TICK);
        assertEquals(held.reach(), tap.reach(), EPSILON);
        assertEquals(held.hinge(), tap.hinge(), EPSILON);
    }

    @Test
    void motionsAreContinuous() {
        for (GogglesMotion motion : GogglesMotion.values()) {
            GogglesMotion.Frame previous = motion.sample(0F);
            for (float t = 0.05F; t <= motion.length(); t += 0.05F) {
                GogglesMotion.Frame frame = motion.sample(t);
                assertTrue(Math.abs(frame.hinge() - previous.hinge()) < 0.06F, motion + " hinge at " + t);
                assertTrue(Math.abs(frame.reach() - previous.reach()) < 0.06F, motion + " reach at " + t);
                previous = frame;
            }
        }
    }

    @Test
    void aRaiseCarriesOnFromWhereTheGogglesAre() {
        assertEquals(0F, GogglesMotion.RAISE.timeAtHinge(1F), EPSILON, "from the eyes the arm reaches first");
        for (float hinge = 0.1F; hinge < 1F; hinge += 0.1F) {
            float t = GogglesMotion.RAISE.timeAtHinge(hinge);
            assertEquals(hinge, GogglesMotion.RAISE.sample(t).hinge(), 0.01F, "hinge " + hinge);
            float forced = GogglesMotion.RAISE_FORCED.timeAtHinge(hinge);
            assertEquals(hinge, GogglesMotion.RAISE_FORCED.sample(forced).hinge(), 0.01F, "forced, hinge " + hinge);
        }
    }

    @Test
    void theCurtainFollowsTheHinge() {
        assertEquals(0F, GogglesMotion.curtain(-0.05F), EPSILON);
        assertEquals(0F, GogglesMotion.curtain(0F), EPSILON);
        assertEquals(1F, GogglesMotion.curtain(1F), EPSILON);
        float previous = 0F;
        for (float h = 0.05F; h <= 1F; h += 0.05F) {
            float curtain = GogglesMotion.curtain(h);
            assertTrue(curtain > previous);
            previous = curtain;
        }
    }

    @Test
    void staticMotionsHaveNoAnimation() {
        assertEquals(1F, GogglesMotion.SET_DOWN.sample(5F).hinge(), EPSILON);
        assertEquals(0F, GogglesMotion.SET_UP.sample(5F).hinge(), EPSILON);
        assertTrue(!GogglesMotion.SET_DOWN.animated() && !GogglesMotion.SET_UP.animated());
        assertTrue(GogglesMotion.SET_DOWN.endsDown() && GogglesMotion.LOWER.endsDown());
        assertTrue(GogglesMotion.RAISE.raises() && GogglesMotion.RAISE_FORCED.raises());
    }
}
