package com.radaeli.create_rc.client.transmitter;

import com.radaeli.create_rc.client.fpv.FpvHud;
import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.transmitter.control.ControlLayout;

import java.util.UUID;
import net.minecraft.world.item.ItemStack;

/**
 * What the drawn controls of a player's transmitter show: the inputs that player's client reports (eased, so keys
 * sink over a few frames), and whether the light on its lid is on.
 */
public final class TransmitterInputs {
    private TransmitterInputs() {
    }

    /**
     * Whether the lid's light is on, which tells the connection: the transmitter is in use, bound to an RCU and, for
     * the local player observing through FPV, with signal.
     */
    static boolean lit(ItemStack stack, UUID player, boolean own) {
        return TransmitterPoses.inUse(player) && PairableItems.boundRcu(stack) != null
                && !(own && FpvHud.antennaBars() == 0);
    }

    /** How bright the antennas' tips blink: once every two seconds while the connection's light is on. */
    static float beacon(boolean lit, UUID player) {
        return lit ? TransmitterPoses.beacon(player) : 0F;
    }

    /** The controls of {@code player}'s transmitter. */
    public static TransmitterControls.Pose controls(UUID player) {
        return new TransmitterControls.Pose() {
            @Override
            public float press(String input) {
                return TransmitterPoses.press(player, input);
            }

            @Override
            public boolean keypad(int key) {
                return TransmitterPoses.held(player, ControlLayout.keypadId(key));
            }
        };
    }
}
