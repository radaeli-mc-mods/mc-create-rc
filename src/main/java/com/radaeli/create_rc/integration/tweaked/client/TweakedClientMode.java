package com.radaeli.create_rc.integration.tweaked.client;

import com.getitemfromblock.create_tweaked_controllers.controller.TweakedLinkedControllerClientHandler;

/**
 * Reads the Tweaked Controller's own mode on the client. Only read, never changed: the mod's right-click, its
 * exit key and its lectern keep their behaviour. Load only when Create: Tweaked Controllers is installed.
 */
public final class TweakedClientMode {
    private TweakedClientMode() {
    }

    /** Whether a held Tweaked Controller is in its active mode, outside a lectern. */
    public static boolean activeInHand() {
        return TweakedLinkedControllerClientHandler.MODE == TweakedLinkedControllerClientHandler.Mode.ACTIVE
                && !TweakedLinkedControllerClientHandler.inLectern();
    }
}
