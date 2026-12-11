package com.radaeli.create_rc.session;

/** Transient problems that allow a session to try to reconnect, as opposed to the closing reasons. */
public enum InterruptCause {
    /** The destination's chunks were unloaded. */
    DESTINATION_UNLOADED,
    /** The selected camera is momentarily unavailable. */
    CAMERA_UNAVAILABLE,
    /** The player changed dimension. */
    DIMENSION_CHANGED,
    /** Remote tracking stopped delivering data. */
    TRACKING_LOST,
    /**
     * The player is beyond the range of the installation's antenna (or of Create's own range without one). The only
     * cause without a reconnection window.
     */
    OUT_OF_RANGE
}
