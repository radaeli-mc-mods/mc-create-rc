package com.radaeli.create_rc.pilot;

/**
 * The redstone output of an RCU (PRD 4.6). Pure, so the rule can be tested without a world.
 *
 * <p>Only pilot sessions count. FPV observers never drive the output, so a player who is only watching
 * through goggles cannot trigger the safety mechanisms built on it. The owner turns the output on per RCU; it is off
 * by default, so an RCU next to a contraption's controls does not drive them.
 */
public final class PilotOutputRule {
    public static final int FULL_POWER = 15;

    private PilotOutputRule() {
    }

    /**
     * @param activePilot   whether at least one pilot session of the installation is active
     * @param outputEnabled whether the RCU's output is turned on
     */
    public static int strengthFor(boolean activePilot, boolean outputEnabled) {
        return activePilot && outputEnabled ? FULL_POWER : 0;
    }
}
