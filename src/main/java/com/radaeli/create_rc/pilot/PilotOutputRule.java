package com.radaeli.create_rc.pilot;

/**
 * The redstone output of an RCU (PRD 4.6). Pure, so the rule can be tested without a world.
 *
 * <p>Only pilot sessions count. FPV observers never drive the output, so a player who is only watching
 * through goggles cannot trigger the safety mechanisms built on it.
 */
public final class PilotOutputRule {
    public static final int FULL_POWER = 15;

    private PilotOutputRule() {
    }

    /** @param activePilot whether at least one pilot session of the installation is active */
    public static int strengthFor(boolean activePilot) {
        return activePilot ? FULL_POWER : 0;
    }
}
