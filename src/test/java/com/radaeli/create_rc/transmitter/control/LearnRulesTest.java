package com.radaeli.create_rc.transmitter.control;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class LearnRulesTest {
    @Test
    void anAxisCountsPastHalfItsTravel() {
        assertEquals(0, LearnRules.direction(7));
        assertEquals(1, LearnRules.direction(8));
        assertEquals(-1, LearnRules.direction(-8));
        assertEquals(0, LearnRules.direction(-7));
    }

    @Test
    void onlyANewButtonLearns() {
        assertEquals(-1, LearnRules.newButton(0b101L, 0b101L));
        assertEquals(1, LearnRules.newButton(0b101L, 0b111L));
        assertEquals(0, LearnRules.newButton(0L, 0b11L), "the lowest of several");
        assertEquals(-1, LearnRules.newButton(0b11L, 0b01L));
    }
}
