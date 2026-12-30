package com.radaeli.create_rc.transmitter;

import com.radaeli.create_rc.fpv.goggles.GogglesRig;

/**
 * Geometry of a transmitter on the player, shared by every tier: where it hangs, where it is held, the hands' way to
 * each point of it through a motion, and the way the strap goes over the head. What differs between tiers (parts,
 * antennas, lugs, grips) is in {@link TransmitterShape}. Shared by the third-person layer, the arms and the
 * first-person view. Pure: no Minecraft classes.
 *
 * <p>Spaces, in model pixels (1/16 of a block at the model's scale):
 * <ul>
 *     <li><b>Model space</b>: the item model's coordinates (y up, the antenna towards -z, the edge facing the
 *     player at high z, the left stick at low x).</li>
 *     <li><b>Rig space</b>: the player's body, the neck at the origin, x towards the player's right, y up, the
 *     front towards -z. The torso spans x -4..4, y 0..-12, z -2..2.</li>
 *     <li><b>Root space</b>: the player model's root, where the arm pivots live ({@link GogglesRig}). A body-space
 *     point (y down, x towards the player's left) is {@code bodyPivot + R(body) * p}, and body space is rig space
 *     with x and y negated.</li>
 * </ul>
 *
 * <p>The transmitter is placed by a {@link Placement}: a point at the top centre of the model ({@link #PIVOT})
 * goes to the placement's anchor, the model is scaled by {@link #SCALE} and turned by roll, yaw and
 * pitch (positive pitch raises the antenna end, turning the face towards the eyes).
 */
public final class TransmitterRig {
    /** Model pixels per player pixel: 14 wide becomes about the width of the torso, as in the reference photos. */
    public static final float SCALE = 0.55F;
    /** The point the transmitter turns about, above the middle of its face. */
    public static final float[] PIVOT = {8F, 6F, 6F};

    /* Where the T1 and the T2 are; the T3 case has its own (TransmitterShape#hanging, #raised, #viewRaised). */
    /** Hanging from the neck, on the belly, slightly nose down. */
    public static final Placement HANG = new Placement(0F, -6.7F, -6.6F, -8F, 0F, 0F);
    /** Held up at the lower chest, the face turned towards the eyes. */
    public static final Placement HOLD = new Placement(0F, -5.2F, -7.9F, 38F, 0F, 0F);

    /**
     * The antenna's part models are exported this far along +z (blockbench/export-transmitter.mjs): out, the antenna
     * reaches past -16, which Minecraft's model format refuses.
     */
    public static final float ANTENNA_MODEL_SHIFT = 16F;

    /* The sticks tilt about the base of the stem, up to 20 degrees (D6). */
    public static final float STICK_TILT_DEGREES = 20F;
    /** How far the cap of a stick moves at full tilt, which the thumb follows. */
    public static final float THUMB_TRAVEL = 1.1F;

    /** The other hand's way with the strap, in rig space for the arm on the right (x mirrored for the left). */
    private static final float[][] STRAP_PATH = {
            {1.5F, 4.5F, -6.5F},   // in front of the face, the strap gathered up from the carabiner
            {1.8F, 9.5F, -3F},     // above the forehead
            {1.8F, 9.5F, 1.5F},    // over the crown
            {2.5F, 4F, 3.5F},      // behind the head
            {2.5F, 0F, 2.6F},      // down to the back of the neck, where it is let go
    };

    /* The bowed head while the strap goes over it, at full bow: forward, and tilted away from the strap hand. */
    public static final float BOW_PITCH_DEGREES = 17F;
    public static final float BOW_TILT_DEGREES = 7F;
    /** The same in first person, on the camera: a smaller nod, so the view does not lurch. */
    public static final float VIEW_BOW_PITCH_DEGREES = 9F;
    public static final float VIEW_BOW_ROLL_DEGREES = 2.5F;
    /** How far the camera nods for each pixel the case is knocked down. */
    public static final float VIEW_JOLT_DEGREES = 0.35F;

