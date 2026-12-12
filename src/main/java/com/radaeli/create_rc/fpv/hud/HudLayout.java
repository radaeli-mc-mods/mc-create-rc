package com.radaeli.create_rc.fpv.hud;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * The player's arrangement of the FPV HUD, with the rules to resolve it on a screen and to edit it. Elements are
 * measured by the client at scale 1; this class only deals in sizes. Every placement it holds is valid: an element that
 * cannot be moved keeps its default position and scale, and scales are whole steps in range.
 */
public final class HudLayout {
    public static final float MIN_SCALE = 0.5F;
    public static final float MAX_SCALE = 2F;
    public static final float SCALE_STEP = 0.25F;
    /** The grid an element lands on when dragged, in GUI pixels. */
    public static final int GRID = 2;
    /** An element dropped this close to the screen's centre line snaps onto it. */
    public static final int CENTER_SNAP = 4;

    private final EnumMap<HudElement, HudPlacement> placements = new EnumMap<>(HudElement.class);

    /** The default layout: the HUD as it is drawn with nothing customised. */
    public HudLayout() {
        resetAll();
    }

    public HudLayout copy() {
        HudLayout copy = new HudLayout();
        copy.copyFrom(this);
        return copy;
    }

    public void copyFrom(HudLayout other) {
        placements.putAll(other.placements);
    }

    public HudPlacement placement(HudElement element) {
        return placements.get(element);
    }

    public boolean enabled(HudElement element) {
        return placement(element).enabled();
    }

    public void set(HudElement element, HudPlacement placement) {
        Objects.requireNonNull(placement.anchor(), "anchor");
        HudPlacement valid = element.adjustable()
                ? placement.withScale(snapScale(placement.scale()))
                : element.defaultPlacement().withEnabled(placement.enabled());
        placements.put(element, valid);
    }

    public void setEnabled(HudElement element, boolean enabled) {
        set(element, placement(element).withEnabled(enabled));
    }

    /** One scale step larger ({@code steps} positive) or smaller, within the range. */
    public void scaleBy(HudElement element, int steps) {
        set(element, placement(element).withScale(placement(element).scale() + steps * SCALE_STEP));
    }

    /** The allowed scale closest to {@code scale}; 1 for a value that is not a number. */
    public static float snapScale(float scale) {
        if (Float.isNaN(scale)) {
            return 1F;
        }
        float clamped = Math.max(MIN_SCALE, Math.min(MAX_SCALE, scale));
        return Math.round(clamped / SCALE_STEP) * SCALE_STEP;
    }

    /** The size a drawing {@code natural} pixels long takes at {@code scale}. */
    public static int scaled(int natural, float scale) {
        return (int) Math.ceil(natural * scale);
    }

    /**
     * The box of {@code element}, whose drawing is {@code width} by {@code height} at scale 1, on a screen of
     * {@code screenWidth} by {@code screenHeight}. It is always kept inside the screen; one larger than the screen
     * starts at its left or top edge.
     */
    public HudBox resolve(HudElement element, int width, int height, int screenWidth, int screenHeight) {
        HudPlacement placement = placement(element);
        int w = scaled(width, placement.scale());
        int h = scaled(height, placement.scale());
        int x = Anchor.start(placement.anchor().column(), screenWidth, w, placement.offsetX());
        int y = Anchor.start(placement.anchor().row(), screenHeight, h, placement.offsetY());
        return new HudBox(clamp(x, screenWidth - w), clamp(y, screenHeight - h), w, h);
    }

    /**
     * Puts the element's box at ({@code x}, {@code y}), as dragged there: it hangs from the anchor of the screen's third
     * its centre is in. With {@code grid} the offsets are whole grid steps, and a box near a centre line lands on it.
     * The other arguments are those of {@link #resolve}. Nothing happens to an element that cannot be moved.
     */
    public void move(HudElement element, int x, int y, int width, int height, int screenWidth, int screenHeight,
                     boolean grid) {
        if (!element.adjustable()) {
            return;
        }
        HudPlacement placement = placement(element);
        int w = scaled(width, placement.scale());
        int h = scaled(height, placement.scale());
        int left = clamp(x, screenWidth - w);
        int top = clamp(y, screenHeight - h);
        Anchor anchor = Anchor.nearest(left + w / 2, top + h / 2, screenWidth, screenHeight);
        int offsetX = Anchor.offset(anchor.column(), screenWidth, w, left);
        int offsetY = Anchor.offset(anchor.row(), screenHeight, h, top);
        if (grid) {
            offsetX = gridded(anchor.column(), offsetX);
            offsetY = gridded(anchor.row(), offsetY);
        }
        set(element, placement.withPosition(anchor, offsetX, offsetY));
    }

    private static int gridded(int place, int offset) {
        if (place == 1 && Math.abs(offset) <= CENTER_SNAP) {
            return 0;
        }
        return Math.round(offset / (float) GRID) * GRID;
    }

    private static int clamp(int at, int max) {
        return Math.max(0, Math.min(at, max));
    }

    public void reset(HudElement element) {
        placements.put(element, element.defaultPlacement());
    }

    public void resetAll() {
        for (HudElement element : HudElement.values()) {
            reset(element);
        }
    }

    public boolean isDefault(HudElement element) {
        return placement(element).equals(element.defaultPlacement());
    }

    public boolean isDefault() {
        for (HudElement element : HudElement.values()) {
            if (!isDefault(element)) {
                return false;
            }
        }
        return true;
    }

    /** Every placement, by element. */
    public Map<HudElement, HudPlacement> placements() {
        return Map.copyOf(placements);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof HudLayout layout && placements.equals(layout.placements);
    }

    @Override
    public int hashCode() {
        return placements.hashCode();
    }

    @Override
    public String toString() {
        return "HudLayout" + placements;
    }
}
