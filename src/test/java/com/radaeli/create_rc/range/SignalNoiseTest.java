package com.radaeli.create_rc.range;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SignalNoiseTest {
    @Test
    void aClearLinkHasNoStatic() {
        assertEquals(0F, SignalNoise.amount(1F));
    }

    @Test
    void theStaticIsLightAsSoonAsTheLinkDegrades() {
        assertEquals(SignalNoise.LIGHT, SignalNoise.amount(0.99F), 0.001F);
    }

    @Test
    void theStaticCoversAlmostAllTheImageAtTheLimit() {
        assertEquals(SignalNoise.HEAVY, SignalNoise.amount(0F), 1e-6F);
        assertEquals(SignalNoise.HEAVY, SignalNoise.amount(-1F), 1e-6F);
    }

    @Test
    void theStaticGrowsFasterTheCloserToTheLimit() {
        float previous = 0F;
        float step = 0F;
        for (int percent = 90; percent >= 0; percent -= 10) {
            float amount = SignalNoise.amount(percent / 100F);
            assertTrue(amount > previous, "the static did not grow at " + percent);
            if (percent < 90) {
                assertTrue(amount - previous > step, "the curve is not convex at " + percent);
                step = amount - previous;
            }
            previous = amount;
        }
    }
}
