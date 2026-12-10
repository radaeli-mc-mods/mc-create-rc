package com.radaeli.create_rc.transmitter;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class StickInputTest {
    @Test
    void everyStateSurvivesPacking() {
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                for (int c = -1; c <= 1; c++) {
                    for (int d = -1; d <= 1; d++) {
                        byte packed = StickInput.pack(a, b, c, d);
                        assertEquals(a, StickInput.unpack(packed, 0));
                        assertEquals(b, StickInput.unpack(packed, 1));
                        assertEquals(c, StickInput.unpack(packed, 2));
                        assertEquals(d, StickInput.unpack(packed, 3));
                    }
                }
            }
        }
        assertEquals(StickInput.CENTRED, StickInput.pack(0, 0, 0, 0));
    }

    @Test
    void opposingKeysCancel() {
        assertEquals(0, StickInput.axis(true, true));
        assertEquals(0, StickInput.axis(false, false));
        assertEquals(1, StickInput.axis(false, true));
        assertEquals(-1, StickInput.axis(true, false));
    }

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
