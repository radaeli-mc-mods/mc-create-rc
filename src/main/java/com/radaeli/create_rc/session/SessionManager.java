package com.radaeli.create_rc.session;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Owns the live sessions of one {@link SessionKind}. It knows nothing about the world: validation of
 * the request belongs to {@link SessionService}. What it guarantees is the state machine, timeouts,
 * and that closing is idempotent and final.
 *
 * <p>Not thread-safe. The server thread is the only caller.
 */
public abstract class SessionManager {
    /** How long a session may stay in CONNECTING, LOADING or RECONNECTING before it is closed. Provisional (D08). */
    public static final int CONNECT_TIMEOUT_TICKS = 200;
    /** How long an interrupted session may wait for a reconnection. Provisional (D08); PRD 14.3. */
    public static final int RECONNECT_WINDOW_TICKS = 100;

    private final SessionKind kind;
    private final Map<UUID, Session> sessions = new LinkedHashMap<>();

    protected SessionManager(SessionKind kind) {
        this.kind = Objects.requireNonNull(kind, "kind");
    }

    public final SessionKind kind() {
        return kind;
    }

    /** Creates a session in CONNECTING. The caller has already validated the intent. */
    public final Session open(UseIntent intent, long now) {
        if (intent.kind() != kind) {
            throw new IllegalArgumentException("intent is " + intent.kind() + " but this manager holds " + kind);
        }
        Session session = new Session(UUID.randomUUID(), intent, now);
        sessions.put(session.id(), session);
        return session;
    }

    public final Optional<Session> find(UUID id) {
        return Optional.ofNullable(sessions.get(id));
    }

    /** A snapshot of the open sessions. */
    public final List<Session> sessions() {
        return List.copyOf(sessions.values());
    }

    public final int size() {
        return sessions.size();
    }

    public final int countFor(UUID playerId) {
        return (int) sessions.values().stream().filter(s -> s.intent().playerId().equals(playerId)).count();
    }

    /**
     * Moves an open session to {@code next}. Returns {@code false} when the session is unknown or already
     * closed, which is how a late response is ignored. Closing goes through {@link #close}, never here.
     */
    public final boolean advance(UUID id, SessionState next, long now) {
        if (next == SessionState.CLOSED) {
            return false;
        }
        Session session = sessions.get(id);
        return session != null && session.moveTo(next, now);
    }

    /** A transient problem. Only an active or loading session can be interrupted. */
    public final boolean interrupt(UUID id, InterruptCause cause, long now) {
        Session session = sessions.get(id);
        if (session == null || !session.moveTo(SessionState.INTERRUPTED, now)) {
            return false;
        }
        session.interruptedBy(cause);
        return true;
    }

    /** Starts a reconnection. Allowed only while the interruption is still inside its window. */
    public final boolean beginReconnect(UUID id, long now) {
        Session session = sessions.get(id);
        if (session == null || session.state() != SessionState.INTERRUPTED) {
            return false;
        }
        if (now - session.stateSince() > RECONNECT_WINDOW_TICKS) {
            return false;
        }
        return session.moveTo(SessionState.RECONNECTING, now);
    }

    /**
     * Closes a session. Idempotent: a second call, or a call for an unknown id, returns {@code false} and
     * changes nothing. The session is removed, so no tickets, inputs or slots are left behind.
     */
    public final boolean close(UUID id, CloseReason reason) {
        Session session = sessions.remove(id);
        if (session == null) {
            return false;
        }
        session.closedBecause(reason);
        return true;
    }

    /** Closes every session matching {@code predicate}. Returns how many were closed. */
    public final int closeWhere(Predicate<Session> predicate, CloseReason reason) {
        List<UUID> matching = sessions.values().stream().filter(predicate).map(Session::id).toList();
        matching.forEach(id -> close(id, reason));
        return matching.size();
    }

    /** Closes sessions that have waited too long in a connecting state, or in an interruption. */
    public final void tick(long now) {
        List<UUID> expired = sessions.values().stream()
                .filter(session -> isExpired(session, now))
                .map(Session::id)
                .toList();
        expired.forEach(id -> close(id, CloseReason.TIMEOUT));
    }

    static boolean isExpired(Session session, long now) {
        long waited = now - session.stateSince();
        SessionState state = session.state();
        if (state.isConnecting()) {
            return waited >= CONNECT_TIMEOUT_TICKS;
        }
        return state == SessionState.INTERRUPTED && waited >= RECONNECT_WINDOW_TICKS;
    }
}
