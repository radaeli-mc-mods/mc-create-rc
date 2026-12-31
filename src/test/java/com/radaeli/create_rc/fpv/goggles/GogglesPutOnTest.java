package com.radaeli.create_rc.fpv.goggles;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GogglesPutOnTest {
    private static final float EPSILON = 1.0E-3F;

    @Test
    void itStartsInTheHandAndEndsAtRest() {
        assertEquals(new GogglesPutOn.Pose(1F, 1F, 0F, 0F, 0F, 0F), GogglesPutOn.sample(0F));
        assertEquals(new GogglesPutOn.Pose(0F, 0F, 0F, 0F, 0F, 0F), GogglesPutOn.sample(GogglesPutOn.LENGTH));
        assertArrayEquals(new float[]{0F, 0F}, GogglesPutOn.offset(0F), EPSILON);
        assertArrayEquals(new float[]{10F, 13F}, GogglesPutOn.strapPoint(0F, 10F, 13F), EPSILON);
        for (GogglesMotion motion : new GogglesMotion[]{GogglesMotion.PUT_ON_RIGHT, GogglesMotion.PUT_ON_LEFT}) {
            assertEquals(GogglesMotion.Frame.UP, motion.sample(10F));
            assertTrue(motion.animated() && !motion.endsDown());
        }
    }

    @Test
    void theyAreUprightAndOpenBeforeTheyReachTheHead() {
        GogglesPutOn.Pose pose = GogglesPutOn.sample(9F);
        assertEquals(0F, pose.held(), EPSILON);
        assertEquals(1F, pose.open(), EPSILON);
        assertTrue(pose.carry() > 0.05F);
    }

    @Test
    void theGogglesAreHeldUntilTheStrapIsOn() {
        for (float t = GogglesPutOn.LANDED_TICK; t <= GogglesPutOn.STRAP_ON_TICK; t += 0.25F) {
            assertEquals(1F, GogglesPutOn.sample(t).hold(), EPSILON, "t=" + t);
            assertEquals(0F, GogglesPutOn.sample(t).carry(), EPSILON, "t=" + t);
        }
        for (float t = GogglesPutOn.STRAP_TICK; t <= GogglesPutOn.STRAP_ON_TICK; t += 0.25F) {
            assertEquals(1F, GogglesPutOn.sample(t).strapHand(), EPSILON, "t=" + t);
        }
    }

    /** The head is y 4 to 12, z 4 to 12 in goggles space; the strap's inner side is y 8 to 10 at z 12. */
    @Test
    void theStrapGoesAroundTheCrownAndNotThroughIt() {
        for (float open = 0F; open <= 1F; open += 0.005F) {
            for (float y = 8F; y <= 10F; y += 0.5F) {
                float[] at = GogglesPutOn.strapPoint(open, y, 12F);
                assertTrue(at[0] >= 12F - EPSILON || at[1] >= 12F - EPSILON || at[1] <= 4F,
                        "open " + open + ": " + at[0] + ", " + at[1]);
            }
        }
    }

    @Test
    void theGogglesPassInFrontOfTheFace() {
        for (float carry = 0.02F; carry <= 1F; carry += 0.02F) {
            assertTrue(GogglesRig.place(0F, 6F, 4F)[1] + GogglesPutOn.offset(carry)[1] < 4F, "carry " + carry);
        }
    }

    @Test
    void aRaisedArmPointsWhereItIsAskedInFrontAndBehind() {
        float[] previous = null;
        for (float z = -9F; z <= 9F; z += 0.25F) {
            float[] angles = GogglesPutOn.raisedArmAngles(-1F, -7F, z);
            double length = Math.sqrt(50 + z * z);
            float[] points = GogglesRig.rotateZYX(angles[1], 0F, angles[0], new float[]{0F, 1F, 0F});
            assertArrayEquals(new float[]{(float) (-1 / length), (float) (-7 / length), (float) (z / length)}, points,
                    EPSILON);
            if (previous != null) {
                assertTrue(Math.abs(angles[0] - previous[0]) < 0.1F && Math.abs(angles[1] - previous[1]) < 0.1F,
                        "the arm jumps at z " + z);
            }
            previous = angles;
        }
    }

    @Test
    void theStrapHandStaysAboveItsShoulder() {
        for (float t = GogglesPutOn.LANDED_TICK - 3F; t <= GogglesPutOn.LENGTH; t += 0.5F) {
            assertTrue(4F - GogglesPutOn.strapHeldAt(GogglesPutOn.sample(t).open(), false)[1] < GogglesRig.SHOULDER_Y - 1F, "t=" + t);
        }
    }

    @Test
    void inFirstPersonTheyComeFromBelowAndLeaveAtTheTop() {
        float aspect = 16F / 9F;
        assertTrue(onScreen(1F, aspect)[1] < -1F, "below the screen");
        assertTrue(Math.abs(onScreen(0.55F, aspect)[1]) < 0.8F, "in front of the eyes on the way");
        assertTrue(onScreen(0F, aspect)[1] > 1F, "past the top");
    }

    private static float[] onScreen(float carry, float aspect) {
        GogglesPutOn.Pose pose = new GogglesPutOn.Pose(0F, carry, 1F, 1F, 0F, 0F);
        return GogglesRig.screenOfView(GogglesHold.gripAt(GogglesHold.viewOnHead(pose), pose, true), aspect);
    }
}