    /* The strap on the body, in rig space for the right side (x mirrored for the left). */
    public static final float[] STRAP_FRONT = {3F, -1.6F, -2.2F};
    public static final float[] STRAP_SHOULDER = {2.5F, 0.25F, 0F};
    public static final float[] STRAP_BACK = {2.3F, -1.6F, 2.2F};
    /* The strap's parts, in player pixels. */
    public static final float WEBBING_WIDTH = 1.3F;
    public static final float WEBBING_THICKNESS = 0.22F;
    public static final float PAD_WIDTH = 2.2F;
    public static final float PAD_THICKNESS = 0.5F;
    /** The snap hook from the lug's ring to the webbing's sewn loop. */
    public static final float SNAP_HOOK_LENGTH = 1.2F;
    /** The sewn loop at the end of the webbing, folded through the snap hook. */
    public static final float LOOP_LENGTH = 1.1F;
    /** Where the slide buckle sits, from the loop (0) to the chest (1). */
    public static final float BUCKLE_AT = 0.45F;

    /* First person, in camera space (blocks, y up, looking down -z), like the vanilla hands. */
    public static final Placement VIEW_HOLD = new Placement(0F, -0.2F, -0.58F, 46F, 0F, 0F);
    public static final Placement VIEW_HANG = new Placement(0F, -0.95F, -0.45F, 0F, 0F, 0F);
    /** First person: where the strap goes from each hook, out of view below the screen, for the right side. */
    public static final float[] VIEW_STRAP = {0.34F, -0.62F, -0.18F};
    /** Model pixels to camera blocks: the transmitter at its third-person size. */
    public static final float VIEW_SCALE = SCALE * GogglesRig.PIXEL;

    private TransmitterRig() {
    }

    /** How many degrees the far side of the case dips for each pixel it is knocked down. */
    private static final float JOLT_PITCH = 1.6F;

    /**
     * Where the transmitter is and how it is turned: anchor (the eye) and angles in degrees. {@code lean} turns it about
     * the x axis after the others, as the arm that holds it swings back and forth.
     */
    public record Placement(float x, float y, float z, float pitch, float yaw, float roll, float lean) {
        public Placement(float x, float y, float z, float pitch, float yaw, float roll) {
            this(x, y, z, pitch, yaw, roll, 0F);
        }

        public Placement lerp(Placement to, float amount) {
            return new Placement(TransmitterRig.lerp(x, to.x, amount), TransmitterRig.lerp(y, to.y, amount),
                    TransmitterRig.lerp(z, to.z, amount), TransmitterRig.lerp(pitch, to.pitch, amount),
                    TransmitterRig.lerp(yaw, to.yaw, amount), TransmitterRig.lerp(roll, to.roll, amount),
                    TransmitterRig.lerp(lean, to.lean, amount));
        }

        public Placement pitched(float degrees) {
            return new Placement(x, y, z, pitch + degrees, yaw, roll, lean);
        }

        /** Knocked down by {@code jolt} model pixels, the far side a little more. */
        public Placement jolted(float jolt, float scale) {
            return jolt == 0F ? this : new Placement(x, y - jolt * scale, z, pitch - jolt * JOLT_PITCH, yaw, roll, lean);
        }

        public float[] anchor() {
            return new float[]{x, y, z};
        }
    }

    /* Placement. */

    /** Held at the chest by one hand while the other takes the strap over the head (rig space). */
    public static Placement carry(boolean rightHand) {
        float side = rightHand ? 1F : -1F;
        return new Placement(side * 1.8F, -4.6F, -7F, 22F, -side * 12F, side * 6F);
    }

    /** First-person version of {@link #carry}. */
    public static Placement viewCarry(boolean rightHand) {
        float side = rightHand ? 1F : -1F;
        return new Placement(side * 0.2F, -0.3F, -0.6F, 30F, -side * 12F, side * 6F);
    }

    /** First person: the item in the hand at the bottom of the screen on its side, as its display transform draws it. */
    public static Placement viewInHand(TransmitterShape shape, boolean rightHand) {
        float side = rightHand ? 1F : -1F;
        TransmitterShape.InHand own = shape.inHand();
        if (own != null) {
            return at(new float[]{side * own.viewAt()[0], own.viewAt()[1], own.viewAt()[2]}, shape.handGrip(rightHand),
                    own.viewPitch(), side * own.viewYaw(), side * own.viewRoll(), 0F, VIEW_SCALE);
        }
        return new Placement(side * 0.4F, -0.38F, -0.8F, 40F, -side * 18F, 0F);
    }

    /** Where Punchy!'s right hand holds an item, in camera space (x mirrored for the left). */
    private static final float[] PUNCHY_HAND = {0.59F, -0.57F, -0.98F};
    /** How much higher that hand carries the T3 case, which hangs below it and would be out of view. */
    private static final float PUNCHY_CASE_LIFT = 0.33F;

    /** Where Punchy!'s hand holds an item at rest, in camera space. */
    public static float[] punchyHand(boolean rightHand) {
        return side(PUNCHY_HAND, rightHand);
    }

