package com.radaeli.create_rc.session;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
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
    void anActiveSessionTimesOutWhenItsClientStopsSendingHeartbeats() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);
        manager.advance(session.id(), SessionState.ACTIVE, 1);

        manager.tick(1 + SessionManager.ACTIVITY_TIMEOUT_TICKS - 1);
        assertEquals(SessionState.ACTIVE, session.state());

        manager.tick(1 + SessionManager.ACTIVITY_TIMEOUT_TICKS);
        assertEquals(CloseReason.TIMEOUT, session.closeReason().orElseThrow());
    }

    @Test
    void aHeartbeatPushesTheActivityDeadlineForward() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);
        manager.advance(session.id(), SessionState.ACTIVE, 1);

        assertTrue(manager.touch(session.id(), 50));
        manager.tick(1 + SessionManager.ACTIVITY_TIMEOUT_TICKS);
        assertEquals(SessionState.ACTIVE, session.state(), "the heartbeat at 50 is still fresh at 61");

        manager.tick(50 + SessionManager.ACTIVITY_TIMEOUT_TICKS);
        assertEquals(CloseReason.TIMEOUT, session.closeReason().orElseThrow());
    }

    @Test
    void aHeartbeatIsAcceptedOnlyByAnActiveSession() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);

        assertFalse(manager.touch(session.id(), 5), "a connecting session has no heartbeat to renew");
        assertFalse(manager.touch(UUID.randomUUID(), 5));
        assertEquals(SessionState.CONNECTING, session.state());
    }

    @Test
    void listenersHearEveryChangeAfterItHappened() {
        PilotSessionManager manager = new PilotSessionManager();
        List<String> heard = new ArrayList<>();
        manager.addListener((session, previous) -> heard.add(previous + "->" + session.state()));
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);

        manager.advance(session.id(), SessionState.ACTIVE, 1);
        manager.interrupt(session.id(), InterruptCause.TRACKING_LOST, 2);
        manager.close(session.id(), CloseReason.VOLUNTARY);

        assertEquals(List.of("CONNECTING->ACTIVE", "ACTIVE->INTERRUPTED", "INTERRUPTED->CLOSED"), heard);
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

    @Test
    void anInterruptionOutOfRangeHasNoWindow() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);
        manager.advance(session.id(), SessionState.ACTIVE, 1);
        assertTrue(manager.loseRange(session.id(), 50));
        long muchLater = 50 + SessionManager.RECONNECT_WINDOW_TICKS * 1000L;

        manager.tick(muchLater);
        assertEquals(SessionState.INTERRUPTED, session.state(), "it waits for the link for as long as it takes");

        assertTrue(manager.beginReconnect(session.id(), muchLater));
        assertEquals(SessionState.RECONNECTING, session.state());
    }

    @Test
    void anInterruptedSessionThatGoesOutOfRangeStopsExpiring() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);
        manager.advance(session.id(), SessionState.ACTIVE, 1);
        manager.interrupt(session.id(), InterruptCause.DIMENSION_CHANGED, 50);

        assertTrue(manager.loseRange(session.id(), 60));
        assertEquals(InterruptCause.OUT_OF_RANGE, session.interruptCause().orElseThrow());

        manager.tick(50 + SessionManager.RECONNECT_WINDOW_TICKS * 10L);
        assertEquals(SessionState.INTERRUPTED, session.state());
    }

    @Test
    void aSessionCanBeOutOfRangeBeforeItEverConnects() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);

        assertTrue(manager.loseRange(session.id(), 0));

        assertEquals(SessionState.INTERRUPTED, session.state());
        manager.tick(SessionManager.CONNECT_TIMEOUT_TICKS * 10L);
        assertEquals(SessionState.INTERRUPTED, session.state());
        assertFalse(manager.loseRange(UUID.randomUUID(), 0));
    }

    @Test
    void aLoadingSessionUsesTheLoadTimeoutInsteadOfTheConnectWindow() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);
        assertTrue(manager.advance(session.id(), SessionState.LOADING, 0));
        try {
            SessionManager.setLoadTimeoutTicks(500);

            manager.tick(SessionManager.CONNECT_TIMEOUT_TICKS + 10);
            assertEquals(SessionState.LOADING, session.state(), "LOADING outlives the connect window");

            manager.tick(499);
            assertEquals(SessionState.LOADING, session.state());
            manager.tick(500);
            assertEquals(CloseReason.TIMEOUT, session.closeReason().orElseThrow());
        } finally {
            SessionManager.setLoadTimeoutTicks(SessionManager.DEFAULT_LOAD_TIMEOUT_TICKS);
        }
    }

    @Test
    void theLoadTimeoutCanBeShortenedAndHasAFloorOfOneTick() {
        try {
            SessionManager.setLoadTimeoutTicks(0);
            assertEquals(1, SessionManager.loadTimeoutTicks());
            SessionManager.setLoadTimeoutTicks(40);
            assertEquals(40, SessionManager.loadTimeoutTicks());
        } finally {
            SessionManager.setLoadTimeoutTicks(SessionManager.DEFAULT_LOAD_TIMEOUT_TICKS);
        }
        assertEquals(600, SessionManager.loadTimeoutTicks());
    }

    @Test
    void aLoadingSessionBecomesActiveAndThenFollowsTheActivityRule() {
        PilotSessionManager manager = new PilotSessionManager();
        Session session = manager.open(pilotFor(UUID.randomUUID()), 0);
        manager.advance(session.id(), SessionState.LOADING, 0);

        assertTrue(manager.advance(session.id(), SessionState.ACTIVE, 300));

        manager.tick(300 + SessionManager.ACTIVITY_TIMEOUT_TICKS - 1);
        assertEquals(SessionState.ACTIVE, session.state());
    }

    @Test
    void retargetingMovesOnlyTheSessionsOfTheMergedInstallation() {
        PilotSessionManager manager = new PilotSessionManager();
        UUID survivor = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        Session moved = manager.open(pilotFor(player), 0);
        manager.advance(moved.id(), SessionState.ACTIVE, 5);
        Session untouched = manager.open(new UseIntent(SessionKind.PILOT, UUID.randomUUID(), other, null), 0);
        List<SessionState> heard = new ArrayList<>();
        manager.addListener((session, previous) -> heard.add(session.state()));

        assertEquals(1, manager.retarget(RCU, survivor));

        assertEquals(survivor, moved.intent().rcuId());
        assertEquals(player, moved.intent().playerId());
        assertEquals(SessionState.ACTIVE, moved.state(), "the session carries on");
        assertEquals(other, untouched.intent().rcuId());
        assertTrue(heard.isEmpty(), "no state changed");
        assertEquals(0, manager.retarget(RCU, survivor), "a second merge notice finds nothing left");
    }
}
