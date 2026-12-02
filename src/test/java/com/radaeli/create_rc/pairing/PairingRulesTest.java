package com.radaeli.create_rc.pairing;

import com.radaeli.create_rc.pairing.PairingRules.Outcome;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PairingRulesTest {
    private static final UUID FIRST = UUID.randomUUID();
    private static final UUID SECOND = UUID.randomUUID();

    @Test
    void aBlockWithoutIdentityOrIndexEntryIsUnknown() {
        assertEquals(Outcome.UNKNOWN_RCU, PairingRules.decide(null, null, false, true));
        assertEquals(Outcome.UNKNOWN_RCU, PairingRules.decide(FIRST, FIRST, false, true));
        assertEquals(Outcome.UNKNOWN_RCU, PairingRules.decide(null, FIRST, false, true));
    }

    @Test
    void aDeniedPlayerLeavesTheItemAlone() {
        assertEquals(Outcome.DENIED, PairingRules.decide(null, FIRST, true, false));
        assertEquals(Outcome.DENIED, PairingRules.decide(SECOND, FIRST, true, false));
        assertEquals(Outcome.DENIED, PairingRules.decide(FIRST, FIRST, true, false));
    }

    @Test
    void anUnboundItemGetsTheRcu() {
        assertEquals(Outcome.CREATED, PairingRules.decide(null, FIRST, true, true));
    }

    @Test
    void pairingTheSameRcuAgainChangesNothing() {
        assertEquals(Outcome.UNCHANGED, PairingRules.decide(FIRST, FIRST, true, true));
    }

    @Test
    void anotherRcuReplacesTheBinding() {
        assertEquals(Outcome.REPLACED, PairingRules.decide(FIRST, SECOND, true, true));
    }
}
