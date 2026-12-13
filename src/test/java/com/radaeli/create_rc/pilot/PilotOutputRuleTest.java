package com.radaeli.create_rc.pilot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PilotOutputRuleTest {
    @Test
    void anActivePilotDrivesFullPowerWhenTheOutputIsOn() {
        assertEquals(15, PilotOutputRule.FULL_POWER);
        assertEquals(PilotOutputRule.FULL_POWER, PilotOutputRule.strengthFor(true, true));
    }

    @Test
    void noActivePilotMeansNoOutput() {
        assertEquals(0, PilotOutputRule.strengthFor(false, true));
        assertEquals(0, PilotOutputRule.strengthFor(false, false));
    }

    @Test
    void anOutputTurnedOffStaysQuietWhilePiloted() {
        assertEquals(0, PilotOutputRule.strengthFor(true, false));
    }
}