    /**
     * First person with Punchy!, whose hand is in view and holds the item: turned as {@link #viewInHand}, its grip in
     * the hand. blockbench/punchy-held-poses.mjs solves Punchy!'s pose for the item from this placement.
     */
    public static Placement viewInPunchyHand(TransmitterShape shape, boolean rightHand) {
        Placement turned = viewInHand(shape, rightHand);
        float[] hand = punchyHand(rightHand);
        if (shape.inHand() != null) {
            hand[1] += PUNCHY_CASE_LIFT;
        }
        return at(hand, shape.handGrip(rightHand), turned.pitch(), turned.yaw(), turned.roll(),
                0F, VIEW_SCALE);
    }

    /**
     * Where the item is in the hand when equipping begins: hanging upright from the hand by its side grip, face
     * towards the leg, or from the T3 case's handle, its lid away from the leg, as the held item's display transforms draw it ({@code hand} from {@link #heldHand}, in rig
     * space). blockbench/transmitter-held-display.mjs solves those transforms from this placement.
     */
    public static Placement inHand(TransmitterShape shape, float[] hand, boolean rightHand) {
        return inHand(shape, hand, rightHand, 0F);
    }

    /** {@link #inHand} leaning by {@link #heldLean}, for a player whose arms another mod poses. */
    public static Placement inHand(TransmitterShape shape, float[] hand, boolean rightHand, float lean) {
        float side = rightHand ? 1F : -1F;
        TransmitterShape.InHand own = shape.inHand();
        return own == null ? at(hand, shape.handGrip(rightHand), 0F, 0F, side * 90F, lean, SCALE)
                : at(hand, shape.handGrip(rightHand), own.pitch(), side * own.yaw(), side * own.roll(), lean, SCALE);
    }

    /**
     * How a transmitter in the hand leans, in degrees, when another mod poses the arm that holds it, whose rest may not
     * be vanilla's (Fluid &amp; Foolish keeps it straight): it hangs plumb from a still arm and follows some of its swing.
     */
    public static float heldLean(float armXRot) {
        return -HELD_SWING * (float) Math.toDegrees(armXRot);
    }

    /** What to turn the item by at the hand for {@link #heldLean}, where vanilla would have it turn with the arm. */
    public static float heldTurn(float armXRot) {
        return (float) Math.toDegrees(armXRot - HOLDING_ARM_X_ROT) + heldLean(armXRot);
    }

    /** The placement turned by these angles that puts the model's {@code point} at {@code where}. */
    private static Placement at(float[] where, float[] point, float pitch, float yaw, float roll, float lean,
                                float scale) {
        float[] p = modelToSpace(new Placement(0F, 0F, 0F, pitch, yaw, roll, lean), point, scale);
        return new Placement(where[0] - p[0], where[1] - p[1], where[2] - p[2], pitch, yaw, roll, lean);
    }

    /** The arm's turn while it holds an item (vanilla's ITEM arm pose), as the model part's xRot in radians. */
    public static final float HOLDING_ARM_X_ROT = -(float) (Math.PI / 10.0);
    /** How much of the arm's swing a held transmitter follows ({@link #heldLean}). */
    private static final float HELD_SWING = 0.35F;
    /** Where vanilla puts a held item's origin, in the right arm's own space, in pixels (x mirrored for the left). */
    private static final float[] HELD_ORIGIN = {-1F, 10F, -2F};

    /**
     * Where the hand holds the item ({@link TransmitterShape#palm}), in root space, for the arm whose shoulder is at
     * {@code shoulder}.
     */
    public static float[] heldHand(TransmitterShape shape, float[] shoulder, boolean rightHand) {
        return heldHand(shape, shoulder, rightHand, 0F, 0F, HOLDING_ARM_X_ROT);
    }

    /** {@link #heldHand} for an arm turned {zRot, yRot, xRot}. */
    public static float[] heldHand(TransmitterShape shape, float[] shoulder, boolean rightHand, float zRot, float yRot,
                                   float xRot) {
        float[] d = GogglesRig.rotateZYX(zRot, yRot, xRot,
                new float[]{rightHand ? HELD_ORIGIN[0] : -HELD_ORIGIN[0], HELD_ORIGIN[1],
                        HELD_ORIGIN[2] + shape.palm()});
        return new float[]{shoulder[0] + d[0], shoulder[1] + d[1], shoulder[2] + d[2]};
    }

