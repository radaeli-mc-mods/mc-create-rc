package com.radaeli.create_rc.fpv.hud;

import java.util.Locale;

/**
 * The elements of the FPV HUD the player can turn on and off, move and scale. Each one's default placement reproduces
 * the HUD as it was drawn before it became editable; the frame, the goggles' curtain, the static and the signal plate
 * are the screen itself and are not elements. The order is the drawing order.
 */
public enum HudElement {
    /** The optional optical reticle: on or off only, always at the centre. */
    RETICLE(Anchor.CENTER, 0, 0, false, false),
    /** Camera, signal state and {@code CTRL} while piloting. */
    CAMERA_STATUS(Anchor.TOP_LEFT, 6, 8, true, true),
    /** Latency and link. */
    LINK(Anchor.TOP_RIGHT, 6, 8, true, true),
    /** The blinking weak-signal warning under the mode. */
    SIGNAL_WARNING(Anchor.TOP, 0, 34, true, true),
    /** {@code FPV}, and the field of view for a moment after it changed. */
    MODE(Anchor.TOP, 0, 10, true, true),
    /* The bottom corners sit inside the frame as the top ones do: 6 pixels in and 8 from the edge. */
    SPEED(Anchor.BOTTOM_LEFT, 6, 8, true, true),
    ALTITUDE(Anchor.BOTTOM_RIGHT, 6, 8, true, true),
    /*
     * The GPS upgrade's three elements, stacked above the altitude. The distance and the wide coordinates fit under the
     * line of the camera keys (71 to 80 pixels up), so they never cover its end on a small screen.
     */
    /** The distance from the installation to the player. */
    GPS_DISTANCE(Anchor.BOTTOM_RIGHT, 6, 25, true, true),
    /** The installation's coordinates. */
    GPS_COORDINATES(Anchor.BOTTOM_RIGHT, 6, 42, true, true),
    /** The compass rose that turns with the camera, with the heading and the player on its rim. */
    GPS_COMPASS(Anchor.BOTTOM_RIGHT, 6, 59, true, true),
    /** The keys that switch camera, above the hotbar. */
    CAMERA_HINT(Anchor.BOTTOM, 0, 71, true, true),
    /** The controller in use, drawn above the speed. */
    CONTROLLER(Anchor.BOTTOM_LEFT, 6, 24, true, true);

    private final Anchor anchor;
    private final int offsetX;
    private final int offsetY;
    private final boolean adjustable;
    private final boolean enabledByDefault;

    HudElement(Anchor anchor, int offsetX, int offsetY, boolean adjustable, boolean enabledByDefault) {
        this.anchor = anchor;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.adjustable = adjustable;
        this.enabledByDefault = enabledByDefault;
    }

    /** Whether it can be moved and scaled; otherwise it can only be turned on and off. */
    public boolean adjustable() {
        return adjustable;
    }

    public HudPlacement defaultPlacement() {
        return new HudPlacement(enabledByDefault, anchor, offsetX, offsetY, 1F);
    }

    /** The name in the layout file. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The element's name in the editor. */
    public String translationKey() {
        return "hud.create_rc.editor.element." + id();
    }
}
