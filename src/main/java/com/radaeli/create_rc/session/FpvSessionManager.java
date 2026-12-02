package com.radaeli.create_rc.session;

/** Live FPV sessions: observation only. These never count as pilots. */
public final class FpvSessionManager extends SessionManager {
    public FpvSessionManager() {
        super(SessionKind.FPV);
    }
}
