package com.radaeli.create_rc.transmitter;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.radaeli.create_rc.fpv.goggles.GogglesRig;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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
        for (TransmitterTier tier : TransmitterTier.values()) {
            for (float[] corner : corners(tier)) {
                float[] p = TransmitterRig.modelToSpace(tier.shape().hanging(), corner, TransmitterRig.SCALE);
                assertTrue(p[2] < -2F, tier + " in front of the torso: " + p[2]);
                assertTrue(p[1] < -4F && p[1] > -12F, tier + " between chest and belt: " + p[1]);
            }
        }
    }

    @Test
    void heldUpTurnsTheFaceTowardsTheEyesAndStaysInFront() {
        for (TransmitterTier tier : TransmitterTier.values()) {
            TransmitterRig.Placement raised = tier.shape().raised();
            float[] near = TransmitterRig.modelToSpace(raised, new float[]{8F, 4F, 13F}, TransmitterRig.SCALE);
            float[] far = TransmitterRig.modelToSpace(raised, new float[]{8F, 4F, 3F}, TransmitterRig.SCALE);
            assertTrue(far[1] > near[1], tier + ": the antenna end is higher: the face looks up at the player");
            for (float[] corner : corners(tier)) {
                assertTrue(TransmitterRig.modelToSpace(raised, corner, TransmitterRig.SCALE)[2] < -2F, tier.toString());
            }
        }
    }

    /** In use, the T3's keypad faces the eyes, in third person and in first, and its lid stays under the view. */
    @Test
    void theOpenLidFacesTheEyes() {
        TransmitterShape shape = TransmitterShape.ADVANCED;
        TransmitterShape.Keypad keypad = shape.keypad();
        float[] middle = {8F, 7F, 7F};
        for (boolean first : new boolean[]{false, true}) {
            TransmitterRig.Placement placement = first ? shape.viewRaised() : shape.raised();
            float scale = first ? TransmitterRig.VIEW_SCALE : TransmitterRig.SCALE;
            float[] eyes = first ? new float[3] : new float[]{0F, 4F, -4F};
            float[] face = TransmitterRig.modelToSpace(placement, keypad.swing(middle, 1F), scale);
            float[] front = TransmitterRig.modelToSpace(placement, keypad.swing(new float[]{8F, 6F, 7F}, 1F), scale);
            float[] normal = {front[0] - face[0], front[1] - face[1], front[2] - face[2]};
            float[] toEyes = {eyes[0] - face[0], eyes[1] - face[1], eyes[2] - face[2]};
            assertTrue(dot(normal, toEyes) / (len(normal) * len(toEyes)) > (first ? 0.9F : 0.4F), "first person " + first);
        }
        float[] top = TransmitterRig.modelToSpace(shape.viewRaised(), keypad.swing(new float[]{8F, 7F, 14F}, 1F),
                TransmitterRig.VIEW_SCALE);
        assertTrue(top[1] < 0F, "the lid ends under the crosshair: " + top[1]);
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
            case INTERMEDIATE -> new float[]{0F, 16F, 3F, 13F, 2F, 15F};
            case ADVANCED -> new float[]{-1F, 17F, 1F, 13F, 2F, 15F};
        };
    }

    @Test
    void theStrapClearsTheBodyHangingAndHeld() {
        for (TransmitterTier tier : TransmitterTier.values()) {
          float[] body = body(tier);
          if (tier.shape().strapVia(true) != null) {
              continue; // the case: theStrapGoesRoundTheClosedCase
          }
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

    /** Up the side of the closed case and over its edge, clear of the lid, on the way to the chest. */
    @Test
    void theStrapGoesRoundTheClosedCase() {
        TransmitterShape shape = TransmitterShape.ADVANCED;
        TransmitterRig.Placement placement = shape.hanging();
        for (boolean right : new boolean[]{false, true}) {
            float[] chest = toModel(placement, TransmitterRig.side(TransmitterRig.STRAP_FRONT, right));
            float[][] way = {shape.hook(right), shape.strapVia(right), chest};
            for (int leg = 0; leg < 2; leg++) {
                for (int k = 0; k <= 20; k++) {
                    float t = k / 20F;
                    float[] p = {way[leg][0] + (way[leg + 1][0] - way[leg][0]) * t,
                            way[leg][1] + (way[leg + 1][1] - way[leg][1]) * t, way[leg][2] + (way[leg + 1][2] - way[leg][2]) * t};
                    assertFalse(p[0] > -1F && p[0] < 17F && p[1] > 2F && p[1] < 9F && p[2] > 1F && p[2] < 13F,
                            "right=" + right + " leg " + leg + " t=" + t + " passes through the case");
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
            float[] grip = TransmitterRig.modelToSpace(tier.shape().raised(), tier.shape().grip(right, new float[4]),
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
        assertEquals(1F, antenna.visibleSection(0, 0F), EPSILON);
        assertEquals(antenna.sectionLength(), antenna.visibleSection(3, 1F), EPSILON);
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
    void theCasesAntennasGoInsideOneAnotherAndShowOneUnitClosed() {
        for (boolean right : new boolean[]{false, true}) {
            TransmitterShape.Telescopic antenna = (TransmitterShape.Telescopic) TransmitterShape.ADVANCED.antenna(right);
            assertEquals(3, antenna.sections());
            assertEquals(2F, antenna.length(0F), EPSILON, "closed: the widest section and the tip");
            assertEquals(25F, antenna.length(1F), EPSILON);
            assertEquals(0F, antenna.sectionTransform(1, 0F)[2], EPSILON, "the second section is inside the first");
            assertEquals(0F, antenna.sectionTransform(2, 0F)[2], EPSILON);
            for (float e = 0F; e <= 1F; e += 0.125F) {
                float tip = antenna.baseZ() - 3F * antenna.sectionLength() + antenna.tipShift(e);
                assertEquals(antenna.sectionTransform(2, e)[0], tip, EPSILON, "the tip stays on the last section, e=" + e);
            }
            assertEquals(1F, antenna.sectionTransform(2, 1F)[2], EPSILON);
        }
    }

    @Test
    void theLidStandsUpAtTheBackAndClearsTheAntennasAndTheHandle() {
        TransmitterShape shape = TransmitterShape.ADVANCED;
        TransmitterShape.Keypad keypad = shape.keypad();
        assertArrayEquals(keypad.latch(), keypad.grab(0F), EPSILON, "closed as modelled");
        float[] latch = keypad.grab(1F);
        assertTrue(latch[1] > 15F && latch[2] < 2F, "the near edge ends up, over the hinge");
        // The outer edge of the open lid's back, its lowest point, stays over the antennas (y up to 4) and the handle.
        float[] lowest = keypad.swing(new float[]{8F, 9F, 1F}, 1F);
        TransmitterShape.Telescopic antenna = (TransmitterShape.Telescopic) shape.rightAntenna();
        assertTrue(lowest[1] > antenna.y() + 0.9F, "over the antennas: " + lowest[1]);
        // Halfway the lid passes over the controls, not through them.
        assertTrue(keypad.grab(0.5F)[1] > 10F);
        assertEquals(new java.util.HashSet<>(List.of(1F, 15F)), new java.util.HashSet<>(List.of(keypad.key(1)[0], keypad.key(40)[0])));
        assertEquals(8F, keypad.key(1)[2] - keypad.key(33)[2], EPSILON, "row 5 is the one by the hinge");
    }

    @Test
    void theLeftHandHoldsTheCaseFromBelowWhileTheRightPressesTheButtonAndSwingsTheLid() {
        TransmitterShape shape = TransmitterShape.ADVANCED;
        float[] hold = shape.hold(false);
        assertTrue(hold[0] > 0F && hold[0] < 8F && hold[1] <= 2F && hold[2] > 1F && hold[2] < 13F, "under its left half");
        float[] sticks = new float[4];
        TransmitterMotion.Frame press = TransmitterMotion.ACTIVATE.sample(TransmitterTier.ADVANCED, TransmitterMotion.T3_PRESS_TICK);
        float[] top = shape.button().top();
        assertArrayEquals(new float[]{top[0], top[1] - press.casing().button(), top[2]},
                TransmitterRig.handTarget(shape, true, press, sticks), 0.01F, "the hand goes in with the button");
        TransmitterMotion.Frame over = TransmitterMotion.ACTIVATE.sample(TransmitterTier.ADVANCED, 4.5F);
        assertTrue(TransmitterRig.handTarget(shape, true, over, sticks)[1] > top[1] + 3F, "from a little over it");
        TransmitterMotion.Frame opening = TransmitterMotion.ACTIVATE.sample(TransmitterTier.ADVANCED,
                TransmitterMotion.T3_KEYPAD_OPEN_TICK - 2.5F);
        assertTrue(opening.keypad() > 0F && opening.keypad() < 1F);
        assertArrayEquals(shape.keypad().grab(opening.keypad()), TransmitterRig.handTarget(shape, true, opening, sticks),
                0.05F, "then it swings the lid by its latch");
        for (TransmitterMotion.Frame frame : List.of(press, over, opening)) {
            assertArrayEquals(hold, TransmitterRig.handTarget(shape, false, frame, sticks), EPSILON, "the left hand holds the case");
        }
        TransmitterMotion.Frame closing = TransmitterMotion.DEACTIVATE.sample(TransmitterTier.ADVANCED,
                TransmitterMotion.T3_KEYPAD_CLOSED_TICK - 1F);
        assertTrue(closing.keypad() > 0F && closing.keypad() < 1F);
        assertArrayEquals(hold, TransmitterRig.handTarget(shape, false, closing, sticks), EPSILON, "and again to close it");
        assertArrayEquals(shape.keypad().grab(closing.keypad()), TransmitterRig.handTarget(shape, true, closing, sticks), EPSILON);
    }

    /** A blow knocks the case down where it is held, and leaves it alone once it has died out. */
    @Test
    void aBlowKnocksTheCaseDown() {
        TransmitterRig.Placement held = TransmitterShape.ADVANCED.raised(1F);
        assertEquals(held, held.jolted(0F, TransmitterRig.SCALE));
        TransmitterRig.Placement hit = held.jolted(2F, TransmitterRig.SCALE);
        assertEquals(held.y() - 2F * TransmitterRig.SCALE, hit.y(), EPSILON);
        assertTrue(hit.pitch() < held.pitch(), "the far side dips more");
        assertEquals(TransmitterShape.ADVANCED.raised(), TransmitterShape.ADVANCED.raised(0F), "in use it is held where it was");
        assertEquals(TransmitterShape.BASIC.raised(), TransmitterShape.BASIC.raised(1F), "the others have one place");
    }

    /** The display vanilla draws a held item with puts it where the animations start, the T3 case's handle in the palm. */
    @Test
    void theHeldDisplayIsWhereTheRigSaysTheItemIs() throws IOException {
        for (TransmitterTier tier : TransmitterTier.values()) {
            TransmitterShape shape = tier.shape();
            JsonObject display = JsonParser.parseString(Files.readString(Path.of(
                    "src/main/resources/assets/create_rc/models/item", tier.modelId(), "full.json"))).getAsJsonObject()
                    .getAsJsonObject("display").getAsJsonObject("thirdperson_righthand");
            float[] moved = floats(display.getAsJsonArray("translation"));
            float[] turned = floats(display.getAsJsonArray("rotation"));
            // The right arm, in vanilla's ITEM pose, then what ItemInHandLayer and the display do, in pixels.
            Matrix4f arm = new Matrix4f().translation(-5F, 2F, 0F).rotateX(TransmitterRig.HOLDING_ARM_X_ROT);
            Matrix4f item = new Matrix4f(arm).rotateX((float) Math.toRadians(-90)).rotateY((float) Math.PI)
                    .translate(1F, 2F, -10F).translate(moved[0], moved[1], moved[2])
                    .rotateXYZ((float) Math.toRadians(turned[0]), (float) Math.toRadians(turned[1]),
                            (float) Math.toRadians(turned[2]))
                    .scale(floats(display.getAsJsonArray("scale"))[0]).translate(-8F, -8F, -8F);
            float[] hand = TransmitterRig.heldHand(shape, new float[]{-5F, 2F, 0F}, true);
            TransmitterRig.Placement held = TransmitterRig.inHand(shape, TransmitterRig.rootToRig(hand, UPRIGHT, NECK), true);
            for (float[] point : new float[][]{{0F, 0F, 0F}, {16F, 6F, 12F}, shape.handGrip(true)}) {
                Vector3f drawn = item.transformPosition(new Vector3f(point));
                float[] rig = TransmitterRig.rigToRoot(TransmitterRig.modelToSpace(held, point, TransmitterRig.SCALE), UPRIGHT, NECK);
                assertArrayEquals(rig, new float[]{drawn.x, drawn.y, drawn.z}, 0.01F, tier.modelId());
            }
            if (shape.inHand() != null) {
                Vector3f grip = arm.invert(new Matrix4f()).transformPosition(item.transformPosition(new Vector3f(shape.handGrip(true))));
                assertEquals(-1F, grip.x, 0.01F, "in the middle of the arm, which spans x -3..1");
                assertEquals(0F, grip.z, 0.01F, "and z -2..2");
            }
        }
    }

    private static float[] floats(JsonArray array) {
        return new float[]{array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat()};
    }

    /** Carried by its handle: the case hangs below the hand, upright, its lid away from the leg. */
    @Test
    void theCaseHangsFromTheHandByItsHandle() {
        TransmitterShape shape = TransmitterShape.ADVANCED;
        for (boolean right : new boolean[]{false, true}) {
            float side = right ? 1F : -1F;
            float[] hand = {side * 6F, -10F, -2F};
            TransmitterRig.Placement inHand = TransmitterRig.inHand(shape, hand, right);
            assertArrayEquals(hand, TransmitterRig.modelToSpace(inHand, shape.handGrip(right), TransmitterRig.SCALE), EPSILON,
                    "the hand is on the handle");
            float[] near = TransmitterRig.modelToSpace(inHand, new float[]{8F, 3.5F, 13F}, TransmitterRig.SCALE);
            assertEquals(hand[0], near[0], 0.01F, "straight down");
            assertTrue(near[1] < hand[1] - 7F && near[1] > -24F, "below the hand and over the ground: " + near[1]);
            float[] lid = TransmitterRig.modelToSpace(inHand, new float[]{8F, 9F, 7F}, TransmitterRig.SCALE);
            assertTrue((lid[0] - hand[0]) * side > 2F, "the lid faces away from the leg");
            assertArrayEquals(shape.handGrip(right), shape.carryGrip(right, 0F), EPSILON);
            assertArrayEquals(shape.sideGrip(right), shape.carryGrip(right, 1F), EPSILON, "at the chest it is held by the side");
        }
    }

    @Test
    void theFoldedMastSwingsAwayFromThePlayer() {
        TransmitterShape.Folding mast = (TransmitterShape.Folding) TransmitterShape.BASIC.rightAntenna();
        float[] folded = mast.grab(0F);
        float[] open = mast.grab(1F);
        assertTrue(folded[0] < mast.hinge()[0], "folded to the left along the back");
        assertEquals(folded[1], mast.hinge()[1], EPSILON);
        assertEquals(mast.hinge()[0], open[0], EPSILON, "open, straight back from the hinge");
        assertEquals(mast.hinge()[2] - 5F, open[2], EPSILON);
        for (float extension = 0F; extension <= 1.1F; extension += 0.05F) {
            float[] at = mast.grab(extension);
            assertEquals(mast.hinge()[1], at[1], EPSILON, "level with the lid all the way, never towards the face");
            assertTrue(at[2] <= mast.hinge()[2] + EPSILON, "and clear of the body, which starts behind it");
        }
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
    void aHeldTransmitterHangsPlumbFromAStillArmAndFollowsSomeOfItsSwing() {
        assertEquals(0F, TransmitterRig.heldLean(0F), EPSILON, "a straight arm");
        for (float arm : new float[]{-0.8F, 0F, 0.5F}) {
            float lean = TransmitterRig.heldLean(arm);
            // Rig x is root x the other way round, so the arm itself leans by -arm.
            assertTrue(Math.abs(lean) <= 0.5F * Math.toDegrees(Math.abs(arm)) && lean * -arm >= 0F, "less than the arm");
            // The display is made for vanilla's arm: at the arm's turn less that one, the item is turned the rest back.
            assertEquals(lean, Math.toDegrees(TransmitterRig.HOLDING_ARM_X_ROT - arm) + TransmitterRig.heldTurn(arm), 0.001F);
            for (TransmitterShape shape : new TransmitterShape[]{TransmitterShape.INTERMEDIATE, TransmitterShape.ADVANCED}) {
                for (boolean right : new boolean[]{false, true}) {
                    float[] hand = {1F, -2F, 3F};
                    TransmitterRig.Placement held = TransmitterRig.inHand(shape, hand, right, lean);
                    assertArrayEquals(hand, TransmitterRig.modelToSpace(held, shape.handGrip(right), TransmitterRig.SCALE),
                            EPSILON, "the hand keeps the grip");
                }
            }
        }
    }

    @Test
    void theShoulderFollowsTheBody() {
        assertArrayEquals(new float[]{-5F, 2F, 0F}, TransmitterRig.shoulderOnBody(true, UPRIGHT, new float[3]), EPSILON);
        float[] turned = TransmitterRig.shoulderOnBody(false, new float[]{0F, (float) Math.PI / 2F, 0F},
                new float[]{0F, 3F, 1F});
        assertArrayEquals(new float[]{0F, 5F, -4F}, turned, 0.001F);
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

    /** In first person the T3's arms lean to the case, held further away; an arm that reaches stays where it is. */
    @Test
    void theArmsLeanOnlyToWhatTheyDoNotReach() {
        float[] shoulder = {-4F, 2F, -5F};
        assertArrayEquals(shoulder, TransmitterRig.lean(shoulder, new float[]{-4F, 2F, -16F}, 1F, 0F), EPSILON);
        assertArrayEquals(new float[]{-4F, 2F, -7F}, TransmitterRig.lean(shoulder, new float[]{-4F, 2F, -19F}, 1F, 0F), EPSILON);
        assertArrayEquals(new float[]{-4F, 2F, -8F}, TransmitterRig.lean(shoulder, new float[]{-4F, 2F, -40F}, 1F, 0F), EPSILON,
                "no further than the shoulder may go without showing");
        assertArrayEquals(shoulder, TransmitterRig.lean(shoulder, new float[]{-4F, 2F, -40F}, 0F, 0F), EPSILON);
        assertArrayEquals(new float[]{-4F, 2F, -7F}, TransmitterRig.lean(shoulder, new float[]{-4F, 2F, -15F}, 1F, 1F), EPSILON,
                "a hand that has to touch leans until its palm is there");
    }

    /** The corners of what hangs and is held: the case with its lid, or the body. */
    private static float[][] corners(TransmitterTier tier) {
        boolean box = tier == TransmitterTier.ADVANCED;
        float[][] corners = new float[8][];
        int i = 0;
        for (float x : box ? new float[]{-1F, 17F} : new float[]{0F, 16F}) {
            for (float y : box ? new float[]{2F, 9F} : new float[]{0F, 4F}) {
                for (float z : box ? new float[]{1F, 13F} : new float[]{3F, 13F}) {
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
