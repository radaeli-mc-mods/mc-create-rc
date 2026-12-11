package com.radaeli.create_rc.fpv;

import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.InterruptCause;
import com.radaeli.create_rc.session.SessionState;

import java.util.Optional;

/**
 * What the FPV HUD says about a session (PRD 12.3), derived from the server's session state alone. Plain data,
 * so that the mapping can be tested without a game.
 *
 * <ul>
 *     <li>{@link #SIGNAL_LOST} is a view out of the antenna's range: full static, for as long as it takes.</li>
 *     <li>{@link #coversView()}: the player sees the signal screen instead of their own view: connecting,
 *     loading, or waiting for a transient interruption to end. The screen never covers a live image.</li>
 *     <li>{@link #CAMERA_UNAVAILABLE} gives the player's own view back (PRD 15.3) while the session waits for a
 *     camera.</li>
 *     <li>{@link #CONNECTION_LOST} is the end of a session that failed (time-out, destination lost); the HUD
 *     shows it for a moment over the player's own view. {@link #ENDED} is any other end, shown as nothing.</li>
 * </ul>
 */
public enum FpvSignal {
    CONNECTING,
    LOADING,
    CONNECTED,
    RECONNECTING,
    SIGNAL_LOST,
    CAMERA_UNAVAILABLE,
    CONNECTION_LOST,
    ENDED;

    private static final FpvSignal[] VALUES = values();

    public static FpvSignal of(SessionState state, Optional<InterruptCause> cause, Optional<CloseReason> reason) {
        return switch (state) {
            case CONNECTING -> CONNECTING;
            case LOADING -> LOADING;
            case ACTIVE -> CONNECTED;
            case RECONNECTING -> RECONNECTING;
            case INTERRUPTED -> cause.map(FpvSignal::ofInterruption).orElse(RECONNECTING);
            case CLOSED -> reason.map(FpvSignal::ofClose).orElse(ENDED);
        };
    }

    private static FpvSignal ofInterruption(InterruptCause cause) {
        return switch (cause) {
            case CAMERA_UNAVAILABLE -> CAMERA_UNAVAILABLE;
            case OUT_OF_RANGE -> SIGNAL_LOST;
            default -> RECONNECTING;
        };
    }

    private static FpvSignal ofClose(CloseReason reason) {
        return switch (reason) {
            case TIMEOUT, DESTINATION_LOST -> CONNECTION_LOST;
            default -> ENDED;
        };
    }

    /** The session is waiting for an image: the signal screen replaces the player's own view. */
    public boolean coversView() {
        return this == CONNECTING || this == LOADING || this == RECONNECTING || this == SIGNAL_LOST;
    }

    /** The session is over; nothing more will be said about it. */
    public boolean terminal() {
        return this == CONNECTION_LOST || this == ENDED;
    }

    public static FpvSignal byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : ENDED;
    }
}
