package com.radaeli.create_rc.transmitter;

/**
 * How a worn transmitter moves between hanging from the neck (hands free) and held up at the chest with the
 * antenna open (in use). Each motion is a pure timeline in ticks, sampled the same way on every client, in third
 * and first person, as {@code GogglesMotion} is for the goggles.
 *
 * <p>Putting it on is the same for every tier; raising and lowering it depend on the tier's antennas and keypad
 * ({@link TransmitterShape}), so a motion is sampled for a tier.
 *
 * <ul>
 *     <li>{@link #EQUIP}: put on from the hand. The hand that held the item brings the transmitter to the chest,
 *     the other hand takes the strap over the head to the neck, then the first lets go and the transmitter drops to
 *     its hanging place with a damped swing.</li>
 *     <li>{@link #ACTIVATE}: the left hand takes the transmitter and brings it up, the right hand pulls the antenna
 *     out to its full length (T1: swings the folded mast up), then moves onto its grip in use.</li>
 *     <li>{@link #DEACTIVATE}: the reverse. The right hand leaves its grip and pushes the antenna in (T1: folds the
 *     mast down to the left), the left hand lowers the transmitter and lets it hang.</li>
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
 *     <li>{@code antenna}: the antenna the right hand opens, from stowed (0) to fully out (1); {@code antennaLeft}
 *     the one the left hand opens (T3).</li>
 *     <li>{@code keypad}: the keypad (T3), from closed (0) to open (1). It opens by itself, with the hands holding the
 *     transmitter, as the last thing before the hands go to their grips in use.</li>
 *     <li>{@code left} and {@code right}: how far each arm left its own pose for the transmitter. Where on it each
 *     hand goes ({@link TransmitterRig#handTarget}): from its hold to its grip in use by {@code leftPilot} and
 *     {@code rightPilot}, and from there to the antenna it opens by {@code leftAntenna} and {@code rightAntenna}.</li>
 *     <li>{@code hold}: the equipping hand on the transmitter's side; {@code strapHand} the other hand on the
 *     strap, {@code strapPath} how far it took the strap along its way over the head, {@code strapOn} whether the
 *     strap already lies on the neck.</li>
 *     <li>{@code bow}: the head bowed and tilted away from the strap hand, to let the strap over it: it goes down
 *     before the strap reaches the forehead and comes back up as the strap drops behind the head.</li>
 * </ul>
 * Pure: no Minecraft classes.
 */
public enum TransmitterMotion {
    EQUIP,
    ACTIVATE,
    DEACTIVATE,
    SET_HANG,
    SET_ACTIVE;

    /** EQUIP: the head starts to bow, a little before the strap comes up to the forehead. */
    public static final float BOW_TICK = 6F;
    /** EQUIP: the strap is past the crown and the head comes back up. */
    public static final float UNBOW_TICK = 19F;
    /** EQUIP: the strap settles on the neck. */
    public static final float STRAP_ON_TICK = 26F;
    /** EQUIP: the hand lets go and the transmitter lands at its hanging place. */
    public static final float RELEASE_TICK = 30F;
    public static final float LANDED_TICK = 34F;
    public static final float EQUIP_LENGTH = 44F;

    /** One antenna (T1, T2), ACTIVATE: the antenna is fully out; DEACTIVATE: fully in, then hanging again. */
    public static final float ANTENNA_OUT_TICK = 23F;
    public static final float ANTENNA_IN_TICK = 15F;
    public static final float HUNG_TICK = 25F;
    public static final float ONE_ANTENNA_LENGTH = 30F;

    /*
     * Two antennas and the keypad (T3). Raising: the left hand takes it up, the right opens its antenna and then holds
     * it while the left opens the other; the keypad opens; both hands go to their grips. Lowering is the reverse.
     */
    public static final float T3_RIGHT_OUT_TICK = 23F;
    public static final float T3_LEFT_OUT_TICK = 42F;
    public static final float T3_KEYPAD_OPEN_TICK = 53F;
    public static final float T3_ACTIVATE_LENGTH = 60F;
    public static final float T3_KEYPAD_CLOSED_TICK = 15F;
    public static final float T3_LEFT_IN_TICK = 28F;
    public static final float T3_RIGHT_IN_TICK = 46F;
    public static final float T3_HUNG_TICK = 56F;
    public static final float T3_DEACTIVATE_LENGTH = 62F;

