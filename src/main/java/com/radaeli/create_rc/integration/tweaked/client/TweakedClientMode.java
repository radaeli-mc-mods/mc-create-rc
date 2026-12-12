package com.radaeli.create_rc.integration.tweaked.client;

import com.getitemfromblock.create_tweaked_controllers.controller.ControllerRedstoneOutput;
import com.getitemfromblock.create_tweaked_controllers.controller.TweakedControlsUtil;
import com.getitemfromblock.create_tweaked_controllers.controller.TweakedLinkedControllerClientHandler;

/**
 * Reads the Tweaked Controller's own mode and outputs on the client. Only read, never changed: the mod's right-click, its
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

    /** Whether gamepad button {@code index} (0..14, GLFW order) is held, as the controller outputs it. */
    public static boolean button(int index) {
        ControllerRedstoneOutput output = TweakedControlsUtil.output;
        Boolean[] buttons = output == null ? null : output.buttons;
        return buttons != null && index >= 0 && index < buttons.length && Boolean.TRUE.equals(buttons[index]);
    }

    /** How far axis direction {@code index} (0..9, the mod's order) is pushed, 0..1 from its 0..15 signal. */
    public static float axis(int index) {
        ControllerRedstoneOutput output = TweakedControlsUtil.output;
        Byte[] axes = output == null ? null : output.axis;
        if (axes == null || index < 0 || index >= axes.length || axes[index] == null) {
            return 0F;
        }
        return Math.max(0F, Math.min(1F, axes[index] / 15F));
    }
}
