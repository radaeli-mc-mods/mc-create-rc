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
