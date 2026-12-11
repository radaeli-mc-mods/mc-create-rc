package com.radaeli.create_rc.session;

import org.junit.jupiter.api.Test;

import static com.radaeli.create_rc.session.SessionState.ACTIVE;
import static com.radaeli.create_rc.session.SessionState.CLOSED;
import static com.radaeli.create_rc.session.SessionState.CONNECTING;
import static com.radaeli.create_rc.session.SessionState.INTERRUPTED;
import static com.radaeli.create_rc.session.SessionState.LOADING;
import static com.radaeli.create_rc.session.SessionState.RECONNECTING;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionStateTest {

    @Test
    void theMainPathIsAllowed() {
        assertTrue(CONNECTING.canMoveTo(LOADING));
        assertTrue(LOADING.canMoveTo(ACTIVE));
        assertTrue(ACTIVE.canMoveTo(INTERRUPTED));
        assertTrue(INTERRUPTED.canMoveTo(RECONNECTING));
        assertTrue(RECONNECTING.canMoveTo(ACTIVE));
        assertTrue(ACTIVE.canMoveTo(CLOSED));
    }

    @Test
    void connectingCanGoStraightToActiveWhenTheDestinationIsReady() {
        assertTrue(CONNECTING.canMoveTo(ACTIVE));
    }

    @Test
    void connectingCanBeInterruptedWhenTheLinkDoesNotReach() {
        assertTrue(CONNECTING.canMoveTo(INTERRUPTED));
    }

    @Test
    void closedIsTerminal() {
        for (SessionState next : SessionState.values()) {
            assertFalse(CLOSED.canMoveTo(next), "closed must not move to " + next);
        }
    }

    @Test
    void activeCannotGoBackToConnecting() {
        assertFalse(ACTIVE.canMoveTo(CONNECTING));
        assertFalse(ACTIVE.canMoveTo(RECONNECTING));
    }

    @Test
    void onlyConnectingStatesTimeOut() {
        assertTrue(CONNECTING.isConnecting());
        assertTrue(LOADING.isConnecting());
        assertTrue(RECONNECTING.isConnecting());
        assertFalse(ACTIVE.isConnecting());
        assertFalse(INTERRUPTED.isConnecting());
    }
}
