package com.radaeli.create_rc.session;

/** The two independent session types (PRD 14.1). A player may hold one of each at the same time. */
public enum SessionKind {
    /** Using a bound controller. Only pilot sessions drive redstone output. */
    PILOT,
    /** Observing a camera through goggles. Never counts as a pilot. */
    FPV
}
