package com.radaeli.create_rc.session;

/** Live pilot sessions: one per controller in use. Redstone output is derived from these (PRD 4.6). */
public final class PilotSessionManager extends SessionManager {
    public PilotSessionManager() {
        super(SessionKind.PILOT);
    }
}
