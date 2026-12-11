package com.radaeli.create_rc.transmitter.control;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ControlSignalsTest {
    @Test
    void anAxisSplitsIntoItsTwoDirections() {
        assertEquals(7, ControlSignals.positive(7));
        assertEquals(0, ControlSignals.negative(7));
        assertEquals(0, ControlSignals.positive(-7));
        assertEquals(7, ControlSignals.negative(-7));
        assertEquals(0, ControlSignals.positive(0));
        assertEquals(0, ControlSignals.negative(0));
    }

    @Test
    void valuesStayInsideFifteen() {
        assertEquals(15, ControlSignals.clampAxis(99));
        assertEquals(-15, ControlSignals.clampAxis(-99));
        assertEquals(15, ControlSignals.positive(99));
    }

    @Test
    void theMaskSetsAndClearsBits() {
        long mask = ControlSignals.with(0L, 5, true);
        assertTrue(ControlSignals.bit(mask, 5));
        assertFalse(ControlSignals.bit(mask, 4));
        assertEquals(0L, ControlSignals.with(mask, 5, false));
        assertEquals(0b111L, ControlSignals.limit(0b1111L, 3));
    }

    @Test
    void twoSourcesOnTheSameFrequencyTakeTheStronger() {
        Map<String, Integer> strengths = new HashMap<>();
        ControlSignals.merge(strengths, "a", 4);
        ControlSignals.merge(strengths, "a", 9);
        ControlSignals.merge(strengths, "a", 2);
        assertEquals(9, strengths.get("a"));
    }

    @Test
    void theKeypadKeysRideInTheBitsAfterTheBodyAndSurviveTheServerLimit() {
        ControlLayout t3 = ControlLayout.of(com.radaeli.create_rc.transmitter.TransmitterTier.ADVANCED);
        int first = t3.buttonIndex(ControlLayout.keypadId(1));
        int last = t3.buttonIndex(ControlLayout.keypadId(ControlLayout.KEYPAD_KEYS));
        assertEquals(t3.bodyButtonCount(), first, "the keypad starts right after the 22 body buttons");
        assertEquals(t3.buttonCount() - 1, last);
        assertTrue(t3.button(ControlLayout.keypadId(1)).keypad());
        long mask = ControlSignals.with(ControlSignals.with(0L, first, true), last, true);
        long kept = ControlSignals.limit(mask, t3.buttonCount());
        assertTrue(ControlSignals.bit(kept, first));
        assertTrue(ControlSignals.bit(kept, last));
        // The same mask on a tier without a keypad loses them.
        assertEquals(0L, ControlSignals.limit(mask, ControlLayout.of(
                com.radaeli.create_rc.transmitter.TransmitterTier.INTERMEDIATE).buttonCount()));
    }
}
