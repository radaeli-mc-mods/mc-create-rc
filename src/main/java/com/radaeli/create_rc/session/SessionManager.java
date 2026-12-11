package com.radaeli.create_rc.session;

import java.util.ArrayList;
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
 * <p>Listeners are told about every state change, after it happened. Game code uses them to route
 * inputs and to update redstone; the manager itself stays free of game types.
 *
 * <p>Not thread-safe. The server thread is the only caller.
 */
public abstract class SessionManager {
    /** How long a session may stay in CONNECTING or RECONNECTING before it is closed. Provisional (D08). */
    public static final int CONNECT_TIMEOUT_TICKS = 200;
    /** How long an interrupted session may wait for a reconnection. Provisional (D08); PRD 14.3. */
    public static final int RECONNECT_WINDOW_TICKS = 100;
    /**
     * How long an active session may go without a heartbeat before it is closed. Provisional (D08), so a
     * client that freezes without disconnecting does not keep a pilot session, and its redstone, alive.
     */
    public static final int ACTIVITY_TIMEOUT_TICKS = 60;
    /** Default for {@link #loadTimeoutTicks()}. Provisional (D08). */
    public static final int DEFAULT_LOAD_TIMEOUT_TICKS = 600;

    private static int loadTimeoutTicks = DEFAULT_LOAD_TIMEOUT_TICKS;

    /** Receives every state change, closing included. {@code previous} is the state before the change. */
    @FunctionalInterface
    public interface Listener {
        void stateChanged(Session session, SessionState previous);
    }

    private final SessionKind kind;
    private final Map<UUID, Session> sessions = new LinkedHashMap<>();
    private final List<Listener> listeners = new ArrayList<>();

    protected SessionManager(SessionKind kind) {
        this.kind = Objects.requireNonNull(kind, "kind");
    }

    public final SessionKind kind() {
        return kind;
    }

    public final void addListener(Listener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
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

    /** Whether any open session satisfies {@code predicate}. Reads the live map, without copying it. */
    public final boolean anyMatch(Predicate<Session> predicate) {
        return sessions.values().stream().anyMatch(predicate);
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
        if (session == null) {
            return false;
        }
        SessionState previous = session.state();
        if (!session.moveTo(next, now)) {
            return false;
        }
        notifyChanged(session, previous);
        return true;
    }

    /**
     * The link to the installation is out of range. A session in any open state starts waiting for it, and a session
     * that was already waiting for something else now waits for the range: unlike any other interruption, this one
     * has no window, so the session stays until the link returns or something else closes it.
     */
    public final boolean loseRange(UUID id, long now) {
        Session session = sessions.get(id);
        if (session == null) {
            return false;
        }
        if (session.state() == SessionState.INTERRUPTED) {
            session.interruptedBy(InterruptCause.OUT_OF_RANGE);
            return true;
        }
        return interrupt(id, InterruptCause.OUT_OF_RANGE, now);
    }

    /** A transient problem. A session that is still connecting, loading or reconnecting can be interrupted too. */
    public final boolean interrupt(UUID id, InterruptCause cause, long now) {
        Session session = sessions.get(id);
        if (session == null) {
            return false;
        }
        SessionState previous = session.state();
        if (!session.moveTo(SessionState.INTERRUPTED, now)) {
            return false;
        }
        session.interruptedBy(cause);
        notifyChanged(session, previous);
        return true;
    }

    /**
     * Starts a reconnection. Allowed only while the interruption is still inside its window; one that is out of range
     * has no window.
     */
    public final boolean beginReconnect(UUID id, long now) {
        Session session = sessions.get(id);
        if (session == null || session.state() != SessionState.INTERRUPTED) {
            return false;
        }
        if (!waitsForRange(session) && now - session.stateSince() > RECONNECT_WINDOW_TICKS) {
            return false;
        }
        SessionState previous = session.state();
        if (!session.moveTo(SessionState.RECONNECTING, now)) {
            return false;
        }
        notifyChanged(session, previous);
        return true;
    }

    /**
     * Records that the client is still using an active session. Returns {@code false} when the session is
     * unknown or not active; a heartbeat for anything else changes nothing.
     */
    public final boolean touch(UUID id, long now) {
        Session session = sessions.get(id);
        if (session == null || session.state() != SessionState.ACTIVE) {
            return false;
        }
        session.touched(now);
        return true;
    }

    /**
     * Moves every open session of {@code from} to {@code to}, keeping its state. No listener is told: nothing about
     * the session changed except which identity answers for it, and the per-tick checks judge it from there.
     *
     * @return how many sessions moved
     */
    public final int retarget(UUID from, UUID to) {
        int moved = 0;
        for (Session session : sessions.values()) {
            if (session.intent().rcuId().equals(from)) {
                session.retarget(to);
                moved++;
            }
        }
        return moved;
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
        SessionState previous = session.state();
        session.closedBecause(reason);
        notifyChanged(session, previous);
        return true;
    }

    /** Closes every session matching {@code predicate}. Returns how many were closed. */
    public final int closeWhere(Predicate<Session> predicate, CloseReason reason) {
        List<UUID> matching = sessions.values().stream().filter(predicate).map(Session::id).toList();
        matching.forEach(id -> close(id, reason));
        return matching.size();
    }

    /**
     * Closes sessions that have waited too long: connecting states and interruptions wait for their
     * destination, and active sessions wait for their next heartbeat.
     */
    public final void tick(long now) {
        List<UUID> expired = sessions.values().stream()
                .filter(session -> isExpired(session, now))
                .map(Session::id)
                .toList();
        expired.forEach(id -> close(id, CloseReason.TIMEOUT));
    }

    /**
     * How long a session may stay in LOADING. Longer than the other connecting states, because finding and
     * loading an unloaded structure, and generating terrain around it, takes time (POC 02). Administrative.
     */
    public static int loadTimeoutTicks() {
        return loadTimeoutTicks;
    }

    public static void setLoadTimeoutTicks(int ticks) {
        loadTimeoutTicks = Math.max(1, ticks);
    }

    static boolean isExpired(Session session, long now) {
        SessionState state = session.state();
        if (state == SessionState.LOADING) {
            return now - session.stateSince() >= loadTimeoutTicks;
        }
        if (state.isConnecting()) {
            return now - session.stateSince() >= CONNECT_TIMEOUT_TICKS;
        }
        if (state == SessionState.INTERRUPTED) {
            return !waitsForRange(session) && now - session.stateSince() >= RECONNECT_WINDOW_TICKS;
        }
        return state == SessionState.ACTIVE && now - session.lastActivity() >= ACTIVITY_TIMEOUT_TICKS;
    }

    private static boolean waitsForRange(Session session) {
        return session.interruptCause().orElse(null) == InterruptCause.OUT_OF_RANGE;
    }

    private void notifyChanged(Session session, SessionState previous) {
        // Copied, so a listener that adds another listener cannot break this loop.
        for (Listener listener : List.copyOf(listeners)) {
            listener.stateChanged(session, previous);
        }
    }
}
