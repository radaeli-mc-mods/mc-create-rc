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
 *     out to its full length (T1: swings the folded mast away from the
 *     player until it locks), then moves onto its grip in use. The T3 case has a
 *     button instead: the right hand presses it gently, both antennas are fired at once, and it swings the lid open.</li>
 *     <li>{@link #DEACTIVATE}: the reverse. The right hand leaves its grip and pushes the antenna in (T1: folds the
 *     mast back along the body), the left hand lowers the transmitter and lets it hang. T3: the left hand takes the
 *     case from below, the right one shuts the lid, which lets the button out and pulls the antennas in, and both let
 *     go: the case drops to its hanging place.</li>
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
 *     <li>{@code antenna}: the antenna on the right, from stowed (0) to fully out (1); {@code antennaLeft} the one on
 *     the left (T3).</li>
 *     <li>{@code keypad}: the lid with the keypad (T3), from closed (0) to open (1). The right hand swings it by its
 *     latch ({@code lidHand}, how far that hand left its place for it), with the left one holding the case.</li>
 *     <li>{@code casing}: what only the T3 case does, see {@link Casing}.</li>
 *     <li>{@code left} and {@code right}: how far each arm left its own pose for the transmitter. Where on it each
 *     hand goes ({@link TransmitterRig#handTarget}): from its hold to its grip in use by {@code leftPilot} and
 *     {@code rightPilot}, and for the right one from there to the antenna it opens by {@code rightAntenna}.</li>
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
     * The case (T3). Raising: the left hand takes it up, the right one comes to rest on the button and presses it in,
     * the case giving way a little under it, and with the click the antennas are fired at once and lock. Then a beat:
     * the hand lifts off, the antennas swing out, their tips light up. Only then the lid is swung open and both hands
     * go to their grips. Lowering: the lid is shut, the button pops out and the antennas run in, the hands let go and
     * the case lands on its strap.
     */
    public static final float T3_TOUCH_TICK = 8F;
    public static final float T3_PRESS_TICK = 11F;
    public static final float T3_FIRED_TICK = 14F;
    public static final float T3_POWERED_TICK = 16.5F;
    public static final float T3_LID_TICK = 23F;
    public static final float T3_KEYPAD_OPEN_TICK = 28.5F;
    public static final float T3_ACTIVATE_LENGTH = 33F;
    public static final float T3_KEYPAD_CLOSED_TICK = 8F;
    public static final float T3_POP_TICK = 9F;
    public static final float T3_ANTENNAS_IN_TICK = 11.5F;
    public static final float T3_RELEASE_TICK = 12F;
    public static final float T3_HUNG_TICK = 15.5F;
    public static final float T3_DEACTIVATE_LENGTH = 25F;

    /** How far in the button is, in model pixels: about half of it while the case is in use, deeper under the hand. */
    public static final float BUTTON_IN_USE = 0.95F;
    public static final float BUTTON_PRESSED = 1.5F;

    /** The antennas' tips (T3) blink once every this many ticks while the transmitter is connected: 2 seconds. */
    public static final float BEACON_PERIOD = 40F;
    private static final float BLINK_RISE = 1.2F;
    private static final float BLINK_DECAY = 2.8F;

    /** What a {@link Cue} sounds like. */
    public enum Sound {
        STRAP_ON, LANDED, ANTENNA_OUT, ANTENNA_IN, BUTTON_PRESSED, ANTENNAS_FIRED, POWERED, KEYPAD_OPEN, KEYPAD_CLOSED,
        BUTTON_OUT, HUNG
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

    /** The sounds of this motion for a tier: a strap settling, a button, an antenna locking, a lid, a landing. */
    public Cue[] cues(TransmitterTier tier) {
        boolean two = twoAntennas(tier);
        return switch (this) {
            case EQUIP -> new Cue[]{new Cue(STRAP_ON_TICK, Sound.STRAP_ON), new Cue(LANDED_TICK, Sound.LANDED)};
            case ACTIVATE -> two
                    ? new Cue[]{new Cue(T3_PRESS_TICK, Sound.BUTTON_PRESSED), new Cue(T3_PRESS_TICK + 1F, Sound.ANTENNAS_FIRED),
                    new Cue(T3_FIRED_TICK, Sound.ANTENNA_OUT), new Cue(T3_POWERED_TICK, Sound.POWERED),
                    new Cue(T3_KEYPAD_OPEN_TICK, Sound.KEYPAD_OPEN)}
                    : new Cue[]{new Cue(ANTENNA_OUT_TICK, Sound.ANTENNA_OUT)};
            case DEACTIVATE -> two
                    ? new Cue[]{new Cue(T3_KEYPAD_CLOSED_TICK, Sound.KEYPAD_CLOSED), new Cue(T3_POP_TICK, Sound.BUTTON_OUT),
                    new Cue(T3_ANTENNAS_IN_TICK, Sound.ANTENNA_IN), new Cue(T3_HUNG_TICK, Sound.HUNG)}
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
                        strapPath, strapOn, bow, Casing.SHUT);
            }
            case ACTIVATE -> two ? raiseCase(tier, t) : activateOne(t, folds(tier));
            case DEACTIVATE -> two ? lowerCase(tier, t) : deactivateOne(t, folds(tier));
            case SET_ACTIVE -> Frame.active(tier);
            case SET_HANG -> Frame.HANGING;
        };
    }

    private static boolean twoAntennas(TransmitterTier tier) {
        return tier != null && tier.shape().leftAntenna() != null;
    }

    private static boolean folds(TransmitterTier tier) {
        return tier != null && tier.shape().rightAntenna() instanceof TransmitterShape.Folding;
    }

    /*
     * One antenna: the left hand raises it, the right opens the antenna, then takes its grip. The T1's mast swings
     * instead of sliding: it gathers speed, runs a little past open, and the lock nudges the whole transmitter.
     */

    private static Frame activateOne(float t, boolean folds) {
        float left = ramp(t, 0F, 5F);
        float right = ramp(t, 9F, 14F);
        float rightAntenna = right > 0F ? 1F - ramp(t, 24F, 30F) : 0F;
        float still = 1F - ramp(t, 26F, ONE_ANTENNA_LENGTH);
        float antenna = folds
                ? gather((t - 15F) / (ANTENNA_OUT_TICK - 15F)) + still * settle(t - ANTENNA_OUT_TICK, 0.09F, 1.4F, 1.5F)
                : ramp(t, 15F, ANTENNA_OUT_TICK);
        float nudge = folds ? still * settle(t - ANTENNA_OUT_TICK, -3F, 1.3F, 1.4F) : 0F;
        return new Frame(ramp(t, 4F, 11F), 0F, 0F, nudge, antenna, 0F, 0F, left, right, left, right,
                rightAntenna, 0F, 0F, 0F, 0F, 1F, 0F, Casing.SHUT);
    }

    private static Frame deactivateOne(float t, boolean folds) {
        float left = 1F - ramp(t, 23F, 29F);
        float right = 1F - ramp(t, 16F, 22F);
        float rightAntenna = right > 0F ? ramp(t, 0F, 6F) : 0F;
        // The folded mast meets the body and comes off it once, hardly.
        float antenna = folds
                ? 1F - gather((t - 7F) / (ANTENNA_IN_TICK - 7F))
                        + 0.05F * (float) Math.sin(Math.PI * clamp((t - ANTENNA_IN_TICK) / 2F))
                : 1F - ramp(t, 7F, ANTENNA_IN_TICK);
        float nudge = folds ? settle(t - ANTENNA_IN_TICK, 2F, 1.1F, 1.4F) : 0F;
        return new Frame(1F - ramp(t, 18F, HUNG_TICK), 0F, 0F, nudge + settle(t - HUNG_TICK, 6F, 2.5F, 1.3F),
                antenna, 0F, 0F, left, right, left, right, rightAntenna, 0F, 0F, 0F, 0F, 1F, 0F,
                Casing.SHUT);
    }

    /**
     * How bright the tips of the T3's antennas are, {@code ticks} after this motion started, from their beacon: a blink
     * every {@link #BEACON_PERIOD}, counted from the one that ends the powering up ({@link Casing#tips}). The caller
     * shows it only while the transmitter is connected.
     */
    public float beacon(TransmitterTier tier, float ticks) {
        if (!endsActive() || !twoAntennas(tier)) {
            return 0F;
        }
        float since = ticks - (this == ACTIVATE ? T3_POWERED_TICK : 0F) + BLINK_RISE;
        return since < BEACON_PERIOD ? 0F : blink(since % BEACON_PERIOD - BLINK_RISE);
    }

    /** One blink of the tips, brightest at {@code t} = 0: quick to light, slower to go out. */
    private static float blink(float t) {
        return ramp(t, -BLINK_RISE, 0F) * decay(t, BLINK_DECAY);
    }

    /* The case (T3): each touch answered by what it sets off. */

    private static Frame raiseCase(TransmitterTier tier, float t) {
        if (t <= 0F || t >= T3_ACTIVATE_LENGTH) {
            return t <= 0F ? Frame.HANGING : Frame.active(tier);
        }
        // The hand comes down slower and slower until it rests on the button, presses it in, stays an instant and
        // lifts off to its side, out of the way of what it set off.
        float reach = ramp(t, 3F, T3_TOUCH_TICK) + ramp(t, 12.6F, 17F);
        float button = BUTTON_PRESSED * ramp(t, T3_TOUCH_TICK, T3_PRESS_TICK)
                + (BUTTON_IN_USE - BUTTON_PRESSED) * ramp(t, 12.6F, 15.2F);
        // The case gives way under the hand and comes back with it, a small kick as the antennas lock, a dip as the
        // hand gathers to swing the lid, and a last nudge when the lid stops.
        float jolt = ramp(t, T3_TOUCH_TICK, T3_PRESS_TICK) * (1F - ramp(t, 12.2F, 16.5F))
                - settle(t - T3_FIRED_TICK, 1.2F, 2.2F, 1.2F)
                + ramp(t, 20F, T3_LID_TICK) * (1F - ramp(t, T3_LID_TICK, 26F))
                - settle(t - T3_KEYPAD_OPEN_TICK, 1.2F, 1.2F, 1.5F);
        float antennas = burst(t, T3_PRESS_TICK + 0.3F, T3_FIRED_TICK);
        float whip = settle(t - T3_FIRED_TICK + 0.7F, 6F, 3.6F, 1.4F);
        float tips = blink(t - T3_POWERED_TICK);
        float lidHand = ramp(t, 17.5F, 22.5F) * (1F - ramp(t, 26F, 31.5F));
        float lid = ramp(t, T3_LID_TICK, T3_KEYPAD_OPEN_TICK)
                - Math.abs(settle(t - T3_KEYPAD_OPEN_TICK, 0.07F, 1.1F, 1.5F));
        // Once the hand is on the lid it no longer goes back to the button, but to its grip.
        boolean pressed = t > T3_LID_TICK;
        return new Frame(ramp(t, 0.8F, 7F), 0F, 0F, 0F, antennas, antennas, lid, ramp(t, 0F, 3F), ramp(t, 1F, 5F),
                ramp(t, 27F, 32.5F), pressed ? 1F : 0F, 0F, lidHand, 0F, 0F, 0F, 1F, 0F,
                new Casing(button, pressed ? 0F : 1F, reach, 1F - ramp(t, 24F, 31F), jolt, whip, tips));
    }

    private static Frame lowerCase(TransmitterTier tier, float t) {
        if (t <= 0F || t >= T3_DEACTIVATE_LENGTH) {
            return t <= 0F ? Frame.active(tier) : Frame.HANGING;
        }
        // The lid is pushed over and falls shut; the button pops out past its rest and the antennas run in.
        float shut = clamp((t - 3F) / (T3_KEYPAD_CLOSED_TICK - 3F));
        float popped = t - T3_KEYPAD_CLOSED_TICK - 0.4F;
        float button = BUTTON_IN_USE * (1F - clamp(popped / 0.6F)) - settle(popped - 0.3F, 0.75F, 1F, 2F);
        float in = clamp((t - T3_KEYPAD_CLOSED_TICK - 0.6F) / (T3_ANTENNAS_IN_TICK - T3_KEYPAD_CLOSED_TICK - 0.6F));
        float jolt = settle(t - T3_KEYPAD_CLOSED_TICK, 2.6F, 1.4F, 1.3F) - settle(t - T3_ANTENNAS_IN_TICK, 1F, 1.2F, 1.4F)
                + settle(t - T3_HUNG_TICK, 2F, 1.6F, 1.4F);
        float hands = 1F - ramp(t, T3_RELEASE_TICK - 0.8F, T3_RELEASE_TICK + 3F);
        float fall = clamp((t - T3_RELEASE_TICK) / (T3_HUNG_TICK - T3_RELEASE_TICK));
        return new Frame(1F - fall * fall, 0F, 0F, settle(t - T3_HUNG_TICK, 11F, 2.6F, 1.2F), 1F - in * in, 1F - in * in,
                1F - (float) Math.pow(shut, 1.8), hands, hands, 1F - ramp(t, 0F, 3.5F), 1F, 0F, ramp(t, 0F, 3.4F),
                0F, 0F, 0F, 1F, 0F, new Casing(button, 0F, 0F, ramp(t, 0F, 4.5F), jolt,
                settle(t - T3_KEYPAD_CLOSED_TICK, -3F, 1.2F, 1.8F), 0F));
    }

    /** 1 at {@code t} = 0, dying out in about {@code time}. */
    private static float decay(float t, float time) {
        return (float) Math.exp(-Math.max(0F, t) / time);
    }

    /** Out like a shot and slowing down, from 0 at {@code from} to 1 at {@code to}. */
    private static float burst(float t, float from, float to) {
        float rest = 1F - clamp((t - from) / (to - from));
        return 1F - rest * rest * rest;
    }

    /** From rest to its fastest, on [0, 1]: what is swung until something stops it. */
    static float gather(float x) {
        float v = clamp(x);
        return v * v * (1.6F - 0.6F * v);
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

    /**
     * What only the T3 case does.
     *
     * @param button how far in the button is, in model pixels; below 0 it stands out past its rest
     * @param hand   how far the right hand left its place for the button
     * @param reach  where that hand is: over the button (0), on it (1), or lifted off it to its side (2)
     * @param near   held close, where the hands work on the closed case (1), or out where it is used (0)
     * @param jolt   how far a blow has knocked the case down, in model pixels, dying out
     * @param whip   how far the antennas bend up, in degrees, dying out
     * @param tips   the light of the antennas' tips as they power up, dying out
     */
    public record Casing(float button, float hand, float reach, float near, float jolt, float whip, float tips) {
        public static final Casing SHUT = new Casing(0F, 0F, 0F, 0F, 0F, 0F, 0F);
        /** In use: only the button is not at rest. */
        public static final Casing IN_USE = new Casing(BUTTON_IN_USE, 0F, 0F, 0F, 0F, 0F, 0F);
    }

    /** One sampled pose; see the class comment for each value. */
    public record Frame(float lift, float carry, float carryHand, float swing, float antenna, float antennaLeft,
                        float keypad, float left, float right, float leftPilot, float rightPilot, float rightAntenna,
                        float lidHand, float hold, float strapHand, float strapPath, float strapOn, float bow,
                        Casing casing) {
        public static final Frame HANGING = new Frame(0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, 1F,
                0F, Casing.SHUT);

        /** Held up in use, every antenna out, the keypad open, if the tier has them. */
        public static Frame active(TransmitterTier tier) {
            TransmitterShape shape = tier == null ? TransmitterShape.INTERMEDIATE : tier.shape();
            return new Frame(1F, 0F, 0F, 0F, 1F, shape.leftAntenna() != null ? 1F : 0F, shape.hasKeypad() ? 1F : 0F,
                    1F, 1F, 1F, 1F, 0F, 0F, 0F, 0F, 0F, 1F, 0F, shape.hasKeypad() ? Casing.IN_USE : Casing.SHUT);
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
