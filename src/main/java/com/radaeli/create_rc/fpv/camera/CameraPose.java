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
 * <p>The up vector of the view is world +Y for horizontal facings. A camera facing straight up has north
 * (-Z) at the top of its image, and one facing straight down has south (+Z) at the top, so that turning a
 * horizontal camera to look up or down keeps the image continuous.
 */
public final class CameraPose {
    /** How far in front of the block face the lens sits, in blocks, so the block itself is never in view. */
    public static final double LENS_OFFSET = 0.0625;

    private CameraPose() {
    }

    /** The lens position in the holder's local (plot or world) coordinates. */
    public static Vector3d lensPosition(int blockX, int blockY, int blockZ, int facingX, int facingY, int facingZ) {
        double reach = 0.5 + LENS_OFFSET;
        return new Vector3d(blockX + 0.5 + facingX * reach, blockY + 0.5 + facingY * reach, blockZ + 0.5 + facingZ * reach);
    }

    /** The view rotation for a block facing along the given axis-aligned unit vector. */
    public static Quaterniond localRotation(int facingX, int facingY, int facingZ) {
        Vector3d forward = new Vector3d(facingX, facingY, facingZ);
        Vector3d up = facingY > 0 ? new Vector3d(0, 0, -1) : facingY < 0 ? new Vector3d(0, 0, 1) : new Vector3d(0, 1, 0);
        // lookAlong builds the rotation that takes the direction to -Z (a view matrix); its inverse orients the view.
        return new Quaterniond().lookAlong(forward, up).conjugate();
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
