package com.radaeli.create_rc.fpv.hud;

/** The rectangle of the screen an element of the FPV HUD takes, in GUI pixels. */
public record HudBox(int x, int y, int width, int height) {
    public int right() {
        return x + width;
    }

    public int bottom() {
        return y + height;
    }

    public boolean contains(double px, double py) {
        return px >= x && px < right() && py >= y && py < bottom();
    }
}
