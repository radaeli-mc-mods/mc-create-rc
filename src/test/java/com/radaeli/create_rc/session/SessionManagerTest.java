package com.radaeli.create_rc.session;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionManagerTest {
    private static final UUID RCU = UUID.randomUUID();

    private static UseIntent pilotFor(UUID player) {
        return new UseIntent(SessionKind.PILOT, player, RCU, null);
    }

    @Test
    void aNewSessionStartsConnectingAndIsCountedForItsPlayer() {
        PilotSessionManager manager = new PilotSessionManager();
        UUID player = UUID.randomUUID();

        Session session = manager.open(pilotFor(player), 10);

        assertEquals(SessionState.CONNECTING, session.state());
        assertEquals(10, session.stateSince());
        assertEquals(1, manager.countFor(player));
        assertEquals(0, manager.countFor(UUID.randomUUID()));
        assertSame(session, manager.find(session.id()).orElseThrow());
    }

    @Test
    void aManagerRefusesAnIntentOfAnotherKind() {
        PilotSessionManager manager = new PilotSessionManager();
        UseIntent fpv = new UseIntent(SessionKind.FPV, UUID.randomUUID(), RCU, null);

        assertThrows(IllegalArgumentException.class, () -> manager.open(fpv, 0));
    }

    @Test
    void closingIsIdempotentAndRemovesTheSession() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);

        assertTrue(manager.close(session.id(), CloseReason.VOLUNTARY));
        assertFalse(manager.close(session.id(), CloseReason.LOGOUT));

        assertEquals(SessionState.CLOSED, session.state());
        assertEquals(CloseReason.VOLUNTARY, session.closeReason().orElseThrow());
        assertEquals(0, manager.size());
    }

    @Test
    void aLateResponseCannotReopenAClosedSession() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);
        manager.close(session.id(), CloseReason.ACCESS_REVOKED);

        assertFalse(manager.advance(session.id(), SessionState.ACTIVE, 5));
        assertFalse(manager.interrupt(session.id(), InterruptCause.TRACKING_LOST, 5));
        assertEquals(SessionState.CLOSED, session.state());
    }

    @Test
    void advanceRefusesToCloseAndRefusesIllegalMoves() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);

        assertFalse(manager.advance(session.id(), SessionState.CLOSED, 1));
        assertTrue(manager.advance(session.id(), SessionState.ACTIVE, 1));
        assertFalse(manager.advance(session.id(), SessionState.CONNECTING, 2));
        assertEquals(SessionState.ACTIVE, session.state());
    }

    @Test
    void closeWhereClosesOnlyTheMatchingSessions() {
        PilotSessionManager manager = new PilotSessionManager();
        UUID kept = UUID.randomUUID();
        UUID dropped = UUID.randomUUID();
        manager.open(pilotFor(kept), 0);
        manager.open(pilotFor(dropped), 0);
        manager.open(pilotFor(dropped), 0);

        int closed = manager.closeWhere(s -> s.intent().playerId().equals(dropped), CloseReason.LOGOUT);

        assertEquals(2, closed);
        assertEquals(1, manager.size());
        assertEquals(1, manager.countFor(kept));
    }

    @Test
    void aConnectingSessionTimesOutAfterItsWindow() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 100);

        manager.tick(100 + SessionManager.CONNECT_TIMEOUT_TICKS - 1);
        assertEquals(SessionState.CONNECTING, session.state());

        manager.tick(100 + SessionManager.CONNECT_TIMEOUT_TICKS);
        assertEquals(CloseReason.TIMEOUT, session.closeReason().orElseThrow());
        assertEquals(0, manager.size());
    }

    @Test
    void anActiveSessionDoesNotTimeOut() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);
        manager.advance(session.id(), SessionState.ACTIVE, 1);

        manager.tick(10_000);

        assertEquals(SessionState.ACTIVE, session.state());
    }

    @Test
    void anInterruptionCanBeReconnectedOnlyInsideItsWindow() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);
        manager.advance(session.id(), SessionState.ACTIVE, 1);
        assertTrue(manager.interrupt(session.id(), InterruptCause.DESTINATION_UNLOADED, 50));
        assertEquals(InterruptCause.DESTINATION_UNLOADED, session.interruptCause().orElseThrow());

        assertTrue(manager.beginReconnect(session.id(), 50 + SessionManager.RECONNECT_WINDOW_TICKS));
        assertEquals(SessionState.RECONNECTING, session.state());
        assertTrue(session.interruptCause().isEmpty(), "leaving the interruption clears its cause");
    }

    @Test
    void anInterruptionPastItsWindowCannotReconnectAndIsClosed() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);
        manager.advance(session.id(), SessionState.ACTIVE, 1);
        manager.interrupt(session.id(), InterruptCause.TRACKING_LOST, 50);

        assertFalse(manager.beginReconnect(session.id(), 50 + SessionManager.RECONNECT_WINDOW_TICKS + 1));
        manager.tick(50 + SessionManager.RECONNECT_WINDOW_TICKS);

        assertEquals(CloseReason.TIMEOUT, session.closeReason().orElseThrow());
    }
}
