package com.radaeli.create_rc.transmitter;

/**
 * How a worn transmitter moves between hanging from the neck (hands free) and held up at the chest with the
 * antenna open (in use). Each motion is a pure timeline in ticks, sampled the same way on every client, in third
 * and first person, as {@code GogglesMotion} is for the goggles.
 *
 * <ul>
 *     <li>{@link #EQUIP}: put on from the hand. The hand that held the item brings the transmitter to the chest,
 *     the other hand takes the strap over the head to the neck, then the first lets go and the transmitter drops to
 *     its hanging place with a damped swing.</li>
 *     <li>{@link #ACTIVATE}: the left hand takes the transmitter and brings it up, the right hand pulls the antenna
 *     out to its full length, then moves onto the right stick.</li>
 *     <li>{@link #DEACTIVATE}: the reverse. The right hand leaves the stick and pushes the antenna in, the left
 *     hand lowers the transmitter and lets it hang.</li>
 *     <li>{@link #SET_HANG} and {@link #SET_ACTIVE}: no animation, for players seen after the motion happened and
 *     for changes the player did not ask for.</li>
 * </ul>
 *
 * <p>Sampled values, all 0 to 1 unless said otherwise:
 * <ul>
 *     <li>{@code lift}: from hanging (0) to held up (1).</li>
 *     <li>{@code carry}: how much the transmitter follows the equipping hand instead of hanging or being held;
 *     {@code carryHand} goes from where the item was in the hand (0) to the chest (1).</li>
 *     <li>{@code swing}: an extra pitch in degrees, the damped swing after the transmitter is let go.</li>
 *     <li>{@code antenna}: from retracted (0) to fully out (1).</li>
 *     <li>{@code left} and {@code right}: how far each arm left its own pose for the transmitter; the right one goes
 *     to the antenna tip and, by {@code rightOnStick}, from there to the right stick.</li>
 *     <li>{@code hold}: the equipping hand on the transmitter's side; {@code strapHand} the other hand on the
 *     strap, {@code strapPath} how far it took the strap along its way over the head, {@code strapOn} whether the
 *     strap already lies on the neck.</li>
 *     <li>{@code bow}: the head bowed and tilted away from the strap hand, to let the strap over it: it goes down
 *     before the strap reaches the forehead and comes back up as the strap drops behind the head.</li>
 * </ul>
 * Pure: no Minecraft classes.
 */
public enum TransmitterMotion {
    EQUIP(44F),
    ACTIVATE(30F),
    DEACTIVATE(30F),
    SET_HANG(0F),
    SET_ACTIVE(0F);

    /** EQUIP: the head starts to bow, a little before the strap comes up to the forehead. */
    public static final float BOW_TICK = 6F;
    /** EQUIP: the strap is past the crown and the head comes back up. */
    public static final float UNBOW_TICK = 19F;
    /** EQUIP: the strap settles on the neck. */
    public static final float STRAP_ON_TICK = 26F;
    /** EQUIP: the hand lets go and the transmitter lands at its hanging place. */
    public static final float RELEASE_TICK = 30F;
    public static final float LANDED_TICK = 34F;
    /** ACTIVATE: the antenna is fully out; DEACTIVATE: fully in. */
    public static final float ANTENNA_OUT_TICK = 23F;
    public static final float ANTENNA_IN_TICK = 15F;
    /** DEACTIVATE: the transmitter hangs again. */
    public static final float HUNG_TICK = 25F;

    private final float length;

    TransmitterMotion(float length) {
        this.length = length;
    }

    /** Duration in ticks; 0 for the motions without animation. */
    public float length() {
        return length;
    }

    public boolean animated() {
        return length > 0F;
    }

    /** Whether the transmitter ends held up and in use. */
    public boolean endsActive() {
        return this == ACTIVATE || this == SET_ACTIVE;
    }

    /** The ticks at which this motion makes a sound: a strap settling, an antenna locking, a landing. */
    public float[] soundTicks() {
        return switch (this) {
            case EQUIP -> new float[]{STRAP_ON_TICK, LANDED_TICK};
            case ACTIVATE -> new float[]{ANTENNA_OUT_TICK};
            case DEACTIVATE -> new float[]{ANTENNA_IN_TICK, HUNG_TICK};
            default -> new float[0];
        };
    }

