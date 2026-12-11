package com.radaeli.create_rc.client.transmitter;

import com.radaeli.create_rc.client.fpv.FpvHud;
import com.radaeli.create_rc.transmitter.control.ControlLayout;

import java.util.UUID;

/**
 * What the drawn controls of a player's transmitter show: the inputs that player's client reports (eased, so keys
 * sink over a few frames), and for the local player the antenna link's bars on the lid's screen.
 */
public final class TransmitterInputs {
    private TransmitterInputs() {
    }

    /** The controls of {@code player}'s transmitter; {@code own} adds the local player's signal bars. */
    public static TransmitterControls.Pose controls(UUID player, boolean own) {
        int bars = own ? FpvHud.antennaBars() : -1;
        return new TransmitterControls.Pose() {
            @Override
            public float press(String input) {
                return TransmitterPoses.press(player, input);
            }

            @Override
            public boolean keypad(int key) {
                return TransmitterPoses.held(player, ControlLayout.keypadId(key));
            }

            @Override
            public int bars() {
                return bars;
            }
        };
    }
}
