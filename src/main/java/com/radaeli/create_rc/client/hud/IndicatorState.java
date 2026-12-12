package com.radaeli.create_rc.client.hud;

/**
 * What an equipment indicator on the left of the game HUD shows for one worn item (the goggles or the transmitter).
 * Pure: no Minecraft classes.
 */
public enum IndicatorState {
    /** Not worn: no indicator. */
    HIDDEN,
    /** Worn but bound to no RCU: drawn dimmed. */
    UNBOUND,
    /** Worn and bound: ready to use. */
    BOUND,
    /** In use (the FPV view open, the transmitter raised): highlighted. */
    ACTIVE;

    public static IndicatorState of(boolean worn, boolean bound, boolean inUse) {
        if (!worn) {
            return HIDDEN;
        }
        if (inUse) {
            return ACTIVE;
        }
        return bound ? BOUND : UNBOUND;
    }
}
