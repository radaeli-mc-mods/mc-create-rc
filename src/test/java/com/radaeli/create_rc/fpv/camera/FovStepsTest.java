package com.radaeli.create_rc.fpv.camera;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FovStepsTest {
    @Test
    void stepsMoveByFiveDegrees() {
        assertEquals(75, FovSteps.step(70, 1));
        assertEquals(65, FovSteps.step(70, -1));
        assertEquals(80, FovSteps.step(70, 2));
        assertEquals(70, FovSteps.step(70, 0));
    }

    @Test
    void anOffGridValueLandsOnTheNextGridLineInTheDirectionOfTheStep() {
        assertEquals(75, FovSteps.step(72, 1));
        assertEquals(70, FovSteps.step(72, -1));
        assertEquals(80, FovSteps.step(72, 2));
    }

    @Test
    void stepsStayInRange() {
        assertEquals(FovSteps.MAX, FovSteps.step(FovSteps.MAX, 1));
        assertEquals(FovSteps.MIN, FovSteps.step(FovSteps.MIN, -1));
        assertEquals(FovSteps.MAX, FovSteps.step(500, 3));
        assertEquals(FovSteps.MIN, FovSteps.step(-20, -3));
    }

    @Test
    void anOverrideReplacesTheCameraDefaultOnlyWhenSet() {
        assertEquals(90, FovSteps.effective(90, null));
        assertEquals(60, FovSteps.effective(90, 60));
        assertEquals(FovSteps.MAX, FovSteps.effective(90, 300));
    }
}
