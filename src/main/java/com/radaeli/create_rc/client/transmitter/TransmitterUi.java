package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.platform.InputConstants;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.control.AxisSource;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

/**
 * What the transmitter screens share: the Slate &amp; Copper-RF palette of the mod's R-UI screens, the names of slots
 * and keys, and how a frequency pair reads in a line of text. Client only.
 */
public final class TransmitterUi {
    private TransmitterUi() {
    }

    public static Component slotName(ControlLayout.Slot slot) {
        return slotName(slot.ref());
    }

    public static Component slotName(String slotRef) {
        return Component.translatable("transmitter.create_rc.slot." + slotRef);
    }

    /** What an axis reads: its keys, a mouse axis or a gamepad axis. */
    public static Component sourceName(AxisSource source) {
        return switch (source.kind()) {
            case KEYS -> Component.translatable("gui.create_rc.transmitter.source.keys");
            case MOUSE_X -> Component.translatable("gui.create_rc.transmitter.source.mouse_x");
            case MOUSE_Y -> Component.translatable("gui.create_rc.transmitter.source.mouse_y");
            case GAMEPAD_AXIS -> Component.translatable("gui.create_rc.transmitter.source.gamepad", source.gamepadAxis() + 1);
        };
    }

    public static Component keyName(KeyRef key) {
        if (key == null || key.isNone()) {
            return Component.translatable("gui.create_rc.transmitter.no_key");
        }
        InputConstants.Type type = InputConstants.Type.values()[Mth.clamp(key.type(), 0, 2)];
        return type.getOrCreate(key.code()).getDisplayName();
    }

    /** "Stick + Iron Ingot", or "empty". */
    public static Component pairName(FrequencyPair pair) {
        if (pair.isEmpty()) {
            return Component.translatable("gui.create_rc.transmitter.pair_empty");
        }
        MutableComponent line = Component.empty();
        line.append(pair.first().isEmpty() ? Component.literal("-") : pair.first().getHoverName());
        line.append(" + ");
        line.append(pair.second().isEmpty() ? Component.literal("-") : pair.second().getHoverName());
        return line;
    }
}