    /** What a {@link Cue} sounds like. */
    public enum Sound {
        STRAP_ON, LANDED, ANTENNA_OUT, ANTENNA_IN, KEYPAD_OPEN, KEYPAD_CLOSED, HUNG
    }

    /** A sound at a tick of a motion. */
    public record Cue(float tick, Sound sound) {
    }

    /** Duration in ticks for a tier; 0 for the motions without animation. */
    public float length(TransmitterTier tier) {
        boolean two = twoAntennas(tier);
        return switch (this) {
            case EQUIP -> EQUIP_LENGTH;
            case ACTIVATE -> two ? T3_ACTIVATE_LENGTH : ONE_ANTENNA_LENGTH;
            case DEACTIVATE -> two ? T3_DEACTIVATE_LENGTH : ONE_ANTENNA_LENGTH;
            case SET_HANG, SET_ACTIVE -> 0F;
        };
    }

    public boolean animated() {
        return this == EQUIP || this == ACTIVATE || this == DEACTIVATE;
    }

    /** Whether the transmitter ends held up and in use. */
    public boolean endsActive() {
        return this == ACTIVATE || this == SET_ACTIVE;
    }

    /** The sounds of this motion for a tier: a strap settling, an antenna locking, a keypad, a landing. */
    public Cue[] cues(TransmitterTier tier) {
        boolean two = twoAntennas(tier);
        return switch (this) {
            case EQUIP -> new Cue[]{new Cue(STRAP_ON_TICK, Sound.STRAP_ON), new Cue(LANDED_TICK, Sound.LANDED)};
            case ACTIVATE -> two
                    ? new Cue[]{new Cue(T3_RIGHT_OUT_TICK, Sound.ANTENNA_OUT), new Cue(T3_LEFT_OUT_TICK, Sound.ANTENNA_OUT),
                    new Cue(T3_KEYPAD_OPEN_TICK, Sound.KEYPAD_OPEN)}
                    : new Cue[]{new Cue(ANTENNA_OUT_TICK, Sound.ANTENNA_OUT)};
            case DEACTIVATE -> two
                    ? new Cue[]{new Cue(T3_KEYPAD_CLOSED_TICK, Sound.KEYPAD_CLOSED), new Cue(T3_LEFT_IN_TICK, Sound.ANTENNA_IN),
                    new Cue(T3_RIGHT_IN_TICK, Sound.ANTENNA_IN), new Cue(T3_HUNG_TICK, Sound.HUNG)}
                    : new Cue[]{new Cue(ANTENNA_IN_TICK, Sound.ANTENNA_IN), new Cue(HUNG_TICK, Sound.HUNG)};
            default -> new Cue[0];
        };
    }

