package com.radaeli.create_rc.session;

/**
 * Lifecycle of a temporary session. "Idle" is not a state: an idle player simply has no session.
 * {@link #CLOSED} is terminal, so a late response for a closed session cannot reopen it.
 */
public enum SessionState {
    CONNECTING,
    LOADING,
    ACTIVE,
    INTERRUPTED,
    RECONNECTING,
    CLOSED;

    public boolean canMoveTo(SessionState next) {
        return switch (this) {
            case CONNECTING -> next == LOADING || next == ACTIVE || next == INTERRUPTED || next == CLOSED;
            case LOADING -> next == ACTIVE || next == INTERRUPTED || next == CLOSED;
            case ACTIVE -> next == INTERRUPTED || next == CLOSED;
            case INTERRUPTED -> next == RECONNECTING || next == CLOSED;
            case RECONNECTING -> next == ACTIVE || next == LOADING || next == INTERRUPTED || next == CLOSED;
            case CLOSED -> false;
        };
    }

    /** States in which the destination is still being connected, and which therefore time out. */
    public boolean isConnecting() {
        return this == CONNECTING || this == LOADING || this == RECONNECTING;
    }
}