    /** The pose at {@code ticks} since the motion started; clamped to the motion's length. */
    public Frame sample(float ticks) {
        float t = Math.max(0F, Math.min(ticks, length));
        return switch (this) {
            case EQUIP -> {
                float carryHand = ramp(t, 0F, 5F);
                float hold = t < RELEASE_TICK ? carryHand : 1F - ramp(t, RELEASE_TICK + 1F, RELEASE_TICK + 7F);
                float strapHand = ramp(t, 3F, 8F) * (1F - ramp(t, STRAP_ON_TICK, STRAP_ON_TICK + 6F));
                float strapPath = ramp(t, 8F, STRAP_ON_TICK);
                float strapOn = ramp(t, STRAP_ON_TICK - 2F, STRAP_ON_TICK + 1F);
                float fall = clamp((t - RELEASE_TICK) / (LANDED_TICK - RELEASE_TICK));
                float carry = 1F - fall * fall;
                float swing = settle(t - LANDED_TICK, 10F, 3F, 1.2F);
                float bow = ramp(t, BOW_TICK, BOW_TICK + 5F) * (1F - ramp(t, UNBOW_TICK, UNBOW_TICK + 6F));
                yield new Frame(0F, carry, carryHand, swing, 0F, 0F, 0F, 0F, hold, strapHand, strapPath, strapOn, bow);
            }
            case ACTIVATE -> new Frame(ramp(t, 4F, 11F), 0F, 0F, 0F, ramp(t, 15F, ANTENNA_OUT_TICK),
                    ramp(t, 0F, 5F), ramp(t, 9F, 14F), ramp(t, 24F, 30F), 0F, 0F, 0F, 1F, 0F);
            case DEACTIVATE -> new Frame(1F - ramp(t, 18F, HUNG_TICK), 0F, 0F, settle(t - HUNG_TICK, 6F, 2.5F, 1.3F),
                    1F - ramp(t, 7F, ANTENNA_IN_TICK), 1F - ramp(t, 23F, 29F), 1F - ramp(t, 16F, 22F),
                    1F - ramp(t, 0F, 6F), 0F, 0F, 0F, 1F, 0F);
            case SET_ACTIVE -> Frame.ACTIVE;
            case SET_HANG -> Frame.HANGING;
        };
    }

    /** {@link #ease} of where {@code t} is between {@code from} and {@code to}. */
    static float ramp(float t, float from, float to) {
        return ease((t - from) / (to - from));
    }

    /** A damped swing after a landing at {@code t} = 0: 0 before, then oscillating out to nothing. */
    static float settle(float t, float amplitude, float decay, float speed) {
        if (t <= 0F) {
            return 0F;
        }
        return amplitude * (float) (Math.exp(-t / decay) * Math.sin(t * speed));
    }

    static float clamp(float x) {
        return Math.max(0F, Math.min(1F, x));
    }

    /** Cubic ease in and out on [0, 1]. */
    static float ease(float x) {
        float v = clamp(x);
        return v < 0.5F ? 4F * v * v * v : 1F - (float) Math.pow(-2F * v + 2F, 3) / 2F;
    }

    /** One sampled pose; see the class comment for each value. */
    public record Frame(float lift, float carry, float carryHand, float swing, float antenna, float left, float right,
                        float rightOnStick, float hold, float strapHand, float strapPath, float strapOn, float bow) {
        public static final Frame HANGING = new Frame(0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F, 0F);
        public static final Frame ACTIVE = new Frame(1F, 0F, 0F, 0F, 1F, 1F, 1F, 1F, 0F, 0F, 0F, 1F, 0F);

        /** Whether either arm is busy with the transmitter. */
        public boolean handsBusy() {
            return left > 0.05F || right > 0.05F || hold > 0.05F || strapHand > 0.05F;
        }

        /** Whether the transmitter is somewhere in front of the eyes in first person. */
        public boolean inView() {
            return lift > 0.001F || carry > 0.001F || strapHand > 0.001F;
        }
    }
}
