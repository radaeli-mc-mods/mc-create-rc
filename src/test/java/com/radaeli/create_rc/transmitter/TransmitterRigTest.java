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
        for (TransmitterTier tier : TransmitterTier.values()) {
            TransmitterShape shape = tier.shape();
            float[] body = body(tier);
            for (boolean right : new boolean[]{false, true}) {
                float[] hook = shape.hook(right);
                float[][] ring = shape.lug(right)[1];
                for (int i = 0; i < 3; i++) {
                    assertTrue(hook[i] >= ring[0][i] && hook[i] <= ring[1][i], tier + ": the hook takes the ring");
                }
                assertTrue(right ? hook[0] > body[1] : hook[0] < body[0], tier + ": outside the cheek");
                assertTrue(hook[2] < body[2] + 2F && hook[1] > 2F, tier + ": at the top edge, towards the face");
            }
            assertEquals(16F, shape.hook(false)[0] + shape.hook(true)[0], EPSILON);
        }
    }

    /**
     * The body with its cheeks (x from and to, the back face's z, the near face's z), then the x span of what stands
     * on its top edge (switches, antenna sleeve), per tier.
     */
    private static float[] body(TransmitterTier tier) {
        return switch (tier) {
            case BASIC -> new float[]{1F, 15F, 4F, 12F, 3F, 13F};
            default -> new float[]{0F, 16F, 3F, 13F, 2F, 15F};
        };
    }

    @Test
    void theStrapClearsTheBodyHangingAndHeld() {
        for (TransmitterTier tier : TransmitterTier.values()) {
          float[] body = body(tier);
          for (TransmitterRig.Placement placement : new TransmitterRig.Placement[]{TransmitterRig.HANG, TransmitterRig.HOLD}) {
            for (boolean right : new boolean[]{false, true}) {
                float[] hook = TransmitterRig.modelToSpace(placement, tier.shape().hook(right), TransmitterRig.SCALE);
                float[] chest = TransmitterRig.side(TransmitterRig.STRAP_FRONT, right);
                for (int k = 1; k <= 20; k++) {
                    float t = k / 20F;
                    float[] model = toModel(placement, new float[]{hook[0] + (chest[0] - hook[0]) * t,
                            hook[1] + (chest[1] - hook[1]) * t, hook[2] + (chest[2] - hook[2]) * t});
                    // The body with its cheeks, and the buttons and antenna sleeve along the top edge.
                    boolean inside = model[0] > body[0] && model[0] < body[1] && model[1] > 0F && model[1] < 4F
                            && model[2] > body[2] - 1F && model[2] < body[3]
                            || model[0] > body[4] && model[0] < body[5] && model[1] >= 4F && model[1] < 6F
                            && model[2] > body[2] - 1F && model[2] < body[2] + 2F;
                    assertFalse(inside, tier + " " + placement + " right=" + right + " t=" + t + " passes through the body");
                }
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
        for (TransmitterTier tier : TransmitterTier.values()) {
          for (boolean right : new boolean[]{false, true}) {
            float[] grip = TransmitterRig.modelToSpace(TransmitterRig.HOLD, tier.shape().grip(right, new float[4]),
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
    }

    @Test
    void theThumbFollowsTheStick() {
        TransmitterShape shape = TransmitterShape.INTERMEDIATE;
        float[] centred = shape.grip(true, new float[4]);
        float[] pushed = shape.grip(true, new float[]{0F, 0F, 1F, 1F});
        assertTrue(pushed[0] > centred[0], "right on the stick moves the thumb right");
        assertTrue(pushed[2] < centred[2], "up on the stick moves the thumb away");
        float[] rotation = TransmitterRig.stickRotation(1F, 1F);
        assertEquals(-TransmitterRig.STICK_TILT_DEGREES, rotation[0], EPSILON);
        assertEquals(-TransmitterRig.STICK_TILT_DEGREES, rotation[1], EPSILON);
        // T1 has one stick, under the left thumb; the right hand rests by the d-pad.
        float[] left = TransmitterShape.BASIC.grip(false, new float[]{1F, 0F, 0F, 0F});
        assertTrue(left[0] > TransmitterShape.BASIC.grip(false, new float[4])[0]);
        assertArrayEquals(TransmitterShape.BASIC.grip(true, new float[4]),
                TransmitterShape.BASIC.grip(true, new float[]{1F, 1F, 1F, 1F}), EPSILON);
    }

    @Test
    void theAntennaShowsOneUnitPerSectionRetractedAndTwentyFourOut() {
        TransmitterShape.Telescopic antenna = (TransmitterShape.Telescopic) TransmitterShape.INTERMEDIATE.rightAntenna();
        assertEquals(1F, antenna.visibleSection(0F), EPSILON);
        assertEquals(antenna.sectionLength(), antenna.visibleSection(1F), EPSILON);
        assertEquals(25F, antenna.length(1F), EPSILON, "24 of sections and the tip");
        float[] out = antenna.grab(1F);
        float[] in = antenna.grab(0F);
        assertEquals(20F, in[2] - out[2], EPSILON, "four sections grow from 1 to 6 each");
        assertEquals(0F, antenna.tipShift(1F), EPSILON);
        assertEquals(20F, antenna.tipShift(0F), EPSILON);
        for (int k = 0; k < antenna.sections(); k++) {
            float[] full = antenna.sectionTransform(k, 1F);
            assertEquals(full[1], full[0], EPSILON, "out, each section is where it is modelled");
            assertEquals(1F, full[2], EPSILON);
            float[] retracted = antenna.sectionTransform(k, 0F);
            assertEquals(antenna.baseZ() - (k + 1), retracted[0], EPSILON);
        }
    }

    @Test
    void theKeypadHalvesFoldUnderTheBodyAndOpenToEitherSide() {
        for (TransmitterShape.KeypadHalf half : TransmitterShape.ADVANCED.keypad()) {
            assertEquals(0F, half.angle(1F), EPSILON, "open as modelled");
            assertEquals(180F, Math.abs(half.angle(0F)), EPSILON, "closed half a turn round");
            boolean left = half.hinge()[0] < 8F;
            // The open half's outer edge, swung by the closing angle about the hinge, ends under the body.
            float[] edge = {left ? -8F : 24F, 1F, 8F};
            float[] v = TransmitterRig.rotateZ(new float[]{edge[0] - half.hinge()[0], edge[1] - half.hinge()[1], 0F},
                    (float) Math.toRadians(half.angle(0F)));
            assertEquals(8F, half.hinge()[0] + v[0], EPSILON, "both halves meet under the middle");
            assertTrue(half.hinge()[1] + v[1] < 0F, "under the body");
            float[] midway = TransmitterRig.rotateZ(new float[]{edge[0] - half.hinge()[0], 0F, 0F},
                    (float) Math.toRadians(half.angle(0.5F)));
            assertTrue(midway[1] < -7F, "it swings below the body, away from the hands");
        }
    }

    @Test
    void theAdvancedHandsHoldTheNearEdgeClearOfTheKeypadThenTakeTheSticks() {
        TransmitterShape shape = TransmitterShape.ADVANCED;
        for (boolean right : new boolean[]{false, true}) {
            float[] hold = shape.hold(right);
            assertTrue(hold[0] > 0F && hold[0] < 16F, "between the hinges, where the keypad never swings");
            assertTrue(hold[2] > 13F, "by the near edge");
            assertTrue(Math.abs(hold[0] - shape.grip(right, new float[4])[0]) > 2F, "the grip in use is elsewhere");
        }
        float[] sticks = new float[4];
        TransmitterMotion.Frame opening = TransmitterMotion.ACTIVATE.sample(TransmitterTier.ADVANCED,
                (TransmitterMotion.T3_LEFT_OUT_TICK + TransmitterMotion.T3_KEYPAD_OPEN_TICK) / 2F + 3F);
        assertTrue(opening.keypad() > 0F && opening.keypad() < 1F);
        for (boolean right : new boolean[]{false, true}) {
            assertArrayEquals(shape.hold(right), TransmitterRig.handTarget(shape, right, opening, sticks), EPSILON,
                    "the hands hold while the keypad opens");
        }
        TransmitterMotion.Frame pullingLeft = TransmitterMotion.ACTIVATE.sample(TransmitterTier.ADVANCED, 38F);
        assertArrayEquals(shape.leftAntenna().grab(pullingLeft.antennaLeft()),
                TransmitterRig.handTarget(shape, false, pullingLeft, sticks), EPSILON, "the left hand pulls its antenna");
        assertArrayEquals(shape.hold(true), TransmitterRig.handTarget(shape, true, pullingLeft, sticks), EPSILON,
                "while the right one holds");
    }

    @Test
    void theFoldedMastStandsUpFromTheBackRightCorner() {
        TransmitterShape.Folding mast = (TransmitterShape.Folding) TransmitterShape.BASIC.rightAntenna();
        float[] folded = mast.grab(0F);
        float[] open = mast.grab(1F);
        assertTrue(folded[0] < 8F, "folded to the left along the back");
        assertEquals(folded[1], mast.hinge()[1], EPSILON);
        assertEquals(mast.hinge()[0], open[0], EPSILON, "open, straight above the hinge");
        assertEquals(mast.hinge()[1] + 10F, open[1], EPSILON);
        assertEquals(mast.hinge()[2], open[2], EPSILON, "it swings in the plane of the back");
        float[] half = mast.grab(0.5F);
        assertTrue(half[1] > mast.hinge()[1] && half[0] < mast.hinge()[0], "it rises through the upper left");
    }

    @Test
    void handsGoFromTheirHoldToTheirGripAndToTheAntennaTheyOpen() {
        TransmitterShape shape = TransmitterShape.BASIC;
        float[] sticks = new float[4];
        TransmitterMotion.Frame steady = TransmitterMotion.Frame.active(TransmitterTier.BASIC);
        assertArrayEquals(shape.grip(true, sticks), TransmitterRig.handTarget(shape, true, steady, sticks), EPSILON);
        TransmitterMotion.Frame pulling = TransmitterMotion.ACTIVATE.sample(TransmitterTier.BASIC, 19F);
        assertArrayEquals(shape.rightAntenna().grab(pulling.antenna()),
                TransmitterRig.handTarget(shape, true, pulling, sticks), EPSILON, "the right hand swings the mast");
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
            TransmitterShape shape = TransmitterShape.INTERMEDIATE;
            TransmitterRig.Placement inHand = TransmitterRig.inHand(shape, h, right);
            assertArrayEquals(h, TransmitterRig.modelToSpace(inHand, shape.sideGrip(right), TransmitterRig.SCALE),
                    EPSILON, "the hand holds the side grip");
            float[] far = TransmitterRig.modelToSpace(inHand, shape.sideGrip(!right), TransmitterRig.SCALE);
            assertTrue(far[1] < h[1] - 7F, "the other side hangs below the hand");
            assertEquals(h[0], far[0], 0.01F);
        }
    }

    @Test
    void theHeadBowsBeforeTheStrapReachesTheForeheadAndIsUpOnceItIsBehind() {
        float reachesForehead = 8F + (TransmitterMotion.STRAP_ON_TICK - 8F) / 4F;
        assertTrue(TransmitterMotion.EQUIP.sample(null, reachesForehead).bow() > 0.9F);
        assertEquals(0F, TransmitterMotion.EQUIP.sample(null, 0F).bow(), EPSILON);
        assertEquals(0F, TransmitterMotion.EQUIP.sample(null, TransmitterMotion.STRAP_ON_TICK).bow(), EPSILON);
        assertEquals(0F, TransmitterMotion.Frame.active(TransmitterTier.INTERMEDIATE).bow(), EPSILON);
    }

    @Test
    void placementFollowsTheFrame() {
        TransmitterRig.Placement carry = TransmitterRig.carry(true);
        TransmitterRig.Placement inHand = TransmitterRig.inHand(TransmitterShape.INTERMEDIATE, new float[]{6F, -10F, -2F}, true);
        assertEquals(TransmitterRig.HANG, place(TransmitterMotion.Frame.HANGING, carry, inHand));
        assertEquals(TransmitterRig.HOLD, place(TransmitterMotion.Frame.active(TransmitterTier.INTERMEDIATE), carry, inHand));
        assertEquals(inHand, place(TransmitterMotion.EQUIP.sample(null, 0F), carry, inHand));
        TransmitterRig.Placement carried = place(TransmitterMotion.EQUIP.sample(null, TransmitterMotion.RELEASE_TICK - 1F), carry, inHand);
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
