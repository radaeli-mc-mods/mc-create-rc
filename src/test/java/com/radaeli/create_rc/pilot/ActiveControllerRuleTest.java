package com.radaeli.create_rc.pilot;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ActiveControllerRuleTest {
    @Test
    void theMainHandWinsWhenItHoldsAPairableController() {
        assertEquals(ActiveControllerRule.Hand.MAIN, ActiveControllerRule.select(true, true));
        assertEquals(ActiveControllerRule.Hand.MAIN, ActiveControllerRule.select(true, false));
    }

    @Test
    void theOffHandIsUsedOnlyWhenTheMainHandDoesNotHoldOne() {
        assertEquals(ActiveControllerRule.Hand.OFFHAND, ActiveControllerRule.select(false, true));
    }

    @Test
    void noPairableControllerMeansNoActiveHand() {
        assertEquals(ActiveControllerRule.Hand.NONE, ActiveControllerRule.select(false, false));
    }
}
