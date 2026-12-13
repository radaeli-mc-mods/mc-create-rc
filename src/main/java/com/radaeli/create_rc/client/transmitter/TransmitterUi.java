package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.platform.InputConstants;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.control.AxisSource;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.ruilib.ui.UiPalette;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

/**
 * What the transmitter screens share: the Slate &amp; Copper-RF palette of the mod's R-UI screens, the names of slots
 * and keys, and how a frequency pair reads in a line of text. Client only.
 */
public final class TransmitterUi {
    public static final int TEXT = 0xFFECEFF4;
    public static final int MUTED = 0xFF8A93A2;
    public static final int COPPER = 0xFFD67B5B;
    public static final int COBALT = 0xFF5371C6;
    public static final int AMBER = 0xFFE4B763;
    public static final int RED = 0xFFE05252;
    public static final int GREEN = 0xFF6BE06B;
    public static final int WELL = 0xFF0E1013;
    public static final int ROW = 0xFF1A1D22;
    public static final int ROW_HOVER = 0xFF232830;
    public static final int EDGE = 0xFF2B3038;
    public static final int EDGE_LIGHT = 0xFF4A505C;

    public static final UiPalette PALETTE = new UiPalette(
            0x55090A0C, // screen backdrop
            0xF2141619, // panel
            ROW,        // card / surface
            EDGE,       // border
            0xFF262B33, // divider
            TEXT,       // text
            MUTED,      // mutedText
            COPPER,     // accent
            0xFF20242B, // button
            0xFF292E37, // buttonHover
            ROW,        // buttonPressed
            EDGE_LIGHT, // disabled
            0xFFC87456, // focus
            0x88000000, // overlay
            GREEN,      // success
            AMBER,      // warning
            RED         // error
    );

    public static final UiTheme THEME = new UiTheme(PALETTE, UiTheme.DARK.tokens());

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