    /**
     * The placement for a frame. {@code inHand} is where the item was when equipping began ({@link #inHand} or
     * {@link #viewInHand}); {@code hang}, {@code hold} and {@code carry} are the poses for the space at hand.
     */
    public static Placement place(TransmitterMotion.Frame frame, Placement hang, Placement hold, Placement carry,
                                  Placement inHand) {
        Placement placement = hang.lerp(hold, frame.lift());
        if (frame.carry() > 0F) {
            placement = placement.lerp(inHand.lerp(carry, frame.carryHand()), frame.carry());
        }
        return placement.pitched(frame.swing());
    }

    /** A model-space point in the placement's space, at {@code scale} units per model pixel. */
    public static float[] modelToSpace(Placement placement, float[] model, float scale) {
        float[] v = {(model[0] - PIVOT[0]) * scale, (model[1] - PIVOT[1]) * scale, (model[2] - PIVOT[2]) * scale};
        v = rotateX(v, (float) Math.toRadians(placement.pitch()));
        v = rotateY(v, (float) Math.toRadians(placement.yaw()));
        v = rotateZ(v, (float) Math.toRadians(placement.roll()));
        v = rotateX(v, (float) Math.toRadians(placement.lean()));
        return new float[]{placement.x() + v[0], placement.y() + v[1], placement.z() + v[2]};
    }

    /* Hands. */

    /**
     * Where a hand is on the transmitter while it is raised, in use or lowered, in model space: from its hold
     * towards its grip in use by the frame's {@code pilot} for that hand, and from there, for the right hand, towards
     * the antenna it opens by the frame's {@code rightAntenna}, or towards the case's button and then its lid's latch
     * by the frame's {@code casing} and {@code lidHand}.
     */
    public static float[] handTarget(TransmitterShape shape, boolean right, TransmitterMotion.Frame frame, float[] sticks) {
        float[] target = lerp(shape.hold(right), shape.grip(right, sticks), right ? frame.rightPilot() : frame.leftPilot());
        if (!right) {
            return target;
        }
        if (shape.rightAntenna() != null && frame.rightAntenna() > 0F) {
            target = lerp(target, shape.rightAntenna().grab(frame.antenna()), frame.rightAntenna());
        }
        if (shape.button() != null && frame.casing().hand() > 0F) {
            target = lerp(target, shape.button().palm(frame.casing().reach(), frame.casing().button()), frame.casing().hand());
        }
        if (shape.hasKeypad() && frame.lidHand() > 0F) {
            target = lerp(target, shape.keypad().grab(frame.keypad()), frame.lidHand());
        }
        return target;
    }

    /** A stick's rotation for its tilt, in degrees about x then z of the model, as the studio draws it. */
    public static float[] stickRotation(float stickX, float stickY) {
        return new float[]{-stickY * STICK_TILT_DEGREES, -stickX * STICK_TILT_DEGREES};
    }

    /** Where the strap hand is along its way over the head, in rig space. */
    public static float[] strapPath(boolean rightHand, float progress) {
        float side = rightHand ? 1F : -1F;
        float p = Math.max(0F, Math.min(1F, progress)) * (STRAP_PATH.length - 1);
        int i = Math.min((int) p, STRAP_PATH.length - 2);
        float f = p - i;
        float[] a = STRAP_PATH[i];
        float[] b = STRAP_PATH[i + 1];
        return new float[]{side * lerp(a[0], b[0], f), lerp(a[1], b[1], f), lerp(a[2], b[2], f)};
    }

    /** The strap's point mirrored to the player's {@code rightSide}. */
    public static float[] side(float[] rightSidePoint, boolean rightSide) {
        return new float[]{rightSide ? rightSidePoint[0] : -rightSidePoint[0], rightSidePoint[1], rightSidePoint[2]};
    }

    /* Between spaces. */

    /** A rig-space point in root space, for the body part's rotation {zRot, yRot, xRot} and pivot. */
    public static float[] rigToRoot(float[] rig, float[] bodyRotation, float[] bodyPivot) {
        float[] p = GogglesRig.rotateZYX(bodyRotation[0], bodyRotation[1], bodyRotation[2],
                new float[]{-rig[0], -rig[1], rig[2]});
        return new float[]{bodyPivot[0] + p[0], bodyPivot[1] + p[1], bodyPivot[2] + p[2]};
    }

