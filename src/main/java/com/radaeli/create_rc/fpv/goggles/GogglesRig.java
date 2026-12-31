package com.radaeli.create_rc.fpv.goggles;

/**
 * Geometry of the goggles on the player model, shared by the third-person rendering and the first-person arm.
 * Pure: no Minecraft classes, so it is tested without the game.
 *
 * <p>Three spaces are used, all in model pixels (1/16 of a model unit):
 * <ul>
 *     <li><b>Goggles space</b>: the block-model coordinates of the worn goggles (0 to 16, y up, the lenses at
 *     low z), centred on the head.</li>
 *     <li><b>Head space</b>: the head part's own space (y down, the face towards -z, the neck at the origin).
 *     Head space = (8 - x, 4 - y, z - 8) of goggles space.</li>
 *     <li><b>Root space</b>: the player model's root, where the arm and head pivots live. A point of head space
 *     is {@code headPivot + R(head) * p}, with {@code R = Rz * Ry * Rx} as {@code ModelPart} rotates.</li>
 * </ul>
 *
 * <p>The optic part goes from the forehead (hinge 0) to the eyes (hinge 1, as modelled): it slides down, leaning less
 * and less back, with the lenses always facing forward, and stands off the brow on the way. The rest is far enough
 * forward for the optic's back to clear the straps' ends, which start at z 4. The straps stay on the head.
 */
public final class GogglesRig {
    /** The axis along x the optic leans about, in goggles space. */
    public static final float PIVOT_Y = 6F;
    public static final float PIVOT_Z = 4F;
    /** How far back it leans at rest, how far up and forward it is there, and how far off the brow it passes. */
    public static final float REST_ANGLE_DEGREES = 18F;
    private static final float REST_LIFT = 3F;
    private static final float REST_FORWARD = 0.4F;
    private static final float STAND_OFF = 1F;

    /** Where the free hand holds the optic, in goggles space: its outer side, half-way up and deep. */
    private static final float GRIP_X_RIGHT = 13.5F;
    private static final float GRIP_X_LEFT = 2.5F;
    private static final float GRIP_Y = 8F;
    private static final float GRIP_Z = 2.5F;

    /** From the shoulder pivot to the palm, along the arm. */
    public static final float ARM_LENGTH = 9F;
    /** The arm pivots of the player model, in root space; mirrored on x for the left arm. */
    public static final float SHOULDER_X = 5F;
    public static final float SHOULDER_Y = 2F;

    /**
     * The camera in head space: on the head's centre line, above the neck by the eye height (1.62) less the
     * height of the neck (1.501 model units at the player's 0.9375 scale), in pixels.
     */
    public static final float EYE_Y = -(1.62F - 1.501F * 0.9375F) / 0.9375F * 16F;
    /** Blocks per model pixel for a player. */
    public static final float PIXEL = 0.9375F / 16F;
    /** The field of view of the hand pass, in degrees: vanilla draws hands with 70, whatever the option. */
    public static final float HAND_FOV_DEGREES = 70F;

    private GogglesRig() {
    }

    /** The optic's angle about the pivot, in degrees: the top goes back. */
    public static float angleDegrees(float hinge) {
        return REST_ANGLE_DEGREES * (1F - hinge);
    }

    /** How far up the optic is from where it is modelled. */
    public static float lift(float hinge) {
        return REST_LIFT * (1F - hinge);
    }

    /** How far off the face, towards low z; a hinge below 0, lifted off the forehead, stands off too. */
    public static float forward(float hinge) {
        return REST_FORWARD * (1F - hinge) + STAND_OFF * (float) Math.abs(Math.sin(Math.PI * hinge));
    }

    /** Where a point of the optic is, as {y, z} of goggles space. */
    public static float[] place(float hinge, float y, float z) {
        double angle = Math.toRadians(angleDegrees(hinge));
        double dy = y - PIVOT_Y;
        double dz = z - PIVOT_Z;
        return new float[]{(float) (PIVOT_Y + lift(hinge) + dy * Math.cos(angle) - dz * Math.sin(angle)),
                (float) (PIVOT_Z - forward(hinge) + dy * Math.sin(angle) + dz * Math.cos(angle))};
    }

