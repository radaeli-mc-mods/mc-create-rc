package com.radaeli.create_rc.transmitter;

import com.radaeli.create_rc.fpv.goggles.GogglesRig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class TransmitterRigTest {
    private static final float EPSILON = 1.0E-3F;
    private static final float[] UPRIGHT = {0F, 0F, 0F};
    private static final float[] NECK = {0F, 0F, 0F};

    @Test
    void hangingSitsOnTheBellyInFrontOfTheTorso() {
        TransmitterRig.Placement hang = TransmitterRig.HANG;
        for (float[] corner : corners()) {
            float[] p = TransmitterRig.modelToSpace(hang, corner, TransmitterRig.SCALE);
            assertTrue(p[2] < -2F, "in front of the torso: " + p[2]);
            assertTrue(p[1] < -5F && p[1] > -12F, "between chest and belt: " + p[1]);
        }
    }

    @Test
    void heldUpTurnsTheFaceTowardsTheEyesAndStaysInFront() {
        float[] near = TransmitterRig.modelToSpace(TransmitterRig.HOLD, new float[]{8F, 4F, 13F}, TransmitterRig.SCALE);
        float[] far = TransmitterRig.modelToSpace(TransmitterRig.HOLD, new float[]{8F, 4F, 3F}, TransmitterRig.SCALE);
        assertTrue(far[1] > near[1], "the antenna end is higher: the face looks up at the player");
        for (float[] corner : corners()) {
            assertTrue(TransmitterRig.modelToSpace(TransmitterRig.HOLD, corner, TransmitterRig.SCALE)[2] < -2F);
        }
    }

    @Test
    void theStrapHooksOntoBothRearCornersOfTheTopEdge() {
        for (boolean right : new boolean[]{false, true}) {
            float[] hook = TransmitterRig.hook(right);
            float[][] ring = TransmitterRig.lug(right)[1];
            for (int i = 0; i < 3; i++) {
                assertTrue(hook[i] >= ring[0][i] && hook[i] <= ring[1][i], "the hook takes the ring");
            }
            assertTrue(right ? hook[0] > 16F : hook[0] < 0F, "outside the cheek");
            assertTrue(hook[2] < 4F && hook[1] > 2F, "at the top edge, towards the face");
        }
        assertEquals(16F, TransmitterRig.hook(false)[0] + TransmitterRig.hook(true)[0], EPSILON);
    }

    @Test
    void theStrapClearsTheBodyHangingAndHeld() {
        for (TransmitterRig.Placement placement : new TransmitterRig.Placement[]{TransmitterRig.HANG, TransmitterRig.HOLD}) {
            for (boolean right : new boolean[]{false, true}) {
                float[] hook = TransmitterRig.modelToSpace(placement, TransmitterRig.hook(right), TransmitterRig.SCALE);
                float[] chest = TransmitterRig.side(TransmitterRig.STRAP_FRONT, right);
                for (int k = 1; k <= 20; k++) {
                    float t = k / 20F;
                    float[] model = toModel(placement, new float[]{hook[0] + (chest[0] - hook[0]) * t,
                            hook[1] + (chest[1] - hook[1]) * t, hook[2] + (chest[2] - hook[2]) * t});
                    // The body with its cheeks, and the buttons and antenna sleeve along the top edge.
                    boolean inside = model[0] > 0F && model[0] < 16F && model[1] > 0F && model[1] < 4F
                            && model[2] > 2F && model[2] < 13F
                            || model[0] > 2F && model[0] < 15F && model[1] >= 4F && model[1] < 6F
                            && model[2] > 2F && model[2] < 5F;
                    assertFalse(inside, placement + " right=" + right + " t=" + t + " passes through the body");
                }
            }
        }
    }

    /** The inverse of {@link TransmitterRig#modelToSpace} for a placement turned by pitch only. */
    private static float[] toModel(TransmitterRig.Placement placement, float[] p) {
        float[] v = {p[0] - placement.x(), p[1] - placement.y(), p[2] - placement.z()};
        v = TransmitterRig.rotateX(v, (float) Math.toRadians(-placement.pitch()));
        float s = TransmitterRig.SCALE;
        return new float[]{v[0] / s + TransmitterRig.PIVOT[0], v[1] / s + TransmitterRig.PIVOT[1],
                v[2] / s + TransmitterRig.PIVOT[2]};
    }

    @Test
    void thePivotIsTheAnchor() {
        float[] eye = TransmitterRig.modelToSpace(TransmitterRig.HOLD, TransmitterRig.PIVOT, TransmitterRig.SCALE);
        assertArrayEquals(TransmitterRig.HOLD.anchor(), eye, EPSILON);
    }

    @Test
    void bothHandsReachTheirGripsWhenHeld() {
        for (boolean right : new boolean[]{false, true}) {
            float[] grip = TransmitterRig.modelToSpace(TransmitterRig.HOLD, TransmitterRig.grip(right, 0F, 0F),
                    TransmitterRig.SCALE);
            float[] target = TransmitterRig.rigToRoot(grip, UPRIGHT, NECK);
            float[] shoulder = {right ? -GogglesRig.SHOULDER_X : GogglesRig.SHOULDER_X, GogglesRig.SHOULDER_Y, 0F};
            float distance = distance(target, shoulder);
            assertTrue(distance <= GogglesRig.ARM_LENGTH + 0.5F && distance > GogglesRig.ARM_LENGTH - 3F,
                    "the palm lands on the grip, distance " + distance);
            float[] angles = TransmitterRig.aim(shoulder, target);
            float[] hand = TransmitterRig.handEnd(shoulder, 0F, angles[1], angles[0]);
            float[] direction = {target[0] - shoulder[0], target[1] - shoulder[1], target[2] - shoulder[2]};
            float[] handDirection = {hand[0] - shoulder[0], hand[1] - shoulder[1], hand[2] - shoulder[2]};
            assertEquals(1F, dot(direction, handDirection) / (len(direction) * len(handDirection)), EPSILON,
                    "the arm points at its grip");
        }
    }

    @Test
    void theThumbFollowsTheStick() {
        float[] centred = TransmitterRig.grip(true, 0F, 0F);
        float[] pushed = TransmitterRig.grip(true, 1F, 1F);
        assertTrue(pushed[0] > centred[0], "right on the stick moves the thumb right");
        assertTrue(pushed[2] < centred[2], "up on the stick moves the thumb away");
        float[] rotation = TransmitterRig.stickRotation(1F, 1F);
        assertEquals(-TransmitterRig.STICK_TILT_DEGREES, rotation[0], EPSILON);
        assertEquals(-TransmitterRig.STICK_TILT_DEGREES, rotation[1], EPSILON);
    }

    @Test
    void theAntennaShowsOneUnitPerSectionRetractedAndTwentyFourOut() {
        assertEquals(1F, TransmitterRig.visibleSection(0F), EPSILON);
        assertEquals(TransmitterRig.ANTENNA_SECTION_LENGTH, TransmitterRig.visibleSection(1F), EPSILON);
        float[] out = TransmitterRig.antennaTip(1F);
        float[] in = TransmitterRig.antennaTip(0F);
        assertEquals(20F, in[2] - out[2], EPSILON, "four sections grow from 1 to 6 each");
        assertEquals(0F, TransmitterRig.tipShift(1F), EPSILON);
        assertEquals(20F, TransmitterRig.tipShift(0F), EPSILON);
        for (int k = 0; k < TransmitterRig.ANTENNA_SECTIONS; k++) {
            float[] full = TransmitterRig.sectionTransform(k, 1F);
            assertEquals(full[1], full[0], EPSILON, "out, each section is where it is modelled");
            assertEquals(1F, full[2], EPSILON);
            float[] retracted = TransmitterRig.sectionTransform(k, 0F);
            assertEquals(TransmitterRig.ANTENNA_BASE_Z - (k + 1), retracted[0], EPSILON);
        }
    }

    @Test
    void theStrapGoesOverTheHeadAndEndsBehindTheNeck() {
        float highest = Float.NEGATIVE_INFINITY;
        for (float s = 0F; s <= 1F; s += 0.05F) {
            highest = Math.max(highest, TransmitterRig.strapPath(true, s)[1]);
        }
        assertTrue(highest > 8F, "over the head, which is 8 high");
        float[] end = TransmitterRig.strapPath(false, 1F);
        assertTrue(end[0] < 0F, "the left hand stays on the left");
        assertTrue(end[2] > 2F, "behind the neck");
        assertTrue(TransmitterRig.strapPath(true, 0F)[2] < -2F, "starts in front of the body");
    }

    @Test
    void rigAndRootAreInverseForAnyBodyPose() {
        float[] rotation = {0.1F, -0.4F, 0.5F};
        float[] pivot = {0.3F, 3.2F, -1F};
        float[] point = {2F, -5F, -7F};
        assertArrayEquals(point, TransmitterRig.rootToRig(TransmitterRig.rigToRoot(point, rotation, pivot), rotation, pivot),
                EPSILON);
        float[] upright = TransmitterRig.rigToRoot(new float[]{3F, -4F, -2F}, UPRIGHT, NECK);
        assertArrayEquals(new float[]{-3F, 4F, -2F}, upright, EPSILON, "rig x and y are flipped body space");
    }

    @Test
    void heldItHangsUprightFromTheHandBySideGrip() {
        float[] hand = {6F, -10F, -2F};
        for (boolean right : new boolean[]{false, true}) {
            float[] h = right ? hand : new float[]{-hand[0], hand[1], hand[2]};
            TransmitterRig.Placement inHand = TransmitterRig.inHand(h, right);
            assertArrayEquals(h, TransmitterRig.modelToSpace(inHand, TransmitterRig.sideGrip(right), TransmitterRig.SCALE),
                    EPSILON, "the hand holds the side grip");
            float[] far = TransmitterRig.modelToSpace(inHand, TransmitterRig.sideGrip(!right), TransmitterRig.SCALE);
            assertTrue(far[1] < h[1] - 7F, "the other side hangs below the hand");
            assertEquals(h[0], far[0], 0.01F);
        }
    }

    @Test
    void theHeadBowsBeforeTheStrapReachesTheForeheadAndIsUpOnceItIsBehind() {
        float reachesForehead = 8F + (TransmitterMotion.STRAP_ON_TICK - 8F) / 4F;
        assertTrue(TransmitterMotion.EQUIP.sample(reachesForehead).bow() > 0.9F);
        assertEquals(0F, TransmitterMotion.EQUIP.sample(0F).bow(), EPSILON);
        assertEquals(0F, TransmitterMotion.EQUIP.sample(TransmitterMotion.STRAP_ON_TICK).bow(), EPSILON);
        assertEquals(0F, TransmitterMotion.Frame.ACTIVE.bow(), EPSILON);
    }

    @Test
    void placementFollowsTheFrame() {
        TransmitterRig.Placement carry = TransmitterRig.carry(true);
        TransmitterRig.Placement inHand = TransmitterRig.inHand(new float[]{6F, -10F, -2F}, true);
        assertEquals(TransmitterRig.HANG, place(TransmitterMotion.Frame.HANGING, carry, inHand));
        assertEquals(TransmitterRig.HOLD, place(TransmitterMotion.Frame.ACTIVE, carry, inHand));
        assertEquals(inHand, place(TransmitterMotion.EQUIP.sample(0F), carry, inHand));
        TransmitterRig.Placement carried = place(TransmitterMotion.EQUIP.sample(TransmitterMotion.RELEASE_TICK - 1F), carry, inHand);
        assertArrayEquals(new float[]{carry.x(), carry.y(), carry.z(), carry.pitch(), carry.yaw(), carry.roll()},
                new float[]{carried.x(), carried.y(), carried.z(), carried.pitch(), carried.yaw(), carried.roll()}, EPSILON);
    }

    @Test
    void theRibbonLiesFlatOnItsSurface() {
        float[] side = TransmitterRig.ribbonSide(new float[]{0F, 0F, 0F}, new float[]{0F, -5F, 0F},
                new float[]{0F, 0F, -1F});
        assertEquals(1F, Math.abs(side[0]), EPSILON);
    }

    private static TransmitterRig.Placement place(TransmitterMotion.Frame frame, TransmitterRig.Placement carry,
                                                  TransmitterRig.Placement inHand) {
        return TransmitterRig.place(frame, TransmitterRig.HANG, TransmitterRig.HOLD, carry, inHand);
    }

    private static float[][] corners() {
        float[][] corners = new float[8][];
        int i = 0;
        for (float x : new float[]{0F, 16F}) {
            for (float y : new float[]{0F, 4F}) {
                for (float z : new float[]{3F, 13F}) {
                    corners[i++] = new float[]{x, y, z};
                }
            }
        }
        return corners;
    }

    private static float distance(float[] a, float[] b) {
        return len(new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]});
    }

    private static float dot(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
    }

    private static float len(float[] a) {
        return (float) Math.sqrt(dot(a, a));
    }
}
