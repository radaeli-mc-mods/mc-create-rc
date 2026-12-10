package com.radaeli.create_rc.session;

import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * A temporary session created from a {@link UseIntent}. It exists only while the server holds it: it is
 * never written to disk, and closing it removes it from its manager.
 *
 * <p>Mutated only by {@link SessionManager} on the server thread.
 */
public final class Session {
    private final UUID id;
    private UseIntent intent;
    private SessionState state = SessionState.CONNECTING;
    private long stateSince;
    private long lastActivity;
    @Nullable
    private InterruptCause interruptCause;
    @Nullable
    private CloseReason closeReason;

    Session(UUID id, UseIntent intent, long now) {
        this.id = Objects.requireNonNull(id, "id");
        this.intent = Objects.requireNonNull(intent, "intent");
        this.stateSince = now;
        this.lastActivity = now;
    }

    public UUID id() {
        return id;
    }

    public UseIntent intent() {
        return intent;
    }

    public SessionState state() {
        return state;
    }

    /** The server tick at which the current state was entered. */
    public long stateSince() {
        return stateSince;
    }

    /** The last tick at which the client proved it was still using the session (entering ACTIVE or a heartbeat). */
    public long lastActivity() {
        return lastActivity;
    }

    public Optional<InterruptCause> interruptCause() {
        return Optional.ofNullable(interruptCause);
    }

    public Optional<CloseReason> closeReason() {
        return Optional.ofNullable(closeReason);
    }

    boolean moveTo(SessionState next, long now) {
        if (!state.canMoveTo(next)) {
            return false;
        }
        state = next;
        stateSince = now;
        if (next == SessionState.ACTIVE) {
            lastActivity = now;
        }
        if (next != SessionState.INTERRUPTED) {
            interruptCause = null;
        }
        return true;
    }

    /** The same use, now of another installation: the one this session was on was merged into it (D06). */
    void retarget(UUID rcuId) {
        intent = new UseIntent(intent.kind(), intent.playerId(), rcuId, intent.cameraId(), intent.diagnostic());
    }

    void touched(long now) {
        lastActivity = now;
    }

    void interruptedBy(InterruptCause cause) {
        interruptCause = Objects.requireNonNull(cause, "cause");
    }

    void closedBecause(CloseReason reason) {
        state = SessionState.CLOSED;
        closeReason = Objects.requireNonNull(reason, "reason");
    }
}
