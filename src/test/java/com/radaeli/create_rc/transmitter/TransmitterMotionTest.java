package com.radaeli.create_rc.transmitter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class TransmitterMotionTest {
    private static final float EPSILON = 1.0E-4F;
    private static final TransmitterTier T2 = TransmitterTier.INTERMEDIATE;

    @Test
    void everyTierStartsHangingAndEndsInItsSteadyPoses() {
        for (TransmitterTier tier : TransmitterTier.values()) {
            assertEquals(TransmitterMotion.Frame.HANGING, TransmitterMotion.ACTIVATE.sample(tier, 0F), tier.name());
            assertEquals(TransmitterMotion.Frame.active(tier),
                    TransmitterMotion.ACTIVATE.sample(tier, TransmitterMotion.ACTIVATE.length(tier)), tier.name());
            assertEquals(TransmitterMotion.Frame.active(tier), TransmitterMotion.DEACTIVATE.sample(tier, 0F), tier.name());
            TransmitterMotion.Frame end = TransmitterMotion.DEACTIVATE.sample(tier, TransmitterMotion.DEACTIVATE.length(tier));
            assertEquals(0F, end.lift(), EPSILON);
            assertEquals(0F, end.antenna() + end.antennaLeft() + end.keypad(), EPSILON);
            assertFalse(end.handsBusy(), tier.name());
        }
    }

    @Test
    void activateEndsExactlyInTheSteadyActivePose() {
        assertEquals(TransmitterMotion.Frame.active(T2), TransmitterMotion.ACTIVATE.sample(T2, TransmitterMotion.ACTIVATE.length(T2)));
        assertEquals(TransmitterMotion.Frame.HANGING, TransmitterMotion.ACTIVATE.sample(T2, 0F));
    }

    @Test
    void deactivateEndsExactlyHanging() {
        TransmitterMotion.Frame end = TransmitterMotion.DEACTIVATE.sample(T2, TransmitterMotion.DEACTIVATE.length(T2));
        assertEquals(0F, end.lift(), EPSILON);
        assertEquals(0F, end.antenna(), EPSILON);
        assertFalse(end.handsBusy());
        assertEquals(TransmitterMotion.Frame.active(T2), TransmitterMotion.DEACTIVATE.sample(T2, 0F));
    }

    @Test
    void theLeftHandTakesTheTransmitterBeforeItRisesAndTheRightPullsTheAntenna() {
        for (float t = 0F; t <= TransmitterMotion.ACTIVATE.length(T2); t += 0.25F) {
            TransmitterMotion.Frame f = TransmitterMotion.ACTIVATE.sample(T2, t);
            if (f.lift() > 0F) {
                assertTrue(f.left() > 0.5F, "the left hand holds it while it rises, t=" + t);
            }
            if (f.antenna() > 0F && f.antenna() < 1F) {
                assertEquals(1F, f.right(), EPSILON, "the right hand is on the tip while it moves, t=" + t);
                assertEquals(1F, f.rightAntenna(), EPSILON, "and not on the stick yet, t=" + t);
                assertEquals(1F, f.lift(), EPSILON, "the antenna opens once the transmitter is up, t=" + t);
            }
        }
    }

    /** The T1's mast: swung faster and faster, a little past open, and at rest before the hands are on the controls. */
    @Test
    void theMastSwingsPastOpenAndSettles() {
        TransmitterTier t1 = TransmitterTier.BASIC;
        float most = 0F;
        float last = 0F;
        for (float t = 0F; t <= TransmitterMotion.ACTIVATE.length(t1); t += 0.25F) {
            TransmitterMotion.Frame f = TransmitterMotion.ACTIVATE.sample(t1, t);
            if (f.antenna() != 0F) {
                assertEquals(1F, f.lift(), EPSILON, "only once it is up, t=" + t);
            }
            if (t <= TransmitterMotion.ANTENNA_OUT_TICK) {
                assertTrue(f.antenna() >= last, "it never goes back on its way, t=" + t);
                assertTrue(f.antenna() == 0F || f.rightAntenna() == 1F, "in the hand, t=" + t);
            }
            assertTrue(Math.abs(f.antenna() - last) < 0.06F, "no jump, t=" + t);
            last = f.antenna();
            most = Math.max(most, last);
        }
        assertTrue(most > 1.02F && most < 1F + TransmitterShape.Folding.GIVE, "past open: " + most);
        for (float t = 0F; t <= TransmitterMotion.DEACTIVATE.length(t1); t += 0.25F) {
            TransmitterMotion.Frame f = TransmitterMotion.DEACTIVATE.sample(t1, t);
            assertTrue(f.antenna() >= 0F, "it never goes into the body, t=" + t);
            assertTrue(f.lift() == 1F || f.antenna() < EPSILON, "folded before it is lowered, t=" + t);
        }
    }

    /** Opening the case: raised, the button pressed, both antennas fired at once, the lid swung open, the sticks. */
    @Test
    void pressingTheButtonFiresBothAntennasAndThenTheLidOpens() {
        TransmitterTier t3 = TransmitterTier.ADVANCED;
        TransmitterMotion.Frame press = TransmitterMotion.ACTIVATE.sample(t3, TransmitterMotion.T3_PRESS_TICK);
        assertEquals(1F, press.casing().reach(), EPSILON, "the hand is on the button");
        assertEquals(TransmitterMotion.BUTTON_PRESSED, press.casing().button(), 0.01F, "pressed all the way in");
        for (float t = 0F; t <= TransmitterMotion.ACTIVATE.length(t3); t += 0.25F) {
            TransmitterMotion.Frame f = TransmitterMotion.ACTIVATE.sample(t3, t);
            assertEquals(f.antenna(), f.antennaLeft(), EPSILON, "both antennas at once, t=" + t);
            assertEquals(0F, f.rightAntenna(), EPSILON, "no hand on them, t=" + t);
            if (t <= TransmitterMotion.T3_TOUCH_TICK) {
                assertEquals(0F, f.casing().button(), EPSILON, "the button is out until touched, t=" + t);
            }
            if (t >= TransmitterMotion.T3_PRESS_TICK) {
                assertTrue(f.casing().button() >= TransmitterMotion.BUTTON_IN_USE - EPSILON, "and stays in, t=" + t);
            }
            if (f.casing().button() > 0F) {
                assertEquals(1F, f.lift(), EPSILON, "pressed once the case is up, t=" + t);
            }
            if (f.antenna() > 0F) {
                assertTrue(t > TransmitterMotion.T3_PRESS_TICK, "fired by the button, t=" + t);
            }
            if (f.keypad() > 0F) {
                assertEquals(1F, f.antenna(), EPSILON, "the antennas are out first, t=" + t);
            }
            if (f.keypad() > 0F && f.keypad() < 0.6F) {
                assertTrue(f.lidHand() > 0.95F, "the right hand swings the lid, t=" + t);
                assertEquals(0F, f.leftPilot(), EPSILON, "the left one holds the case, t=" + t);
            }
            if (f.lift() > 0F) {
                assertTrue(f.left() > 0F, "the left hand raises it, t=" + t);
            }
        }
    }

    /** Closing it: the lid shuts, which lets the button out and the antennas in, and only then the case is let go. */
    @Test
    void theClosedLidLetsTheButtonOutAndTheAntennasIn() {
        TransmitterTier t3 = TransmitterTier.ADVANCED;
        boolean popped = false;
        for (float t = 0F; t <= TransmitterMotion.DEACTIVATE.length(t3); t += 0.25F) {
            TransmitterMotion.Frame f = TransmitterMotion.DEACTIVATE.sample(t3, t);
            assertEquals(f.antenna(), f.antennaLeft(), EPSILON, "both antennas at once, t=" + t);
            assertEquals(0F, f.rightAntenna(), EPSILON, "no hand on them, t=" + t);
            if (f.keypad() > 0F) {
                assertEquals(TransmitterMotion.BUTTON_IN_USE, f.casing().button(), EPSILON, "pressed until it shuts, t=" + t);
                assertEquals(1F, f.antenna(), EPSILON, "and the antennas out, t=" + t);
            }
            if (f.keypad() > 0.02F && f.keypad() < 0.98F) {
                assertTrue(f.lidHand() > 0.95F, "the right hand brings the lid down, t=" + t);
                assertEquals(1F, f.left(), EPSILON, "over the left one, t=" + t);
            }
            if (f.antenna() > 0F) {
                assertEquals(1F, f.left(), EPSILON, "held until the antennas are in, t=" + t);
                assertEquals(1F, f.lift(), EPSILON, "t=" + t);
            }
            popped |= f.casing().button() < -0.1F;
        }
        assertTrue(popped, "the button pops out past its rest");
        TransmitterMotion.Frame end = TransmitterMotion.DEACTIVATE.sample(t3, TransmitterMotion.DEACTIVATE.length(t3) - 0.01F);
        assertEquals(0F, end.casing().button(), 0.02F, "and rests out");
        assertEquals(0F, end.casing().jolt(), 0.05F, "the blows have died down");
        assertTrue(Math.abs(end.swing()) < 0.5F, "and so has the swing");
    }

    /** The button is pressed gently: the hand slows down onto it, and takes the button in with no snap. */
    @Test
    void theHandPressesTheButtonGently() {
        TransmitterTier t3 = TransmitterTier.ADVANCED;
        float step = 0.25F;
        for (float t = 0F; t < TransmitterMotion.T3_FIRED_TICK; t += step) {
            TransmitterMotion.Casing a = TransmitterMotion.ACTIVATE.sample(t3, t).casing();
            TransmitterMotion.Casing b = TransmitterMotion.ACTIVATE.sample(t3, t + step).casing();
            assertTrue(Math.abs(a.button() - b.button()) < 0.4F, "the button does not snap in, t=" + t);
            assertTrue(Math.abs(a.jolt() - b.jolt()) < 0.4F, "nor is the case knocked, t=" + t);
        }
        float landing = TransmitterMotion.ACTIVATE.sample(t3, TransmitterMotion.T3_TOUCH_TICK).casing().reach()
                - TransmitterMotion.ACTIVATE.sample(t3, TransmitterMotion.T3_TOUCH_TICK - 1F).casing().reach();
        assertTrue(landing < 0.05F, "the hand has all but stopped when it touches the button: " + landing);
    }

    /** While connected, the tips blink once every two seconds, counted from the light of the powering up. */
    @Test
    void theTipsBlinkOnceEveryTwoSeconds() {
        TransmitterTier t3 = TransmitterTier.ADVANCED;
        TransmitterMotion up = TransmitterMotion.ACTIVATE;
        assertEquals(1F, up.sample(t3, TransmitterMotion.T3_POWERED_TICK).casing().tips(), 0.01F, "lit as it powers up");
        for (float t = 0F; t < TransmitterMotion.T3_POWERED_TICK + 38F; t += 0.5F) {
            assertEquals(0F, up.beacon(t3, t), EPSILON, "that one is part of the motion, t=" + t);
        }
        for (int blink = 1; blink < 5; blink++) {
            float peak = TransmitterMotion.T3_POWERED_TICK + blink * 40F;
            assertEquals(1F, up.beacon(t3, peak), 0.01F, "blink " + blink);
            assertTrue(up.beacon(t3, peak + 12F) < 0.02F, "over in half a second");
            assertTrue(up.beacon(t3, peak + 20F) < 0.01F, "and dark in between");
        }
        assertEquals(1F, TransmitterMotion.SET_ACTIVE.beacon(t3, 80F), 0.01F, "also when it was already up");
        assertEquals(0F, TransmitterMotion.DEACTIVATE.beacon(t3, 80F), "not once it is put away");
        assertEquals(0F, up.beacon(TransmitterTier.BASIC, TransmitterMotion.T3_POWERED_TICK + 40F), "only the T3's");
    }

    /** The click is felt before the lid opens: 600 ms, and never a still pose. */
    @Test
    void aBeatOfReactionSeparatesTheClickFromTheLid() {
        TransmitterTier t3 = TransmitterTier.ADVANCED;
        float opens = 0F;
        while (TransmitterMotion.ACTIVATE.sample(t3, opens).keypad() <= 0F) {
            opens += 0.05F;
        }
        assertTrue(opens - TransmitterMotion.T3_PRESS_TICK >= 11.8F, "the lid waits: " + opens);
        assertTrue(TransmitterMotion.ACTIVATE.sample(t3, TransmitterMotion.T3_PRESS_TICK + 1F).antenna() > 0F, "the antennas do not");
        for (float t = TransmitterMotion.T3_PRESS_TICK; t < opens - 1F; t += 0.5F) {
            TransmitterMotion.Frame a = TransmitterMotion.ACTIVATE.sample(t3, t);
            TransmitterMotion.Frame b = TransmitterMotion.ACTIVATE.sample(t3, t + 1F);
            float moved = Math.abs(a.casing().jolt() - b.casing().jolt()) + Math.abs(a.casing().whip() - b.casing().whip())
                    + 10F * Math.abs(a.lidHand() - b.lidHand()) + 10F * Math.abs(a.casing().reach() - b.casing().reach())
                    + 10F * Math.abs(a.antenna() - b.antenna());
            assertTrue(moved > 0.2F, "something moves, t=" + t + ": " + moved);
        }
        assertTrue(TransmitterMotion.ACTIVATE.length(t3) <= 34F, "and it is still far from the first version's 60");
        assertTrue(TransmitterMotion.DEACTIVATE.length(t3) <= 25F, "closing stays quick");
    }

    /** No jump between two frames, blows aside: nothing teleports. */
    @Test
    void theCaseMovesWithoutJumps() {
        TransmitterTier t3 = TransmitterTier.ADVANCED;
        for (TransmitterMotion motion : new TransmitterMotion[]{TransmitterMotion.ACTIVATE, TransmitterMotion.DEACTIVATE}) {
            float[] last = null;
            for (float t = 0F; t <= motion.length(t3) + 0.05F; t += 0.05F) {
                TransmitterMotion.Frame f = motion.sample(t3, t);
                float[] left = TransmitterRig.handTarget(t3.shape(), false, f, new float[4]);
                float[] right = TransmitterRig.handTarget(t3.shape(), true, f, new float[4]);
                float[] now = {left[0], left[1], left[2], right[0], right[1], right[2], f.lift() * 10F, f.keypad() * 10F,
                        f.casing().jolt(), f.swing(), f.casing().whip(), f.casing().near() * 10F, f.left() * 10F, f.right() * 10F};
                for (int k = 0; last != null && k < now.length; k++) {
                    // Where a hand would go counts only as far as the arm is on its way there, and so does where the
                    // case is held up while it hangs.
                    float shown = k < 3 ? f.left() : k < 6 ? f.right() : k == 11 ? f.lift() : 1F;
                    float step = Math.abs(now[k] - last[k]) * shown;
                    assertTrue(step < 1.6F, motion + " value " + k + " jumps by " + step + " at t=" + t);
                }
                last = now;
            }
        }
    }

    @Test
    void theAntennaGoesInBeforeTheTransmitterIsLowered() {
        for (float t = 0F; t <= TransmitterMotion.DEACTIVATE.length(T2); t += 0.25F) {
            TransmitterMotion.Frame f = TransmitterMotion.DEACTIVATE.sample(T2, t);
            if (f.lift() < 1F) {
                assertEquals(0F, f.antenna(), EPSILON, "t=" + t);
            }
            if (f.antenna() > 0F && f.antenna() < 1F) {
                assertEquals(1F, f.right(), EPSILON, "t=" + t);
            }
        }
    }

    @Test
    void equipKeepsTheTransmitterInHandUntilTheStrapIsOnTheNeck() {
        for (float t = 0F; t <= TransmitterMotion.EQUIP.length(T2); t += 0.25F) {
            TransmitterMotion.Frame f = TransmitterMotion.EQUIP.sample(T2, t);
            if (f.strapOn() < 1F) {
                assertEquals(1F, f.carry(), EPSILON, "carried until the strap is on, t=" + t);
            }
            if (f.carry() < 1F) {
                assertEquals(1F, f.strapOn(), EPSILON, "let go only once the strap is on, t=" + t);
            }
            assertEquals(0F, f.lift(), EPSILON);
        }
        TransmitterMotion.Frame end = TransmitterMotion.EQUIP.sample(T2, TransmitterMotion.EQUIP.length(T2));
        assertEquals(0F, end.carry(), EPSILON);
        assertFalse(end.handsBusy());
        assertTrue(Math.abs(end.swing()) < 0.5F, "the swing has died down");
    }

    @Test
    void equipSwingsAfterTheLandingOnly() {
        assertEquals(0F, TransmitterMotion.EQUIP.sample(T2, TransmitterMotion.LANDED_TICK).swing(), EPSILON);
        float largest = 0F;
        for (float t = TransmitterMotion.LANDED_TICK; t <= TransmitterMotion.EQUIP.length(T2); t += 0.25F) {
            largest = Math.max(largest, Math.abs(TransmitterMotion.EQUIP.sample(T2, t).swing()));
        }
        assertTrue(largest > 3F, "a visible swing");
    }

    @Test
    void motionsWithoutAnimationAreTheSteadyPoses() {
        assertFalse(TransmitterMotion.SET_HANG.animated());
        assertEquals(TransmitterMotion.Frame.HANGING, TransmitterMotion.SET_HANG.sample(T2, 5F));
        assertEquals(TransmitterMotion.Frame.active(T2), TransmitterMotion.SET_ACTIVE.sample(T2, 5F));
        assertTrue(TransmitterMotion.SET_ACTIVE.endsActive());
        assertFalse(TransmitterMotion.EQUIP.endsActive());
    }

    @Test
    void soundsFallInsideTheirMotion() {
        for (TransmitterMotion motion : TransmitterMotion.values()) {
            for (TransmitterTier tier : TransmitterTier.values()) {
                float last = 0F;
                for (TransmitterMotion.Cue cue : motion.cues(tier)) {
                    assertTrue(cue.tick() > last && cue.tick() < motion.length(tier), motion + " " + tier + " " + cue);
                    last = cue.tick();
                }
            }
        }
    }
}