    /** Where the hand holds the optic, in head space, for the arm on the player's right or left. */
    public static float[] gripInHead(float hinge, boolean rightArm) {
        float[] at = place(hinge, GRIP_Y, GRIP_Z);
        return new float[]{8F - (rightArm ? GRIP_X_RIGHT : GRIP_X_LEFT), 4F - at[0], at[1] - 8F};
    }

    /** {@code R(z, y, x) * v}: rotation about x first, then y, then z, as {@code ModelPart} does. */
    public static float[] rotateZYX(float zRot, float yRot, float xRot, float[] v) {
        double cx = Math.cos(xRot);
        double sx = Math.sin(xRot);
        double x1 = v[0];
        double y1 = v[1] * cx - v[2] * sx;
        double z1 = v[1] * sx + v[2] * cx;
        double cy = Math.cos(yRot);
        double sy = Math.sin(yRot);
        double x2 = x1 * cy + z1 * sy;
        double z2 = -x1 * sy + z1 * cy;
        double cz = Math.cos(zRot);
        double sz = Math.sin(zRot);
        return new float[]{(float) (x2 * cz - y1 * sz), (float) (x2 * sz + y1 * cz), (float) z2};
    }

    /**
     * The arm rotation that points the arm (which hangs along +y) at {@code direction}, as {xRot, yRot} with
     * zRot 0: the arm is raised forward by xRot and swung sideways by yRot, the way vanilla poses reaching arms.
     */
    public static float[] armAngles(float dx, float dy, float dz) {
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length < 1.0E-6) {
            return new float[]{0F, 0F};
        }
        double ny = Math.max(-1D, Math.min(1D, dy / length));
        double xRot = -Math.acos(ny);
        double yRot = Math.abs(Math.sin(xRot)) < 1.0E-6 ? 0D : Math.atan2(-dx, -dz);
        return new float[]{(float) xRot, (float) yRot};
    }

    /** The direction the arm points for these angles, as {@code ModelPart} would draw it (zRot 0). */
    public static float[] armDirection(float xRot, float yRot) {
        return rotateZYX(0F, yRot, xRot, new float[]{0F, 1F, 0F});
    }

    /**
     * The arm pose that brings the hand to the goggles in third person.
     *
     * @param head     the head part's rotation {zRot, yRot, xRot} and pivot {x, y, z}, in root space
     * @param shoulder the arm's pivot, in root space
     * @return {xRot, yRot}
     */
    public static float[] reachInThirdPerson(float hinge, boolean rightArm, float[] headRotation,
                                             float[] headPivot, float[] shoulder) {
        float[] grip = rotateZYX(headRotation[0], headRotation[1], headRotation[2], gripInHead(hinge, rightArm));
        return armAngles(headPivot[0] + grip[0] - shoulder[0], headPivot[1] + grip[1] - shoulder[1],
                headPivot[2] + grip[2] - shoulder[2]);
    }

    /* First person. */

    /**
     * Camera space (blocks, y up, looking down -z, the eye at the origin) of a root-space point, for a player
     * looking {@code pitch} radians down. The body is upright under the head; only the pitch turns the head.
     */
    public static float[] rootToView(float[] root, float pitch) {
        float[] head = rotateZYX(0F, 0F, -pitch, root);
        return new float[]{-(head[0]) * PIXEL, -(head[1] - EYE_Y) * PIXEL, head[2] * PIXEL};
    }

    /** The inverse of {@link #rootToView}. */
    public static float[] viewToRoot(float[] view, float pitch) {
        float[] head = {-view[0] / PIXEL, EYE_Y - view[1] / PIXEL, view[2] / PIXEL};
        return rotateZYX(0F, 0F, pitch, head);
    }

    /**
     * The first-person shoulder, in camera space: just outside the side edge of the screen, a little below the
     * eye and in front of it, fixed to the camera like vanilla hands. The real shoulder is right under the camera,
     * so an arm drawn from there would sweep across most of the screen; from here it comes in from the side and
     * only the forearm and the hand are seen.
     */
    public static final float VIEW_SHOULDER_X = 0.62F;
    public static final float VIEW_SHOULDER_Y = -0.15F;
    public static final float VIEW_SHOULDER_Z = -0.3F;

    /** The first-person shoulder pivot, in root space (the camera looks straight ahead). */
    public static float[] firstPersonShoulder(boolean rightArm) {
        return viewToRoot(new float[]{rightArm ? VIEW_SHOULDER_X : -VIEW_SHOULDER_X, VIEW_SHOULDER_Y, VIEW_SHOULDER_Z},
                0F);
    }

    /**
     * The arm pose that puts the palm on the screen point ({@code ndcX}, {@code ndcY}) of the hand pass, in
     * normalised device coordinates (-1 to 1, y up), from {@link #firstPersonShoulder}. The palm sits where the
     * ray through that point is one arm's length from the shoulder, so the hand is drawn exactly there; out of
     * reach, the closest point is used.
     *
     * @return {xRot, yRot}
     */
    public static float[] reachInFirstPerson(boolean rightArm, float ndcX, float ndcY, float aspect) {
        float[] shoulder = firstPersonShoulder(rightArm);
        float[] target = viewToRoot(palmOnScreen(shoulder, 0F, ndcX, ndcY, aspect), 0F);
        return armAngles(target[0] - shoulder[0], target[1] - shoulder[1], target[2] - shoulder[2]);
    }

    /** Where a point of the head's space is on the screen of the hand pass, {x, y} from -1 to 1, for a view straight ahead. */
    public static float[] screenOf(float[] inHead, float aspect) {
        return screenOfView(rootToView(inHead, 0F), aspect);
    }

    /** The same for a point of camera space. */
    public static float[] screenOfView(float[] view, float aspect) {
        double depth = Math.max(0.05D, -view[2]) * Math.tan(Math.toRadians(HAND_FOV_DEGREES) / 2D);
        return new float[]{(float) (view[0] / (depth * aspect)), (float) (view[1] / depth)};
    }

    /** The camera-space point on the ray through the screen point that is one arm's length from the shoulder. */
    static float[] palmOnScreen(float[] shoulderRoot, float pitch, float ndcX, float ndcY, float aspect) {
        double tan = Math.tan(Math.toRadians(HAND_FOV_DEGREES) / 2D);
        double rx = ndcX * tan * aspect;
        double ry = ndcY * tan;
        double rz = -1D;
        float[] s = rootToView(shoulderRoot, pitch);
        double rr = rx * rx + ry * ry + rz * rz;
        double rs = rx * s[0] + ry * s[1] + rz * s[2];
        double ss = s[0] * s[0] + s[1] * s[1] + s[2] * s[2];
        double reach = ARM_LENGTH * PIXEL;
        double disc = rs * rs - rr * (ss - reach * reach);
        double depth = disc < 0D ? rs / rr : (rs + Math.sqrt(disc)) / rr;
        depth = Math.max(depth, 0.06D);
        return new float[]{(float) (rx * depth), (float) (ry * depth), (float) (rz * depth)};
    }

    /**
     * Where the palm goes on the screen in first person, vertically, while the goggles cover {@code curtain} of
     * it: above the top edge while they are still up, then on the lower edge of the goggles as it moves.
     */
    public static float palmScreenY(float curtain) {
        float c = Math.max(0F, Math.min(1F, curtain));
        float above = 1F - c;
        return 1F - 2F * c + 0.3F * above * above;
    }

    /** Where the palm goes on the screen in first person, horizontally: near the arm's own edge. */
    public static float palmScreenX(boolean rightArm) {
        return rightArm ? 0.82F : -0.82F;
    }

    /**
     * A first-person arm's own space in camera space, as a column-major 4x4 matrix. In the arm's space the shoulder is
     * the origin and the arm hangs along -y, x to the right and z towards the viewer, in blocks of the player model.
     */
    public static float[] armToView(float[] shoulder, float xRot, float yRot) {
        float[] origin = rootToView(shoulder, 0F);
        float[] out = new float[16];
        for (int axis = 0; axis < 3; axis++) {
            // The arm part's own space has x and y the other way round, as root space has to camera space.
            float[] unit = {axis == 0 ? -1F : 0F, axis == 1 ? -1F : 0F, axis == 2 ? 1F : 0F};
            float[] turned = rotateZYX(0F, yRot, xRot, unit);
            out[axis * 4] = -turned[0] * PIXEL * 16F;
            out[axis * 4 + 1] = -turned[1] * PIXEL * 16F;
            out[axis * 4 + 2] = turned[2] * PIXEL * 16F;
        }
        System.arraycopy(origin, 0, out, 12, 3);
        out[15] = 1F;
        return out;
    }
}
