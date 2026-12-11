package com.radaeli.create_rc.transmitter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class StickInputTest {
    @Test
    void theDrawnStickEasesAndArrives() {
        float v = StickInput.approach(0F, 1F, 0.016F);
        assertTrue(v > 0F && v < 0.5F, "a frame moves it part of the way: " + v);
        float t = 0F;
        v = 0F;
        while (v < 1F && t < 1F) {
            v = StickInput.approach(v, 1F, 0.016F);
            t += 0.016F;
        }
        assertEquals(1F, v);
        assertTrue(t < 0.4F, "arrives within a fraction of a second: " + t);
        assertEquals(0.3F, StickInput.approach(0.3F, 1F, 0F));
    }
}
