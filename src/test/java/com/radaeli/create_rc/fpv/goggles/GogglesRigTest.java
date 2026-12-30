package com.radaeli.create_rc.fpv.goggles;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GogglesRigTest {
    private static final float EPSILON = 1.0E-3F;

    @Test
    void overTheEyesIsTheModelledPose() {
        assertArrayEquals(new float[]{7F, 2F}, GogglesRig.place(1F, 7F, 2F), EPSILON);
    }

    /** The visor is y 6 to 10, z 2 to 4, its lenses y 7 to 9; the head ends at y 12, z 4 and its hat at z 3.5. */
    @Test
    void theSlidingVisorRestsOnTheForeheadLookingForward() {
        float[] low = GogglesRig.place(0F, 7F, 2F);
        float[] high = GogglesRig.place(0F, 9F, 2F);
        assertTrue(low[0] > 9F, "off the eyes, which end at y 8");
        assertTrue(high[0] - low[0] > 1.8F, "the lenses keep their height seen from the front");
        assertTrue(high[1] < 3.5F, "in front of the skin's second layer");
        assertTrue(GogglesRig.place(0F, 6F, 4F)[0] < 10F, "against the forehead, not above the head");
        float[] grip = GogglesRig.gripInHead(0F, true);
        assertTrue(grip[1] < -6F && grip[2] < -4F, "the hand finds it on the forehead");
    }

    @Test
    void theSlidingVisorNeverEntersTheStrapsOnItsWay() {
        for (float hinge = -GogglesMotion.UNLATCH; hinge <= 1F; hinge += 0.01F) {
            for (float y = 6F; y <= 10F; y += 0.05F) {
                float[] back = GogglesRig.place(hinge, y, 4F);
                assertTrue(back[0] > 10F || back[1] <= 4F + EPSILON, "hinge " + hinge + ", y " + back[0] + ", z " + back[1]);
            }
            float next = GogglesRig.place(hinge + 0.01F, 8F, 2F)[0];
            assertTrue(next < GogglesRig.place(hinge, 8F, 2F)[0], "always on its way down");
        }
    }

    @Test
    void theGripIsInFrontOfTheEyesWhenDown() {
        float[] grip = GogglesRig.gripInHead(1F, true);
        assertTrue(grip[2] < -4F, "in front of the face");
        assertTrue(grip[1] < -2F && grip[1] > -6F, "at eye level");
        assertTrue(grip[0] < -4F, "outside the head, on the right");
        assertTrue(GogglesRig.gripInHead(1F, false)[0] > 4F, "the left hand holds the left side");
    }

    @Test
    void atRestTheOpticIsOnTheForehead() {
        float[] grip = GogglesRig.gripInHead(0F, true);
        assertTrue(grip[1] < -6F, "above the eyes");
        assertTrue(grip[2] < -4F, "still in front of the head");
        assertEquals(GogglesRig.REST_ANGLE_DEGREES, GogglesRig.angleDegrees(0F), EPSILON);
        assertEquals(0F, GogglesRig.angleDegrees(1F), EPSILON);
    }

    @Test
    void armAnglesPointTheArmWhereAsked() {
        float[][] directions = {{0F, -1F, -1F}, {0.3F, -0.8F, -0.5F}, {-0.2F, 0.1F, -1F}, {0F, 1F, 0F}, {1F, -1F, 0.2F}};
        for (float[] direction : directions) {
            float length = (float) Math.sqrt(direction[0] * direction[0] + direction[1] * direction[1]
                    + direction[2] * direction[2]);
            float[] angles = GogglesRig.armAngles(direction[0], direction[1], direction[2]);
            float[] drawn = GogglesRig.armDirection(angles[0], angles[1]);
            assertArrayEquals(new float[]{direction[0] / length, direction[1] / length, direction[2] / length}, drawn,
                    EPSILON);
        }
    }

    @Test
    void reachingForwardIsTheVanillaForwardArm() {
        float[] angles = GogglesRig.armAngles(0F, 0F, -1F);
        assertEquals((float) (-Math.PI / 2D), angles[0], EPSILON);
        assertEquals(0F, angles[1], EPSILON);
    }

    @Test
    void thirdPersonReachFollowsTheHead() {
        float[] shoulder = {-5F, 2F, 0F};
        float[] still = GogglesRig.reachInThirdPerson(1F, true, new float[]{0F, 0F, 0F}, new float[3], shoulder);
        float[] lookingUp = GogglesRig.reachInThirdPerson(1F, true, new float[]{0F, 0F, -0.8F}, new float[3], shoulder);
        assertTrue(still[0] < -1.5F, "the arm is raised towards the face");
        assertTrue(lookingUp[0] < still[0], "looking up raises the arm further");
    }

    @Test
    void viewMappingRoundTrips() {
        for (float pitch : new float[]{-1.2F, -0.3F, 0F, 0.4F, 1.3F}) {
            float[] root = {-5F, 2F, -3F};
            assertArrayEquals(root, GogglesRig.viewToRoot(GogglesRig.rootToView(root, pitch), pitch), EPSILON);
        }
    }

    @Test
    void theEyeIsTheCameraAndTheShoulderIsBelowAndAside() {
        float[] eye = GogglesRig.rootToView(new float[]{0F, GogglesRig.EYE_Y, 0F}, 0F);
        assertArrayEquals(new float[]{0F, 0F, 0F}, eye, EPSILON);
        float[] shoulder = GogglesRig.rootToView(new float[]{-GogglesRig.SHOULDER_X, GogglesRig.SHOULDER_Y, 0F}, 0F);
        assertTrue(shoulder[0] > 0F, "the right shoulder is on the right of the screen");
        assertTrue(shoulder[1] < 0F, "below the eye");
        assertEquals(0F, shoulder[2], EPSILON);
    }

    @Test
    void firstPersonPalmLandsOnTheAskedScreenPoint() {
        float aspect = 16F / 9F;
        double tan = Math.tan(Math.toRadians(GogglesRig.HAND_FOV_DEGREES) / 2D);
        for (boolean right : new boolean[]{true, false}) {
            for (float curtain = 0F; curtain <= 1F; curtain += 0.125F) {
                float ndcX = GogglesRig.palmScreenX(right);
                float ndcY = GogglesRig.palmScreenY(curtain);
                float[] angles = GogglesRig.reachInFirstPerson(right, ndcX, ndcY, aspect);
                float[] shoulder = GogglesRig.firstPersonShoulder(right);
                float[] direction = GogglesRig.armDirection(angles[0], angles[1]);
                float[] palmRoot = {shoulder[0] + direction[0] * GogglesRig.ARM_LENGTH,
                        shoulder[1] + direction[1] * GogglesRig.ARM_LENGTH,
                        shoulder[2] + direction[2] * GogglesRig.ARM_LENGTH};
                float[] palm = GogglesRig.rootToView(palmRoot, 0F);
                assertTrue(palm[2] < 0F, "in front of the camera");
                double screenX = palm[0] / -palm[2] / (tan * aspect);
                double screenY = palm[1] / -palm[2] / tan;
                String at = (right ? "right" : "left") + " arm, curtain " + curtain;
                assertEquals(ndcX, screenX, 0.02, "x, " + at);
                assertEquals(ndcY, screenY, 0.02, "y, " + at);
            }
        }
    }

    @Test
    void theFirstPersonShoulderIsOffScreenAndTheHangingArmToo() {
        float aspect = 16F / 9F;
        double tan = Math.tan(Math.toRadians(GogglesRig.HAND_FOV_DEGREES) / 2D);
        float[] shoulder = GogglesRig.rootToView(GogglesRig.firstPersonShoulder(true), 0F);
        assertTrue(shoulder[0] / -shoulder[2] / (tan * aspect) > 1D, "outside the right edge");
        float[] hand = GogglesRig.rootToView(new float[]{GogglesRig.firstPersonShoulder(true)[0],
                GogglesRig.firstPersonShoulder(true)[1] + GogglesRig.ARM_LENGTH, GogglesRig.firstPersonShoulder(true)[2]},
                0F);
        assertTrue(hand[1] / -hand[2] / tan < -1D, "the hanging hand is below the screen");
    }

    @Test
    void thePalmRidesTheLowerEdgeOfTheGoggles() {
        assertTrue(GogglesRig.palmScreenY(0F) > 1F, "above the screen before the goggles come down");
        assertEquals(-1F, GogglesRig.palmScreenY(1F), EPSILON);
        float previous = GogglesRig.palmScreenY(0F);
        for (float c = 0.05F; c <= 1F; c += 0.05F) {
            float y = GogglesRig.palmScreenY(c);
            assertTrue(y < previous);
            assertTrue(y >= 1F - 2F * c - EPSILON, "never below the edge");
            previous = y;
        }
    }

    @Test
    void theArmMatrixPutsThePalmWhereTheArmPoints() {
        for (boolean right : new boolean[]{false, true}) {
            float[] shoulder = GogglesRig.firstPersonShoulder(right);
            float[] angles = GogglesRig.reachInFirstPerson(right, 0.3F, 0.2F, 1.6F);
            float[] m = GogglesRig.armToView(shoulder, angles[0], angles[1]);
            float[] direction = GogglesRig.armDirection(angles[0], angles[1]);
            float[] root = new float[3];
            float[] palm = new float[3];
            for (int i = 0; i < 3; i++) {
                root[i] = shoulder[i] + direction[i] * GogglesRig.ARM_LENGTH;
                // The palm in arm space: straight down from the shoulder, in blocks.
                palm[i] = m[4 + i] * -GogglesRig.ARM_LENGTH / 16F + m[12 + i];
            }
            assertArrayEquals(GogglesRig.rootToView(root, 0F), palm, 1.0E-4F);
        }
        // Hanging, the arm's axes are the camera's.
        float[] hanging = GogglesRig.armToView(GogglesRig.firstPersonShoulder(true), 0F, 0F);
        assertEquals(0.9375F, hanging[0], 1.0E-5F);
        assertEquals(0.9375F, hanging[5], 1.0E-5F);
        assertEquals(0.9375F, hanging[10], 1.0E-5F);
    }
}
