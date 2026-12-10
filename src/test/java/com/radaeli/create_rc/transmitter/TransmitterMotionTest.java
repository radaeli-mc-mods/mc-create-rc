package com.radaeli.create_rc.transmitter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class TransmitterMotionTest {
    private static final float EPSILON = 1.0E-4F;

    @Test
    void activateEndsExactlyInTheSteadyActivePose() {
        assertEquals(TransmitterMotion.Frame.ACTIVE, TransmitterMotion.ACTIVATE.sample(TransmitterMotion.ACTIVATE.length()));
        assertEquals(TransmitterMotion.Frame.HANGING, TransmitterMotion.ACTIVATE.sample(0F));
    }

    @Test
    void deactivateEndsExactlyHanging() {
        TransmitterMotion.Frame end = TransmitterMotion.DEACTIVATE.sample(TransmitterMotion.DEACTIVATE.length());
        assertEquals(0F, end.lift(), EPSILON);
        assertEquals(0F, end.antenna(), EPSILON);
        assertFalse(end.handsBusy());
        assertEquals(TransmitterMotion.Frame.ACTIVE, TransmitterMotion.DEACTIVATE.sample(0F));
    }

    @Test
    void theLeftHandTakesTheTransmitterBeforeItRisesAndTheRightPullsTheAntenna() {
        for (float t = 0F; t <= TransmitterMotion.ACTIVATE.length(); t += 0.25F) {
            TransmitterMotion.Frame f = TransmitterMotion.ACTIVATE.sample(t);
            if (f.lift() > 0F) {
                assertTrue(f.left() > 0.5F, "the left hand holds it while it rises, t=" + t);
            }
            if (f.antenna() > 0F && f.antenna() < 1F) {
                assertEquals(1F, f.right(), EPSILON, "the right hand is on the tip while it moves, t=" + t);
                assertEquals(0F, f.rightOnStick(), EPSILON, "and not on the stick yet, t=" + t);
                assertEquals(1F, f.lift(), EPSILON, "the antenna opens once the transmitter is up, t=" + t);
            }
        }
    }

    @Test
    void theAntennaGoesInBeforeTheTransmitterIsLowered() {
        for (float t = 0F; t <= TransmitterMotion.DEACTIVATE.length(); t += 0.25F) {
            TransmitterMotion.Frame f = TransmitterMotion.DEACTIVATE.sample(t);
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
        for (float t = 0F; t <= TransmitterMotion.EQUIP.length(); t += 0.25F) {
            TransmitterMotion.Frame f = TransmitterMotion.EQUIP.sample(t);
            if (f.strapOn() < 1F) {
                assertEquals(1F, f.carry(), EPSILON, "carried until the strap is on, t=" + t);
            }
            if (f.carry() < 1F) {
                assertEquals(1F, f.strapOn(), EPSILON, "let go only once the strap is on, t=" + t);
            }
            assertEquals(0F, f.lift(), EPSILON);
        }
        TransmitterMotion.Frame end = TransmitterMotion.EQUIP.sample(TransmitterMotion.EQUIP.length());
        assertEquals(0F, end.carry(), EPSILON);
        assertFalse(end.handsBusy());
        assertTrue(Math.abs(end.swing()) < 0.5F, "the swing has died down");
    }

    @Test
    void equipSwingsAfterTheLandingOnly() {
        assertEquals(0F, TransmitterMotion.EQUIP.sample(TransmitterMotion.LANDED_TICK).swing(), EPSILON);
        float largest = 0F;
        for (float t = TransmitterMotion.LANDED_TICK; t <= TransmitterMotion.EQUIP.length(); t += 0.25F) {
            largest = Math.max(largest, Math.abs(TransmitterMotion.EQUIP.sample(t).swing()));
        }
        assertTrue(largest > 3F, "a visible swing");
    }

    @Test
    void motionsWithoutAnimationAreTheSteadyPoses() {
        assertFalse(TransmitterMotion.SET_HANG.animated());
        assertEquals(TransmitterMotion.Frame.HANGING, TransmitterMotion.SET_HANG.sample(5F));
        assertEquals(TransmitterMotion.Frame.ACTIVE, TransmitterMotion.SET_ACTIVE.sample(5F));
        assertTrue(TransmitterMotion.SET_ACTIVE.endsActive());
        assertFalse(TransmitterMotion.EQUIP.endsActive());
    }

    @Test
    void soundsFallInsideTheirMotion() {
        for (TransmitterMotion motion : TransmitterMotion.values()) {
            for (float tick : motion.soundTicks()) {
                assertTrue(tick > 0F && tick < motion.length(), motion + " " + tick);
            }
        }
    }
}
