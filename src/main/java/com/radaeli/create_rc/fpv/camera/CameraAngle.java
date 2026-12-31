package com.radaeli.create_rc.fpv.camera;

/**
 * How far a camera's head is turned in its fork, in whole steps. The angle the player sets is positive upwards on a
 * wall and, on a floor or a ceiling, towards the camera's heading, which keeps the horizon level; {@link #pitch} says
 * how the head turns in its own axes. Pure.
 */
public final class CameraAngle {
    public static final int MAX = 90;
    public static final int STEP = 5;

    private CameraAngle() {
    }

    /** {@code angle} on the step grid and in range. */
    public static int snap(int angle) {
        return Math.max(-MAX, Math.min(MAX, Math.round(angle / (float) STEP) * STEP));
    }

    /**
     * The head's pitch about the fork's pins, in degrees, positive towards the camera's own top.
     *
     * @param facingY the vertical step of the block's facing: 1 for a camera standing on its base
     */
    public static int pitch(int facingY, int angle) {
        return facingY > 0 ? -angle : angle;
    }

    /**
     * Whether a head at {@code pitch} ({@link #pitch}) sees the world upside down: on a floor or a ceiling, turned any
     * way back from its heading. A camera on a wall never does.
     */
    public static boolean invertsImage(int facingY, int pitch) {
        int angle = pitch(facingY, pitch); // turning the sign twice gives the angle back
        return facingY != 0 && angle < 0;
    }
}
