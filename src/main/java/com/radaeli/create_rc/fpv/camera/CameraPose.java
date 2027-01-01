package com.radaeli.create_rc.fpv.camera;

import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * The local transform of an FPV camera block (PRD 9.3): where its lens is and where it looks, relative to the
 * structure that holds it. The world pose is the structure's (interpolated) pose times this, computed with
 * quaternions throughout; no Euler angles are involved (ARQUITETURA D07).
 *
 * <p>Conventions, matching Minecraft's {@code Camera}: the view looks along local -Z with +Y up, and a rotation
 * {@code q} orients the view so that {@code q * (0, 0, -1)} is the look direction. The block's facing is given
 * as a unit vector (the {@code Direction}'s normal) so that this class stays free of game types.
 *
 * <p>A camera is mounted by its base ({@link #mount}) and its head turns up and down in the fork that holds it
 * ({@link #viewRotation}). The up vector of a horizontal camera is world +Y. One facing straight up or down also has a
 * heading, the way it looks once its head is turned level: the image stays upright on the way there, so a camera facing
 * down has its heading at the top of the image, and one facing up has it at the bottom. Turned the other way the head is
 * upside down, and only the picture is rolled back ({@link #imageRotation}).
 */
public final class CameraPose {
    /** How far in front of the block face the lens sits, in blocks, so the block itself is never in view. */
    public static final double LENS_OFFSET = 0.0625;

    private CameraPose() {
    }

    /**
     * The rotation from a camera looking north to one mounted along {@code facing}, as the block state turns the model.
     *
     * @param headingX the heading's east step, of use only to a camera facing up or down
     * @param headingZ the heading's south step
     */
    public static Quaterniond mount(int facingX, int facingY, int facingZ, int headingX, int headingZ) {
        Vector3d forward = new Vector3d(facingX, facingY, facingZ);
        Vector3d up = facingY == 0 ? new Vector3d(0, 1, 0) : new Vector3d(-facingY * headingX, 0, -facingY * headingZ);
        // lookAlong builds the rotation that takes the direction to -Z (a view matrix); its inverse orients the view.
        return new Quaterniond().lookAlong(forward, up).conjugate();
    }

    /** The view rotation of a mounted camera whose head is pitched by {@code pitch} degrees ({@link CameraAngle#pitch}). */
    public static Quaterniond viewRotation(Quaterniondc mount, double pitch) {
        return new Quaterniond(mount).rotateX(Math.toRadians(pitch));
    }

    /**
     * The rotation of the picture taken by a head at {@code view}: the head's own, rolled by {@code roll} degrees about
     * the way it looks ({@link #imageRoll}).
     */
    public static Quaterniond imageRotation(Quaterniondc view, double roll) {
        return new Quaterniond(view).rotateZ(Math.toRadians(roll));
    }

    /**
     * Half a turn for a head that hangs upside down ({@link CameraAngle#invertsImage}), so that the image is never
     * inverted, and none otherwise.
     */
    public static double imageRoll(int facingY, int pitch) {
        return CameraAngle.invertsImage(facingY, pitch) ? 180 : 0;
    }

    /** The lens position in the holder's local (plot or world) coordinates. The pins are at the block's centre. */
    public static Vector3d lensPosition(int blockX, int blockY, int blockZ, Quaterniondc view) {
        return view.transform(new Vector3d(0, 0, -(0.5 + LENS_OFFSET))).add(blockX + 0.5, blockY + 0.5, blockZ + 0.5);
    }

    /** World position of the lens, given the holder's pose: {@code orientation * ((local - pivot) * scale) + position}. */
    public static Vector3d worldPosition(Vector3dc local, Vector3dc position, Quaterniondc orientation,
                                         Vector3dc pivot, Vector3dc scale) {
        Vector3d result = new Vector3d(local).sub(pivot).mul(scale);
        orientation.transform(result);
        return result.add(position);
    }

    /** World view rotation: the holder's orientation applied after the camera's local rotation. */
    public static Quaternionf worldRotation(Quaterniondc holder, Quaterniondc local) {
        Quaterniond combined = new Quaterniond(holder).mul(local);
        return new Quaternionf((float) combined.x, (float) combined.y, (float) combined.z, (float) combined.w);
    }
}
