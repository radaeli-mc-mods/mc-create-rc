package com.radaeli.create_rc.fpv.camera;

import com.radaeli.create_rc.fpv.camera.CameraLinkRules.Outcome;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CameraLinkRulesTest {
    private static Outcome decide(boolean bound, boolean known, boolean allowed, boolean cameraOnSublevel,
                                  boolean rcuStatic, boolean sameDimension, boolean inRange) {
        return CameraLinkRules.decide(bound, known, allowed, cameraOnSublevel, rcuStatic, sameDimension, inRange);
    }

    @Test
    void linksAStaticRcuInRange() {
        assertEquals(Outcome.LINKED, decide(true, true, true, false, true, true, true));
    }

    @Test
    void eachFailureHasItsOwnOutcome() {
        assertEquals(Outcome.UNBOUND_ITEM, decide(false, false, false, false, false, false, false));
        assertEquals(Outcome.UNKNOWN_RCU, decide(true, false, false, false, false, false, false));
        assertEquals(Outcome.DENIED, decide(true, true, false, false, true, true, true));
        assertEquals(Outcome.CAMERA_ON_SUBLEVEL, decide(true, true, true, true, true, true, true));
        assertEquals(Outcome.RCU_NOT_STATIC, decide(true, true, true, false, false, true, true));
        assertEquals(Outcome.OTHER_DIMENSION, decide(true, true, true, false, true, false, true));
        assertEquals(Outcome.TOO_FAR, decide(true, true, true, false, true, true, false));
    }

    @Test
    void denialDoesNotRevealOtherDetails() {
        // A player who may not use the RCU is told "denied" whatever else is wrong with the link.
        assertEquals(Outcome.DENIED, decide(true, true, false, true, false, false, false));
    }
}