    /** The inverse of {@link #rigToRoot}. */
    public static float[] rootToRig(float[] root, float[] bodyRotation, float[] bodyPivot) {
        float[] v = {root[0] - bodyPivot[0], root[1] - bodyPivot[1], root[2] - bodyPivot[2]};
        v = rotateZ(v, -bodyRotation[0]);
        v = rotateY(v, -bodyRotation[1]);
        v = rotateX(v, -bodyRotation[2]);
        return new float[]{-v[0], -v[1], v[2]};
    }

    /** Where the {@code right} or left shoulder is on a body with this rotation {zRot, yRot, xRot} and pivot, root space. */
    public static float[] shoulderOnBody(boolean right, float[] bodyRotation, float[] bodyPivot) {
        return rigToRoot(new float[]{right ? GogglesRig.SHOULDER_X : -GogglesRig.SHOULDER_X, -GogglesRig.SHOULDER_Y, 0F},
                bodyRotation, bodyPivot);
    }

    /** Where the hand ends for an arm at {@code shoulder} turned {zRot, yRot, xRot}, in root space. */
    public static float[] handEnd(float[] shoulder, float zRot, float yRot, float xRot) {
        float[] d = GogglesRig.rotateZYX(zRot, yRot, xRot, new float[]{0F, GogglesRig.ARM_LENGTH, 0F});
        return new float[]{shoulder[0] + d[0], shoulder[1] + d[1], shoulder[2] + d[2]};
    }

    /** How far from the shoulder a first-person palm may be and still look as if it held the thing, and the longest lean. */
    private static final float VIEW_REACH = 12F;
    /** The same for a hand that has to be seen touching: the arm's length less half a palm, which lands on the target. */
    private static final float VIEW_TOUCH = 8F;
    private static final float MAX_LEAN = 3F;

    /**
     * The shoulder of a first-person arm that leans towards {@code target} when it is too far to hold: the T3 case is
     * held further away than the others, so that its open lid stays under the crosshair, and the T1's mast swings away
     * from the player. Root space, by {@code reach}.
     *
     * @param touch 1 for a hand that has to land on its target, like the one on the button, 0 for one that holds
     */
    public static float[] lean(float[] shoulder, float[] target, float reach, float touch) {
        float x = target[0] - shoulder[0];
        float y = target[1] - shoulder[1];
        float z = target[2] - shoulder[2];
        float distance = (float) Math.sqrt(x * x + y * y + z * z);
        float lean = Math.min(MAX_LEAN, Math.max(0F, distance - lerp(VIEW_REACH, VIEW_TOUCH, touch))) * reach;
        return lean == 0F ? shoulder : new float[]{shoulder[0] + x / distance * lean, shoulder[1] + y / distance * lean,
                shoulder[2] + z / distance * lean};
    }

    /** The arm rotation {xRot, yRot} that points an arm at {@code shoulder} towards {@code target}, root space. */
    public static float[] aim(float[] shoulder, float[] target) {
        return GogglesRig.armAngles(target[0] - shoulder[0], target[1] - shoulder[1], target[2] - shoulder[2]);
    }

    /** The sideways direction of a ribbon from {@code a} to {@code b} lying on a surface facing {@code normal}. */
    public static float[] ribbonSide(float[] a, float[] b, float[] normal) {
        float[] d = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        float[] s = {d[1] * normal[2] - d[2] * normal[1], d[2] * normal[0] - d[0] * normal[2],
                d[0] * normal[1] - d[1] * normal[0]};
        float length = (float) Math.sqrt(s[0] * s[0] + s[1] * s[1] + s[2] * s[2]);
        if (length < 1.0E-5F) {
            return new float[]{1F, 0F, 0F};
        }
        return new float[]{s[0] / length, s[1] / length, s[2] / length};
    }

    /* Rotations, right-handed, as PoseStack applies them. */

    static float[] rotateX(float[] v, float a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new float[]{v[0], (float) (v[1] * c - v[2] * s), (float) (v[1] * s + v[2] * c)};
    }

    static float[] rotateY(float[] v, float a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new float[]{(float) (v[0] * c + v[2] * s), v[1], (float) (-v[0] * s + v[2] * c)};
    }

    static float[] rotateZ(float[] v, float a) {
        double c = Math.cos(a), s = Math.sin(a);
        return new float[]{(float) (v[0] * c - v[1] * s), (float) (v[0] * s + v[1] * c), v[2]};
    }

    static float[] lerp(float[] a, float[] b, float amount) {
        return new float[]{lerp(a[0], b[0], amount), lerp(a[1], b[1], amount), lerp(a[2], b[2], amount)};
    }

    static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }
}
