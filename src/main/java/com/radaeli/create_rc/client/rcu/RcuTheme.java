package com.radaeli.create_rc.client.rcu;

import com.radaeli.create_rc.rcu.UpgradeImpact;
import com.radaeli.ruilib.ui.UiPalette;
import com.radaeli.ruilib.ui.UiTheme;

/**
 * The look shared by the RCU's screens and the FPV HUD editor (Slate &amp; Copper-RF): a dark slate panel, hairline borders and copper as
 * the accent. The R-UI screens use the theme; the upgrades menu, a vanilla container, draws with the same colours.
 */
public final class RcuTheme {
    public static final UiPalette PALETTE = new UiPalette(
            0x55090A0C, // screen backdrop dim (blur stays strictly behind the panel)
            0xF2141619, // panel
            0xFF1A1D22, // card / surface
            0xFF2B3038, // border
            0xFF262B33, // divider
            0xFFECEFF4, // text
            0xFF8A93A2, // mutedText
            0xFFD67B5B, // accent (Copper-RF)
            0xFF20242B, // button
            0xFF292E37, // buttonHover
            0xFF1A1D22, // buttonPressed
            0xFF4A505C, // disabled
            0xFFC87456, // focus (Copper-RF idle)
            0x88000000, // overlay
            0xFF6BE06B, // success (Signal Mint)
            0xFFE4B763, // warning (Caution Amber)
            0xFFE05252  // error (Telemetry Red)
    );

    static final UiTheme THEME = new UiTheme(PALETTE, UiTheme.DARK.tokens());

    /** The idle stripe on the panel's left edge; it turns mint while the RCU is in use. */
    static final int ACCENT_IDLE = 0xFFC87456;
    static final int TEXT_PRIMARY = 0xFFE2E6EC;
    /** Behind item slots and lists. */
    static final int WELL = 0xFF0E1013;

    private RcuTheme() {
    }

    /** The colour of an upgrade card's value. */
    static int color(UpgradeImpact.Emphasis emphasis) {
        return switch (emphasis) {
            case NORMAL -> TEXT_PRIMARY;
            case POSITIVE -> PALETTE.success();
            case MUTED -> PALETTE.mutedText();
            case WARNING -> PALETTE.warning();
        };
    }
}
