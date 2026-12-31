package com.radaeli.create_rc.fpv.goggles;

import com.radaeli.create_rc.transmitter.TransmitterRig;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The goggles in the hand, and their way from there to the head as they are put on. The hand holds the side of their
 * frame, the same place from the moment they are held until the strap is on, so nothing slides in it: at the player's
 * side the frame points forward and down, the strap hanging under it. The poses are the display transforms of the held
 * item ({@code fpv_goggles_worn_full.json}, from the display in the .bbmodel), so the animation starts exactly where the
 * hand had them.
 *
 * <p>Every matrix goes from goggles space ({@link GogglesRig}, the item model's pixels) to the player model's root
 * space, in pixels, or to camera space, in blocks. Pure: no Minecraft classes.
 */
public final class GogglesHold {
    /**
     * A display transform for the right hand; for the left vanilla mirrors it.
     *
     * @param rotation    about x, y and z, in degrees
     * @param translation in pixels
     */
    public record Display(float[] rotation, float[] translation, float scale) {
        private Matrix4f apply(Matrix4f matrix, boolean right) {
            float side = right ? 1F : -1F;
            return matrix.translate(side * translation[0], translation[1], translation[2])
                    .rotateXYZ((float) Math.toRadians(rotation[0]), (float) Math.toRadians(side * rotation[1]),
                            (float) Math.toRadians(side * rotation[2]))
                    .scale(scale).translate(-8F, -8F, -8F);
        }
    }

    public static final Display THIRD_PERSON = new Display(new float[]{137F, 0F, 90F}, new float[]{0F, -1.769F, -6.607F}, 0.85F);
    public static final Display FIRST_PERSON = new Display(new float[]{129.030F, 9.580F, 11.600F}, new float[]{-0.518F, -0.069F, -7.067F}, 0.7F);

    /** From where vanilla puts a held item to the middle of the palm, up the item's y axis, in pixels. */
    public static final float PALM = 2F;
    /** How much higher than its own Punchy!'s hand holds them, in blocks, to keep them in view. */
    private static final float PUNCHY_LIFT = 0.2F;

    private GogglesHold() {
    }

    /**
     * In the hand of an arm, in root space.
     *
     * @param arm  the arm's rotation {zRot, yRot, xRot}
     * @param turn how far they are turned about the palm, in degrees ({@code TransmitterRig.heldTurn}), for a player whose
     *             arms another mod poses
     */
    public static Matrix4f inHand(float[] shoulder, float[] arm, boolean right, float turn) {
        Matrix4f matrix = new Matrix4f().translation(shoulder[0], shoulder[1], shoulder[2]).rotateZYX(arm[0], arm[1], arm[2])
                .rotateX((float) (-Math.PI / 2)).rotateY((float) Math.PI).translate(right ? 1F : -1F, 2F, -10F)
                .translate(0F, -PALM, 0F).rotateX((float) Math.toRadians(turn)).translate(0F, PALM, 0F);
        return THIRD_PERSON.apply(matrix, right);
    }

    /** In vanilla's hand in first person, in camera space. */
    public static Matrix4f viewInHand(boolean right) {
        return FIRST_PERSON.apply(new Matrix4f().translation(right ? 0.56F : -0.56F, -0.52F, -0.72F).scale(1F / 16F), right);
    }

    /** In Punchy!'s hand, turned as in vanilla's, the frame in the palm; blockbench/punchy-held-poses.mjs solves it. */
    public static Matrix4f viewInPunchyHand(boolean right) {
        Matrix4f matrix = viewInHand(right);
        Vector3f grip = matrix.transformPosition(grip(1F, right));
        float[] hand = TransmitterRig.punchyHand(right);
        return new Matrix4f().translation(hand[0] - grip.x, hand[1] + PUNCHY_LIFT - grip.y, hand[2] - grip.z).mul(matrix);
    }

    /** On the forehead, in root space, for the head's rotation {zRot, yRot, xRot} and pivot. */
    public static Matrix4f onHead(float[] headRotation, float[] headPivot) {
        return onHead(headRotation, headPivot, new float[2]);
    }

    private static Matrix4f onHead(float[] headRotation, float[] headPivot, float[] offset) {
        return new Matrix4f().translation(headPivot[0], headPivot[1], headPivot[2])
                .rotateZYX(headRotation[0], headRotation[1], headRotation[2])
                .translate(0F, -4F, 0F).rotateZ((float) Math.PI).translate(-8F, offset[0] - 8F, offset[1] - 8F);
    }

    /** On the way to the forehead or on it in first person, in camera space. */
    public static Matrix4f viewOnHead(GogglesPutOn.Pose pose) {
        float[] offset = GogglesPutOn.offset(pose.carry());
        float[] further = GogglesPutOn.viewOffset(pose.carry());
        return new Matrix4f().scaling(GogglesRig.PIXEL).rotateZ((float) Math.PI).translate(0F, -GogglesRig.EYE_Y, 0F)
                .mul(onHead(new float[3], new float[3], new float[]{offset[0] + further[0], offset[1] + further[1]}));
    }

    /**
     * On the way from the hand to the head in third person: the hand carries them around its shoulder, in front of the
     * body, at the length of the arm, and turns them upright as they rise.
     */
    public static Matrix4f carried(Matrix4f onHead, Matrix4f inHand, float[] shoulder, GogglesPutOn.Pose pose, boolean right) {
        Vector3f to = onHead.transformPosition(grip(0F, right)).sub(shoulder[0], shoulder[1], shoulder[2]);
        Vector3f from = inHand.transformPosition(grip(1F, right)).sub(shoulder[0], shoulder[1], shoulder[2]);
        float carry = pose.carry();
        // About the shoulder's side to side axis: 0 straight down, a quarter turn forward.
        float angle = mix((float) Math.atan2(-to.z, to.y), (float) Math.atan2(-from.z, from.y), carry);
        float reach = mix((float) Math.hypot(to.y, to.z), (float) Math.hypot(from.y, from.z), carry);
        return turned(onHead, inHand, pose.held(), right, new Vector3f(shoulder[0] + mix(to.x, from.x, carry),
                shoulder[1] + reach * (float) Math.cos(angle), shoulder[2] - reach * (float) Math.sin(angle)));
    }

    /** The same in first person, from the hand to the way {@link #viewOnHead} has them pass. */
    public static Matrix4f viewCarried(Matrix4f onHead, Matrix4f inHand, GogglesPutOn.Pose pose, boolean right) {
        return turned(onHead, inHand, pose.held(), right,
                onHead.transformPosition(grip(pose.held(), right))
                        .lerp(inHand.transformPosition(grip(pose.held(), right)), pose.held()));
    }

    /** Turned in the hand between the two placements, their grip at {@code at}. */
    private static Matrix4f turned(Matrix4f onHead, Matrix4f inHand, float held, boolean right, Vector3f at) {
        Quaternionf turn = onHead.getUnnormalizedRotation(new Quaternionf())
                .slerp(inHand.getUnnormalizedRotation(new Quaternionf()), held);
        Vector3f grip = grip(held, right);
        return new Matrix4f().translation(at).rotate(turn)
                .scale(mix(onHead.getScale(new Vector3f()).x, inHand.getScale(new Vector3f()).x, held))
                .translate(-grip.x, -grip.y, -grip.z);
    }

    private static float mix(float from, float to, float amount) {
        return from + (to - from) * amount;
    }

    /**
     * Where the hand that brings them holds them, in goggles space: the side of the frame on its own side. It goes with
     * the frame, which slides up from where it is modelled ({@code held} 1) to where it rests on the forehead (0).
     */
    public static Vector3f grip(float held, boolean right) {
        float[] side = GogglesRig.gripInHead(held, right);
        return new Vector3f(8F - side[0], 4F - side[1], side[2] + 8F);
    }

    /** That hand's place, where {@code matrix} puts the goggles. */
    public static float[] gripAt(Matrix4f matrix, GogglesPutOn.Pose pose, boolean right) {
        Vector3f at = matrix.transformPosition(grip(pose.held(), right));
        return new float[]{at.x, at.y, at.z};
    }

    /** Where the other hand holds the strap, where {@code matrix} puts the goggles. */
    public static float[] strapAt(Matrix4f matrix, GogglesPutOn.Pose pose, boolean right) {
        Vector3f at = matrix.transformPosition(new Vector3f(GogglesPutOn.strapHeldAt(pose.open(), right)));
        return new float[]{at.x, at.y, at.z};
    }
}
