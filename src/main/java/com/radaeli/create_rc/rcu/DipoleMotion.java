package com.radaeli.create_rc.rcu;

/**
 * The RCU's two built-in dipoles: they stand on the crown while the RCU has no antenna, and sink into it once one is
 * installed, which takes over their job. The GPS leaves them standing. Going down is quick, as the new part drops in;
 * coming back up waits for the old part to lift out, then rises with a small overshoot. Pure.
 */
public final class DipoleMotion {
    /** Ticks to sink, the wait before rising, and ticks to rise. */
    public static final float RETRACT_TICKS = 8F;
    public static final float EXTEND_DELAY = 6F;
    public static final float EXTEND_TICKS = 10F;
    /** How far the dipoles sink, in model pixels: their whole height, into the crown. */
    public static final float DEPTH = 4F;

    private DipoleMotion() {
    }

    /** Whether the dipoles are down: an antenna is installed. */
    public static boolean retracted(int antennaTier) {
        return antennaTier > 0;
    }

    /**
     * How far out the dipoles stand {@code age} ticks after they were told to go {@code retracted}: 1 standing, 0
     * inside the crown, a little past 1 during the overshoot. A negative or infinite age is at rest.
     */
    public static float extension(boolean retracted, float age) {
        if (retracted) {
            return 1F - ease(age / RETRACT_TICKS);
        }
        float t = (age - EXTEND_DELAY) / EXTEND_TICKS;
        if (t <= 0F) {
            return 0F;
        }
        return t >= 1F ? 1F : backOut(t);
    }

    /** How far below their standing place the dipoles are, in model pixels, for {@code extension}. */
    public static float drop(float extension) {
        return (1F - extension) * DEPTH;
    }

    private static float ease(float t) {
        t = Math.max(0F, Math.min(1F, t));
        return t * t * (3F - 2F * t);
    }

    /** Ease-out with a small overshoot past 1 before settling. */
    private static float backOut(float t) {
        float c = 1.7F;
        float u = Math.max(0F, Math.min(1F, t)) - 1F;
        return 1F + (c + 1F) * u * u * u + c * u * u;
    }
}
