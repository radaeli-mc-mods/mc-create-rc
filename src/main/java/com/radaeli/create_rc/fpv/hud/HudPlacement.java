package com.radaeli.create_rc.fpv.hud;

/**
 * Where one element of the FPV HUD goes: whether it is shown, the screen point it hangs from, the offset from that point
 * in GUI pixels ({@link Anchor}) and the scale of its drawing.
 */
public record HudPlacement(boolean enabled, Anchor anchor, int offsetX, int offsetY, float scale) {
    public HudPlacement withEnabled(boolean value) {
        return new HudPlacement(value, anchor, offsetX, offsetY, scale);
    }

    public HudPlacement withPosition(Anchor at, int x, int y) {
        return new HudPlacement(enabled, at, x, y, scale);
    }

    public HudPlacement withScale(float value) {
        return new HudPlacement(enabled, anchor, offsetX, offsetY, value);
    }
}
