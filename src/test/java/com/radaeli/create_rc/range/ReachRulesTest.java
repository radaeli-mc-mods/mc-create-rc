package com.radaeli.create_rc.range;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReachRulesTest {
    private static final ReachRules.Position FAR = new ReachRules.Position(true, 10_000);

    @Test
    void withoutFpvThereIsNoExtensionWhateverTheEquipment() {
        ReachRules.Setup setup = new ReachRules.Setup(false, LinkRange.UNLIMITED);
        assertEquals(LinkRange.NONE, ReachRules.extension(setup));
        assertFalse(ReachRules.routes(setup, new ReachRules.Position(true, 1)));
    }

    @Test
    void withFpvTheEquipmentRangeApplies() {
        ReachRules.Setup unlimited = new ReachRules.Setup(true, LinkRange.UNLIMITED);
        assertTrue(ReachRules.routes(unlimited, FAR));
        assertTrue(ReachRules.routes(unlimited, ReachRules.Position.ELSEWHERE));

        ReachRules.Setup limited = new ReachRules.Setup(true, LinkRange.blocks(1000));
        assertTrue(ReachRules.routes(limited, new ReachRules.Position(true, 999)));
        assertFalse(ReachRules.routes(limited, FAR));
        assertFalse(ReachRules.routes(limited, ReachRules.Position.ELSEWHERE));
    }
}
