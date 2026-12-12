package com.radaeli.create_rc.client.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IndicatorStateTest {

    @Test
    void nothingWornShowsNothing() {
        assertEquals(IndicatorState.HIDDEN, IndicatorState.of(false, true, true));
    }

    @Test
    void wornItemsShowWhetherTheyAreBound() {
        assertEquals(IndicatorState.UNBOUND, IndicatorState.of(true, false, false));
        assertEquals(IndicatorState.BOUND, IndicatorState.of(true, true, false));
    }

    @Test
    void inUseWinsOverBinding() {
        assertEquals(IndicatorState.ACTIVE, IndicatorState.of(true, true, true));
        assertEquals(IndicatorState.ACTIVE, IndicatorState.of(true, false, true));
    }
}
