package com.radaeli.create_rc.transmitter.control;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class GamepadMathTest {
    @Test
    void theDeadZoneIsAtLeastATenth() {
        assertEquals(0.1F, GamepadMath.deadZone(0));
        assertEquals(0.1F, GamepadMath.deadZone(2));
        assertEquals(0.25F, GamepadMath.deadZone(5));
        assertEquals(0.5F, GamepadMath.deadZone(10));
    }

    @Test
    void insideTheDeadZoneIsZeroAndTheEdgeIsFull() {
        assertEquals(0, GamepadMath.value(0.05F, 2, 5, Travel.FULL));
        assertEquals(15, GamepadMath.value(1F, 2, 5, Travel.FULL));
        assertEquals(-15, GamepadMath.value(-1F, 2, 5, Travel.FULL));
    }

    @Test
    void theRestIsRemappedLinearly() {
        // dead zone 0.1: 0.55 is halfway between 0.1 and 1.
        int value = GamepadMath.value(0.55F, 2, 5, Travel.FULL);
        assertEquals(Math.round(0.5F * 15), value);
    }

    @Test
    void sensitivityIsAGainAndTravelALimit() {
        assertEquals(15, GamepadMath.value(0.55F, 2, 10, Travel.FULL));
        assertEquals(0, GamepadMath.value(-1F, 2, 5, Travel.POSITIVE));
    }

    @Test
    void aTriggerRestsAtMinusOne() {
        assertEquals(0F, GamepadMath.trigger(-1F));
        assertEquals(1F, GamepadMath.trigger(1F));
        assertEquals(0.5F, GamepadMath.trigger(0F));
    }
}
