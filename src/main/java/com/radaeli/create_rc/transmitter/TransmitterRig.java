package com.radaeli.create_rc.transmitter;

import com.radaeli.create_rc.fpv.goggles.GogglesRig;

/**
 * Geometry of the T2 transmitter on the player: where it hangs, where it is held, where the hands grip it, how the
 * sticks and the telescopic antenna move, and the way the strap goes over the head. Shared by the third-person
 * layer, the arms and the first-person view. Pure: no Minecraft classes.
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

    /*
     * The strap hooks onto both rear corners of the top edge: a steel lug fills the notch between the body and the
     * cheek, its ring sticking out sideways, model space for the left corner (mirrored, x -> 16 - x, on the right).
     */
    private static final float[][] LEFT_LUG = {{0F, 2.3F, 3F}, {1F, 3.9F, 4F}};
    private static final float[][] LEFT_RING = {{-0.7F, 2.6F, 3.15F}, {0F, 3.6F, 3.85F}};
    private static final float[] LEFT_HOOK = {-0.35F, 3.1F, 3.5F};

    /** Hanging from the neck, on the belly, slightly nose down. */
    public static final Placement HANG = new Placement(0F, -6.7F, -6.6F, -8F, 0F, 0F);
    /** Held up at the lower chest, the face turned towards the eyes. */
    public static final Placement HOLD = new Placement(0F, -5.2F, -7.9F, 38F, 0F, 0F);

    /* The telescopic antenna (DESIGN-CONTROLE T2): four sections of 6 out of the sleeve's back face, then the tip. */
    public static final float ANTENNA_BASE_Z = 3F;
    public static final int ANTENNA_SECTIONS = 4;
    public static final float ANTENNA_SECTION_LENGTH = 6F;
    public static final float ANTENNA_X = 14F;
    public static final float ANTENNA_Y = 5F;
    /**
     * The antenna's part models are exported this far along +z (blockbench/export-transmitter.mjs): out, the antenna
     * reaches past -16, which Minecraft's model format refuses.
     */
    public static final float ANTENNA_MODEL_SHIFT = 16F;

    /* The sticks: pivot at the base of the stem, tilting up to 20 degrees (D6). */
    public static final float[] LEFT_STICK = {4.5F, 4F, 7.5F};
    public static final float[] RIGHT_STICK = {11.5F, 4F, 7.5F};
    public static final float STICK_TILT_DEGREES = 20F;
    /** How far the cap of a stick moves at full tilt, which the thumb follows. */
    private static final float THUMB_TRAVEL = 1.1F;

    /** Where each hand holds the transmitter in use, in model space: the cheek, thumb over its stick. */
    private static final float[] LEFT_GRIP = {1F, 3F, 9F};
    private static final float[] RIGHT_GRIP = {15F, 3F, 9F};
    /** Where the equipping hand holds it by the side. */
    private static final float[] LEFT_SIDE = {-0.5F, 2F, 8F};
    private static final float[] RIGHT_SIDE = {16.5F, 2F, 8F};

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

    /** Where the transmitter is and how it is turned: anchor (the eye) and angles in degrees. */
    public record Placement(float x, float y, float z, float pitch, float yaw, float roll) {
        public Placement lerp(Placement to, float amount) {
            return new Placement(TransmitterRig.lerp(x, to.x, amount), TransmitterRig.lerp(y, to.y, amount),
                    TransmitterRig.lerp(z, to.z, amount), TransmitterRig.lerp(pitch, to.pitch, amount),
                    TransmitterRig.lerp(yaw, to.yaw, amount), TransmitterRig.lerp(roll, to.roll, amount));
        }

        public Placement pitched(float degrees) {
            return new Placement(x, y, z, pitch + degrees, yaw, roll);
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
    public static Placement viewInHand(boolean rightHand) {
        float side = rightHand ? 1F : -1F;
        return new Placement(side * 0.4F, -0.38F, -0.8F, 40F, -side * 18F, 0F);
    }

    /**
     * Where the item is in the hand when equipping begins: hanging upright from the hand by its side grip, face
     * towards the leg, as the held item's display transforms draw it ({@code hand} from {@link #heldHand}, in rig
     * space). blockbench/transmitter-t2/held-display.mjs solves those transforms from this placement.
     */
    public static Placement inHand(float[] hand, boolean rightHand) {
        float[] grip = modelToSpace(new Placement(0F, 0F, 0F, 0F, 0F, rightHand ? 90F : -90F), sideGrip(rightHand), SCALE);
        return new Placement(hand[0] - grip[0], hand[1] - grip[1], hand[2] - grip[2], 0F, 0F, rightHand ? 90F : -90F);
    }

    /** The arm's turn while it holds an item (vanilla's ITEM arm pose), as the model part's xRot in radians. */
    public static final float HOLDING_ARM_X_ROT = -(float) (Math.PI / 10.0);
    /** Where vanilla puts a held item's origin, in the right arm's own space, in pixels (x mirrored for the left). */
    private static final float[] HELD_ORIGIN = {-1F, 10F, -2F};

    /** Where a held item's origin is, in root space, for the arm whose shoulder is at {@code shoulder}. */
    public static float[] heldHand(float[] shoulder, boolean rightHand) {
        float[] d = GogglesRig.rotateZYX(0F, 0F, HOLDING_ARM_X_ROT,
                new float[]{rightHand ? HELD_ORIGIN[0] : -HELD_ORIGIN[0], HELD_ORIGIN[1], HELD_ORIGIN[2]});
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
        return new float[]{placement.x() + v[0], placement.y() + v[1], placement.z() + v[2]};
    }

    /* The strap's hooks. */

    /** Where the strap's snap hook takes the lug's ring at the {@code right} rear corner, in model space. */
    public static float[] hook(boolean right) {
        return right ? mirror(LEFT_HOOK) : LEFT_HOOK.clone();
    }

    /** The boxes of the lug at the {@code right} rear corner, {from, to} each, in model space: the lug, its ring. */
    public static float[][][] lug(boolean right) {
        float[][][] boxes = {LEFT_LUG, LEFT_RING};
        float[][][] out = new float[boxes.length][][];
        for (int i = 0; i < boxes.length; i++) {
            float[] from = boxes[i][0];
            float[] to = boxes[i][1];
            out[i] = right ? new float[][]{{16F - to[0], from[1], from[2]}, {16F - from[0], to[1], to[2]}}
                    : new float[][]{from.clone(), to.clone()};
        }
        return out;
    }

    private static float[] mirror(float[] model) {
        return new float[]{16F - model[0], model[1], model[2]};
    }

    /* Hands. */

    /**
     * Where a hand holds the transmitter in use, in model space, following its stick: the thumb rides the cap.
     *
     * @param stickX the stick's tilt to the right, -1 to 1
     * @param stickY the stick's tilt forward (up on the stick), -1 to 1
     */
    public static float[] grip(boolean rightHand, float stickX, float stickY) {
        float[] base = rightHand ? RIGHT_GRIP : LEFT_GRIP;
        return new float[]{base[0] + stickX * THUMB_TRAVEL, base[1], base[2] - stickY * THUMB_TRAVEL};
    }

    /** Where the equipping hand holds the transmitter, by its side, in model space. */
    public static float[] sideGrip(boolean rightHand) {
        return (rightHand ? RIGHT_SIDE : LEFT_SIDE).clone();
    }

    /** The antenna tip's centre, in model space, for an extension from 0 (in) to 1 (out). */
    public static float[] antennaTip(float extension) {
        return new float[]{ANTENNA_X, ANTENNA_Y, ANTENNA_BASE_Z - ANTENNA_SECTIONS * visibleSection(extension) - 0.5F};
    }

    /** How much of each section shows: 1 when retracted, the whole section when out. */
    public static float visibleSection(float extension) {
        float e = Math.max(0F, Math.min(1F, extension));
        return 1F + (ANTENNA_SECTION_LENGTH - 1F) * e;
    }

    /**
     * How a section (0 is the one next to the sleeve) is drawn: its model, modelled out at full length, is moved
     * so its front face sits at {@code front} and squeezed along z to the length that shows.
     *
     * @return {front of the drawn section, front of the modelled section, z scale}
     */
    public static float[] sectionTransform(int section, float extension) {
        float visible = visibleSection(extension);
        return new float[]{ANTENNA_BASE_Z - (section + 1) * visible,
                ANTENNA_BASE_Z - (section + 1) * ANTENNA_SECTION_LENGTH, visible / ANTENNA_SECTION_LENGTH};
    }

    /** How far the tip moves along z from where it is modelled (fully out). */
    public static float tipShift(float extension) {
        return ANTENNA_SECTIONS * (ANTENNA_SECTION_LENGTH - visibleSection(extension));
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

    /** Where the hand ends for an arm at {@code shoulder} turned {zRot, yRot, xRot}, in root space. */
    public static float[] handEnd(float[] shoulder, float zRot, float yRot, float xRot) {
        float[] d = GogglesRig.rotateZYX(zRot, yRot, xRot, new float[]{0F, GogglesRig.ARM_LENGTH, 0F});
        return new float[]{shoulder[0] + d[0], shoulder[1] + d[1], shoulder[2] + d[2]};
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

    static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }
}
