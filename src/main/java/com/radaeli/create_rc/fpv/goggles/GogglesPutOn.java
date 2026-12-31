package com.radaeli.create_rc.fpv.goggles;

/**
 * Putting the goggles on from the hand. The hand that holds them by the side of the frame brings them up in front of the
 * face to the forehead, turning them upright ({@link GogglesHold}), their strap swinging open over the lenses, and keeps
 * them there while the other hand takes the strap over the crown and down behind the head, which bows a little for it.
 * The strap stretches on the way, as elastic does, or it would go
 * through the crown. Pure: a timeline in ticks and its geometry, in the spaces of {@link GogglesRig}.
 */
public final class GogglesPutOn {
    /** The goggles are upright, on their way up. */
    private static final float UPRIGHT_TICK = 9F;
    /** The strap is open in front, before they reach the head. */
    private static final float OPEN_TICK = 7F;
    /** The goggles reach the forehead. */
    public static final float LANDED_TICK = 12F;
    /** The other hand has the strap and starts to take it back. */
    public static final float STRAP_TICK = 16F;
    /** The strap snaps on behind the head. */
    public static final float STRAP_ON_TICK = 28F;
    public static final float LENGTH = 38F;

    /** How far the strap opens, about its ends on the goggles: up from behind the head and over to the front. */
    public static final float OPEN_DEGREES = 150F;
    private static final float STRETCH = 0.28F;
    /** Where the strap is joined to the goggles, in goggles space. */
    public static final float STRAP_Y = 9F;
    public static final float STRAP_Z = 4F;
    /** The strap's back corner, where the hand holds it. */
    private static final float STRAP_END_Z = 12.5F;
    private static final float STRAP_SIDE = 4.5F;

    /** From the chest, where the hand holds them, to the forehead, and how far from the face they pass. */
    private static final float CARRY_DOWN = 16F;
    private static final float CARRY_FORWARD = 1F;
    private static final float CARRY_CLEARANCE = 7F;

    public static final float BOW_DEGREES = 16F;

    private GogglesPutOn() {
    }

    /**
     * One sampled pose.
     *
     * @param held      1 turned as the held item is, 0 upright
     * @param carry     1 with the goggles in the hand at the chest, 0 on the forehead
     * @param open      1 with the strap open in front, 0 around the head
     * @param hold      how far the arm that brought them left its own pose for them
     * @param strapHand the same for the arm that takes the strap
     * @param bow       how much the head bows, 0 to 1
     */
    public record Pose(float held, float carry, float open, float hold, float strapHand, float bow) {
    }

    public static Pose sample(float ticks) {
        float t = Math.max(0F, Math.min(ticks, LENGTH));
        float held = 1F - ramp(t, 0F, UPRIGHT_TICK);
        float carry = 1F - ramp(t, 1F, LANDED_TICK);
        float open = ramp(t, 0F, OPEN_TICK) * (1F - ramp(t, STRAP_TICK, STRAP_ON_TICK));
        float hold = ramp(t, 0F, 3F) * (1F - ramp(t, STRAP_ON_TICK, STRAP_ON_TICK + 7F));
        float strapHand = ramp(t, LANDED_TICK - 3F, STRAP_TICK) * (1F - ramp(t, STRAP_ON_TICK + 1F, LENGTH));
        float bow = ramp(t, LANDED_TICK, STRAP_TICK + 4F) * (1F - ramp(t, STRAP_ON_TICK - 2F, LENGTH - 2F));
        return new Pose(held, carry, open, hold, strapHand, bow);
    }

    private static float ramp(float t, float from, float to) {
        return GogglesMotion.ease((t - from) / (to - from));
    }

    /** How far the goggles are from the forehead in first person, {y, z} in goggles space. */
    public static float[] offset(float carry) {
        return new float[]{-CARRY_DOWN * carry,
                -CARRY_FORWARD * carry - CARRY_CLEARANCE * (float) Math.sin(Math.PI * carry)};
    }

    /** The strap's angle about its ends, in degrees: 0 around the head, 90 straight up. */
    public static float strapDegrees(float open) {
        return OPEN_DEGREES * open;
    }

    /** How much longer the strap is than at rest. */
    public static float stretch(float open) {
        return 1F + STRETCH * (float) Math.sin(Math.PI * Math.max(0F, Math.min(1F, open)));
    }

    /**
     * How much wider the strap is while it goes on. Swung open it passes over the sides of the frame, which is exactly as
     * wide, and the two would flicker.
     */
    public static final float WIDER = 1.01F;

    /** Where a point of the strap is, {y, z} in goggles space, with the goggles on the forehead. */
    public static float[] strapPoint(float open, float y, float z) {
        double angle = Math.toRadians(strapDegrees(open));
        double dy = y - STRAP_Y;
        double dz = (z - STRAP_Z) * stretch(open);
        return new float[]{(float) (STRAP_Y + dy * Math.cos(angle) + dz * Math.sin(angle)),
                (float) (STRAP_Z - dy * Math.sin(angle) + dz * Math.cos(angle))};
    }

    /** Where the hand on the player's right or left holds the strap, in goggles space. */
    public static float[] strapHeldAt(float open, boolean rightArm) {
        float[] at = strapPoint(open, STRAP_Y, STRAP_END_Z);
        return new float[]{8F + (rightArm ? STRAP_SIDE : -STRAP_SIDE), at[0], at[1]};
    }

    /**
     * The rotation {xRot, zRot}, yRot 0, that points a raised arm at a direction. Unlike
     * {@link GogglesRig#armAngles} it goes on smoothly as the hand passes from in front of the shoulder to behind it.
     */
    public static float[] raisedArmAngles(float dx, float dy, float dz) {
        double xRot = Math.atan2(dz, -Math.hypot(dx, dy));
        if (xRot > 0) {
            xRot -= 2 * Math.PI;
        }
        return new float[]{(float) xRot, (float) Math.atan2(dx, -dy)};
    }

    /* First person: the goggles come up from below the view, pass in front of the eyes and leave at its top. */

    private static final float VIEW_EDGE = 1.12F;

    /** How far further up and forward than on the head the goggles are drawn, {y, z} in goggles space. */
    public static float[] viewOffset(float carry) {
        float up = (1F - carry) * (1F - carry);
        return new float[]{9F * up, -4F * up};
    }

    /**
     * Where the hand that brings them goes on the screen, given where their grip is: with them past the top, it moves
     * out to the edge, so that the forearm does not fill the view while the strap goes on.
     */
    public static float[] holdOnScreen(float carry, float[] grip, boolean rightArm) {
        float out = (1F - carry) * (1F - carry) * (1F - carry);
        float edge = rightArm ? VIEW_EDGE : -VIEW_EDGE;
        return new float[]{grip[0] + (edge - grip[0]) * out, Math.max(-1.6F, Math.min(1.5F, grip[1]))};
    }

    /** Where the hand with the strap goes on the screen, {x, y} from -1 to 1: up at the side and out of its top. */
    public static float[] strapOnScreen(float open, boolean rightArm) {
        float x = VIEW_EDGE - 0.35F * open;
        return new float[]{rightArm ? x : -x, 0.7F + 0.9F * (1F - open)};
    }
}
