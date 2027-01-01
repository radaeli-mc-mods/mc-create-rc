package com.radaeli.create_rc.fpv.camera;

import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CameraPoseTest {
    private static final double EPS = 1e-9;
    /** Facings as unit normals: down, up, north, south, west, east. */
    private static final int[][] FACINGS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    private static void assertVec(Vector3d expected, Vector3d actual) {
        assertEquals(expected.x, actual.x, EPS, "x of " + actual);
        assertEquals(expected.y, actual.y, EPS, "y of " + actual);
        assertEquals(expected.z, actual.z, EPS, "z of " + actual);
    }

    /** A camera mounted along {@code facing}; one facing up or down is headed south, as before headings existed. */
    private static Quaterniond mounted(int[] facing) {
        return CameraPose.mount(facing[0], facing[1], facing[2], 0, 1);
    }

    @Test
    void lensIsTheFaceCentreOffsetAlongTheFacing() {
        double reach = 0.5 + CameraPose.LENS_OFFSET;
        for (int[] f : FACINGS) {
            Vector3d lens = CameraPose.lensPosition(10, 64, -3, mounted(f));
            assertVec(new Vector3d(10.5 + f[0] * reach, 64.5 + f[1] * reach, -2.5 + f[2] * reach), lens);
        }
    }

    @Test
    void mountMapsMinusZToTheFacing() {
        for (int[] f : FACINGS) {
            assertVec(new Vector3d(f[0], f[1], f[2]), mounted(f).transform(new Vector3d(0, 0, -1)));
        }
    }

    @Test
    void horizontalCamerasKeepWorldUpAsImageUp() {
        for (int[] f : FACINGS) {
            if (f[1] != 0) {
                continue;
            }
            assertVec(new Vector3d(0, 1, 0), mounted(f).transform(new Vector3d(0, 1, 0)));
        }
    }

    @Test
    void verticalCamerasPutNorthOrSouthAtTheTopOfTheImage() {
        assertVec(new Vector3d(0, 0, -1), CameraPose.mount(0, 1, 0, 0, 1).transform(new Vector3d(0, 1, 0)));
        assertVec(new Vector3d(0, 0, 1), CameraPose.mount(0, -1, 0, 0, 1).transform(new Vector3d(0, 1, 0)));
    }

    /** Standing on the floor or hung from the ceiling, a quarter turn forward looks along the heading, horizon level. */
    @Test
    void aVerticalCameraTurnedForwardLooksAlongItsHeadingUpright() {
        for (int facingY : new int[]{-1, 1}) {
            for (int[] h : new int[][]{{0, -1}, {0, 1}, {-1, 0}, {1, 0}}) {
                Quaterniond view = CameraPose.viewRotation(CameraPose.mount(0, facingY, 0, h[0], h[1]),
                        CameraAngle.pitch(facingY, CameraAngle.MAX));
                assertVec(new Vector3d(h[0], 0, h[1]), view.transform(new Vector3d(0, 0, -1)));
                assertVec(new Vector3d(0, 1, 0), view.transform(new Vector3d(0, 1, 0)));
            }
        }
    }

    /** At any angle, forward or back, on a floor or a ceiling, the top of the picture is never below its bottom. */
    @Test
    void theImageIsNeverUpsideDown() {
        for (int facingY : new int[]{-1, 0, 1}) {
            for (int angle = -CameraAngle.MAX; angle <= CameraAngle.MAX; angle += CameraAngle.STEP) {
                int pitch = CameraAngle.pitch(facingY, angle);
                Quaterniond view = CameraPose.viewRotation(CameraPose.mount(0, facingY, facingY == 0 ? -1 : 0, 0, 1), pitch);
                boolean inverted = CameraAngle.invertsImage(facingY, pitch);
                assertEquals(facingY != 0 && angle < 0, inverted, facingY + " at " + angle);
                Quaterniond image = CameraPose.imageRotation(view, CameraPose.imageRoll(facingY, pitch));
                assertTrue(image.transform(new Vector3d(0, 1, 0)).y > -EPS, facingY + " at " + angle);
                assertVec(view.transform(new Vector3d(0, 0, -1)), image.transform(new Vector3d(0, 0, -1)));
            }
        }
    }

    @Test
    void aWallCameraTurnedUpLooksUp() {
        Quaterniond view = CameraPose.viewRotation(CameraPose.mount(1, 0, 0, 0, 1), CameraAngle.pitch(0, 45));
        Vector3d look = view.transform(new Vector3d(0, 0, -1));
        assertVec(new Vector3d(Math.sqrt(0.5), Math.sqrt(0.5), 0), look);
        // The lens turns with the head.
        assertVec(new Vector3d(look).mul(0.5 + CameraPose.LENS_OFFSET).add(0.5, 0.5, 0.5),
                CameraPose.lensPosition(0, 0, 0, view));
    }

    @Test
    void anglesStayOnTheStepsAndInRange() {
        assertEquals(45, CameraAngle.snap(44));
        assertEquals(-45, CameraAngle.snap(-46));
        assertEquals(0, CameraAngle.snap(2));
        assertEquals(CameraAngle.MAX, CameraAngle.snap(500));
        assertEquals(-CameraAngle.MAX, CameraAngle.snap(-500));
    }

    @Test
    void rotationsAreUnitAndRightHanded() {
        for (int[] f : FACINGS) {
            Quaterniond q = mounted(f);
            assertEquals(1.0, q.lengthSquared(), EPS);
            // Image right (+X) must be forward x up, so the image is not mirrored.
            Vector3d right = q.transform(new Vector3d(1, 0, 0));
            Vector3d forward = q.transform(new Vector3d(0, 0, -1));
            Vector3d up = q.transform(new Vector3d(0, 1, 0));
            assertVec(forward.cross(up, new Vector3d()), right);
        }
    }

    @Test
    void worldRotationWithIdentityHolderEqualsLocal() {
        for (int[] f : FACINGS) {
            Quaterniond local = mounted(f);
            Quaternionf world = CameraPose.worldRotation(new Quaterniond(), local);
            assertEquals(local.x, world.x, 1e-6);
            assertEquals(local.y, world.y, 1e-6);
            assertEquals(local.z, world.z, 1e-6);
            assertEquals(local.w, world.w, 1e-6);
        }
    }

    @Test
    void holderRotationTurnsTheLookDirection() {
        Quaterniond yawQuarter = new Quaterniond().rotateY(Math.PI / 2);
        Quaternionf world = CameraPose.worldRotation(yawQuarter, CameraPose.mount(0, 0, -1, 0, 1));
        Vector3d look = new Vector3d(0, 0, -1);
        world.transform(look);
        // North turned a quarter turn about +Y (counter-clockwise from above) looks west.
        assertEquals(-1.0, look.x, 1e-6);
        assertEquals(0.0, look.z, 1e-6);
    }

    @Test
    void worldPositionAppliesScalePivotOrientationAndPosition() {
        Vector3d world = CameraPose.worldPosition(new Vector3d(3, 2, 1), new Vector3d(100, 50, 0),
                new Quaterniond().rotateY(Math.PI / 2), new Vector3d(1, 0, 1), new Vector3d(2, 2, 2));
        // local - pivot = (2, 2, 0); scaled = (4, 4, 0); rotated a quarter turn about +Y: (0, 4, -4); plus position.
        assertVec(new Vector3d(100, 54, -4), world);
    }
}
