package com.radaeli.create_rc.client.ui;

import com.radaeli.ruilib.ui.Insets;
import com.radaeli.ruilib.ui.UiMotion;
import com.radaeli.ruilib.ui.UiPalette;
import com.radaeli.ruilib.ui.UiRadii;
import com.radaeli.ruilib.ui.UiTheme;
import com.radaeli.ruilib.ui.UiTokens;
import com.radaeli.ruilib.ui.UiTypography;

/**
 * The one theme of the mod's screens (docs/GUIA-VISUAL.md, "Telas"): slate plates in a hairline frame with square
 * corners, copper as the accent. The other colours only ever mean something: green is on or answering, amber is
 * waiting or a warning, red is an error, cobalt is a key. No screen keeps colours of its own (UiConventionsTest).
 */
public final class RcTheme {
    public static final int TEXT = 0xFFECEFF4;
    public static final int MUTED = 0xFF8A93A2;
    public static final int COPPER = 0xFFD67B5B;
    public static final int COPPER_DARK = 0xFFC87456;
    public static final int COBALT = 0xFF7E98E0;
    public static final int GREEN = 0xFF6BE06B;
    public static final int AMBER = 0xFFE4B763;
    public static final int RED = 0xFFE05252;
    /** Behind lists, slots and drawings. */
    public static final int WELL = 0xFF0E1013;
    public static final int CARD = 0xFF1A1D22;
    public static final int CARD_HOVER = 0xFF232830;
    public static final int CARD_SELECTED = 0xFF2A2623;
    public static final int EDGE = 0xFF2B3038;
    public static final int EDGE_LIGHT = 0xFF4A505C;
    /** A socket with nothing in it, and other parts at rest. */
    public static final int OFF = 0xFF6A6460;
    public static final int CLEAR = 0x00000000;

    public static final UiPalette PALETTE = new UiPalette(
            0x55090A0C,  // screen backdrop
            0xF2141619,  // panel
            CARD,
            EDGE,        // border
            0xFF262B33,  // divider
            TEXT,
            MUTED,
            COPPER,      // accent
            0xFF20242B,  // button
            0xFF292E37,  // button hover
            CARD,        // button pressed
            EDGE_LIGHT,  // disabled
            COPPER_DARK, // focus
            0x88000000,  // overlay
            GREEN,       // success
            AMBER,       // warning
            RED,         // error
            WELL         // text on the accent
    );

    public static final UiTheme THEME = theme(PALETTE);

    private RcTheme() {
    }

    /** The mod's spacing and square corners under another palette, for a screen drawn over the game. */
    public static UiTheme theme(UiPalette palette) {
        return new UiTheme(palette, new UiTokens(Insets.all(8), Insets.all(6), 4, 6, 10, Insets.symmetric(6, 3), 16, 14,
                UiTypography.DEFAULT, new UiRadii(0, 0, 0, 0), UiMotion.DEFAULT));
    }
}
