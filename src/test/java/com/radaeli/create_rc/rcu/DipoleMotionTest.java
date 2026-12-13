package com.radaeli.create_rc.rcu;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DipoleMotionTest {
    private static final float EPSILON = 1e-4F;

    @Test
    void onlyAnAntennaBringsTheDipolesDown() {
        assertFalse(DipoleMotion.retracted(0));
        assertTrue(DipoleMotion.retracted(1));
        assertTrue(DipoleMotion.retracted(4));
    }

    @Test
    void atRestTheyStandOrHide() {
        assertEquals(1F, DipoleMotion.extension(false, Float.POSITIVE_INFINITY), EPSILON);
        assertEquals(0F, DipoleMotion.extension(true, Float.POSITIVE_INFINITY), EPSILON);
        assertEquals(0F, DipoleMotion.drop(1F), EPSILON);
        assertEquals(DipoleMotion.DEPTH, DipoleMotion.drop(0F), EPSILON);
    }

    @Test
    void sinkingStartsAtOnceAndEndsInside() {
        assertEquals(1F, DipoleMotion.extension(true, 0F), EPSILON);
        float half = DipoleMotion.extension(true, DipoleMotion.RETRACT_TICKS / 2);
        assertTrue(half > 0F && half < 1F);
        assertEquals(0F, DipoleMotion.extension(true, DipoleMotion.RETRACT_TICKS), EPSILON);
    }

    @Test
    void risingWaitsThenOvershootsAndSettles() {
        assertEquals(0F, DipoleMotion.extension(false, 0F), EPSILON);
        assertEquals(0F, DipoleMotion.extension(false, DipoleMotion.EXTEND_DELAY), EPSILON);
        float peak = 0F;
        for (float age = DipoleMotion.EXTEND_DELAY; age <= DipoleMotion.EXTEND_DELAY + DipoleMotion.EXTEND_TICKS;
             age += 0.25F) {
            peak = Math.max(peak, DipoleMotion.extension(false, age));
        }
        assertTrue(peak > 1F && peak < 1.15F, "overshoot " + peak);
        assertEquals(1F, DipoleMotion.extension(false, DipoleMotion.EXTEND_DELAY + DipoleMotion.EXTEND_TICKS),
                EPSILON);
    }
}