    /** The pose of a {@code tier} transmitter at {@code ticks} since the motion started; clamped to its length. */
    public Frame sample(TransmitterTier tier, float ticks) {
        float t = Math.max(0F, Math.min(ticks, length(tier)));
        boolean two = twoAntennas(tier);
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
                yield new Frame(0F, carry, carryHand, swing, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, hold, strapHand,
                        strapPath, strapOn, bow);
            }
            case ACTIVATE -> two ? activateTwo(t) : activateOne(t);
            case DEACTIVATE -> two ? deactivateTwo(t) : deactivateOne(t);
            case SET_ACTIVE -> Frame.active(tier);
            case SET_HANG -> Frame.HANGING;
        };
    }

    private static boolean twoAntennas(TransmitterTier tier) {
        return tier != null && tier.shape().leftAntenna() != null;
    }

    /* One antenna: the left hand raises it, the right opens the antenna, then takes its grip. */

    private static Frame activateOne(float t) {
        float left = ramp(t, 0F, 5F);
        float right = ramp(t, 9F, 14F);
        float rightAntenna = right > 0F ? 1F - ramp(t, 24F, 30F) : 0F;
        return new Frame(ramp(t, 4F, 11F), 0F, 0F, 0F, ramp(t, 15F, ANTENNA_OUT_TICK), 0F, 0F, left, right, left, right,
                0F, rightAntenna, 0F, 0F, 0F, 1F, 0F);
    }

    private static Frame deactivateOne(float t) {
        float left = 1F - ramp(t, 23F, 29F);
        float right = 1F - ramp(t, 16F, 22F);
        float rightAntenna = right > 0F ? ramp(t, 0F, 6F) : 0F;
        return new Frame(1F - ramp(t, 18F, HUNG_TICK), 0F, 0F, settle(t - HUNG_TICK, 6F, 2.5F, 1.3F),
                1F - ramp(t, 7F, ANTENNA_IN_TICK), 0F, 0F, left, right, left, right, 0F, rightAntenna, 0F, 0F, 0F, 1F, 0F);
    }

    /* Two antennas and the keypad (T3). */

    private static Frame activateTwo(float t) {
        float right = ramp(t, 9F, 14F);
        float rightAntenna = right > 0F ? 1F - ramp(t, 24F, 28F) : 0F;
        float leftAntenna = ramp(t, 28F, 33F) * (1F - ramp(t, T3_LEFT_OUT_TICK, T3_LEFT_OUT_TICK + 4F));
        float pilot = ramp(t, 54F, T3_ACTIVATE_LENGTH);
        return new Frame(ramp(t, 4F, 11F), 0F, 0F, 0F, ramp(t, 15F, T3_RIGHT_OUT_TICK), ramp(t, 34F, T3_LEFT_OUT_TICK),
                ramp(t, 46F, T3_KEYPAD_OPEN_TICK), ramp(t, 0F, 5F), right, pilot, pilot, leftAntenna, rightAntenna,
                0F, 0F, 0F, 1F, 0F);
    }

    private static Frame deactivateTwo(float t) {
        float right = 1F - ramp(t, 47F, 52F);
        float rightAntenna = right > 0F ? ramp(t, 33F, 38F) : 0F;
        float leftAntenna = ramp(t, T3_KEYPAD_CLOSED_TICK, 20F) * (1F - ramp(t, 29F, 33F));
        float pilot = 1F - ramp(t, 0F, 6F);
        return new Frame(1F - ramp(t, 49F, T3_HUNG_TICK), 0F, 0F, settle(t - T3_HUNG_TICK, 6F, 2.5F, 1.3F),
                1F - ramp(t, 39F, T3_RIGHT_IN_TICK), 1F - ramp(t, 21F, T3_LEFT_IN_TICK),
                1F - ramp(t, 7F, T3_KEYPAD_CLOSED_TICK), 1F - ramp(t, 56F, 61F), right, pilot, pilot, leftAntenna,
                rightAntenna, 0F, 0F, 0F, 1F, 0F);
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
    public record Frame(float lift, float carry, float carryHand, float swing, float antenna, float antennaLeft,
                        float keypad, float left, float right, float leftPilot, float rightPilot, float leftAntenna,
                        float rightAntenna, float hold, float strapHand, float strapPath, float strapOn, float bow) {
        public static final Frame HANGING = new Frame(0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F,
                0F);

        /** Held up in use, every antenna out, the keypad open, if the tier has them. */
        public static Frame active(TransmitterTier tier) {
            TransmitterShape shape = tier == null ? TransmitterShape.INTERMEDIATE : tier.shape();
            return new Frame(1F, 0F, 0F, 0F, 1F, shape.leftAntenna() != null ? 1F : 0F, shape.hasKeypad() ? 1F : 0F,
                    1F, 1F, 1F, 1F, 0F, 0F, 0F, 0F, 0F, 1F, 0F);
        }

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
