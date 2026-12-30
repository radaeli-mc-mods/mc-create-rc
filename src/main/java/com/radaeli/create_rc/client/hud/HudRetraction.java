package com.radaeli.create_rc.client.hud;

import java.util.OptionalInt;

/**
 * When and how the bottom of the vanilla HUD (hotbar, bars, hearts and food) slides down out of the screen and back.
 * Pure: no Minecraft classes, time in milliseconds.
 *
 * <p>The HUD hides while it is wanted out of the way (the transmitter in use, an FPV view) and comes back when it no
 * longer is. Going from one reason to the other does not bring it back: it is only released after
 * {@link #RELEASE_MILLIS} with no reason at all. Something the player should see (the selected slot changed, damage)
 * brings it up for {@link #PEEK_MILLIS}, after which it slides away again.
 *
 * <p>The HUD moves as {@link #ROWS} rows, each by whole GUI pixels: the hotbar (row 0), the experience bar, and the
 * hearts and food above. The row at the front of the movement leaves first and the others follow a little later, so
 * no row ever passes over another: going down the hotbar leads, coming up the top row does. Going down, the rows lift
 * by a couple of pixels and then drop; coming up, they rise a couple of pixels past their place and settle.
 */
public final class HudRetraction {
    public static final int ROWS = 3;
    /** How far down a hidden row is, in GUI pixels: below the screen for every row of the vanilla HUD. */
    public static final int DEPTH = 64;
    public static final long HIDE_MILLIS = 300L;
    public static final long SHOW_MILLIS = 400L;
    /** How much later each following row starts. */
    public static final long STAGGER_MILLIS = 60L;
    /** How long the HUD stays up for something the player should see. */
    public static final long PEEK_MILLIS = 2500L;
    /** How long the HUD waits, after the last reason to hide it went, before it comes back. */
    public static final long RELEASE_MILLIS = 300L;
    /** How far a row lifts before it drops, and overshoots coming up (back easing). */
    private static final float ANTICIPATION = 0.8F;
    private static final float OVERSHOOT = 1.1F;
    /** The shortest a movement may be, as a share of the full one, when it turns back from part of the way. */
    private static final float SHORTEST = 0.3F;

    private boolean hidden;
    private long turnedAt = Long.MIN_VALUE / 2;
    private final float[] from = new float[ROWS];
    private boolean wanted;
    private long releasedAt = -1L;
    private long peekUntil;

    /**
     * Follows what is wanted now: {@code hide} is whether any reason to hide the HUD holds.
     */
    public void update(long now, boolean hide) {
        if (hide) {
            wanted = true;
            releasedAt = -1L;
        } else if (wanted) {
            if (releasedAt < 0L) {
                releasedAt = now;
            }
            if (now - releasedAt >= RELEASE_MILLIS) {
                wanted = false;
                releasedAt = -1L;
                peekUntil = 0L;
            }
        }
        boolean target = wanted && now >= peekUntil;
        if (target != hidden) {
            turn(now, target);
        }
    }

    /** Something the player should see happened: the HUD comes up for a while, if it is hidden. */
    public void peek(long now) {
        if (wanted) {
            peekUntil = now + PEEK_MILLIS;
            if (hidden) {
                turn(now, false);
            }
        }
    }

    public void reset() {
        hidden = false;
        wanted = false;
        releasedAt = -1L;
        peekUntil = 0L;
        turnedAt = Long.MIN_VALUE / 2;
        java.util.Arrays.fill(from, 0F);
    }

    /** Whether the HUD is going away or gone (rather than coming back or there). */
    public boolean hiding() {
        return hidden;
    }

    /** How far down {@code row} is, in whole GUI pixels; negative while it overshoots its place coming up. */
    public int offset(int row, long now) {
        return Math.round(progress(row, now) * DEPTH);
    }

    /** Whether {@code row} is all the way down, out of the screen. */
    public boolean gone(int row, long now) {
        return hidden && progress(row, now) >= 1F;
    }

    /**
     * Where what belongs to {@code row} is drawn now: its {@link #offset}, or nothing once the row is {@link #gone}. A
     * negative offset is a row on the screen, a little above its place.
     */
    public OptionalInt place(int row, long now) {
        return gone(row, now) ? OptionalInt.empty() : OptionalInt.of(offset(row, now));
    }

    /** Whether every row is in its place and staying there: nothing to move. */
    public boolean resting(long now) {
        if (hidden) {
            return false;
        }
        for (int row = 0; row < ROWS; row++) {
            if (progress(row, now) != 0F) {
                return false;
            }
        }
        return true;
    }

    /** How far down {@code row} is, 0 in place, 1 out of the screen. */
    public float progress(int row, long now) {
        float start = from[row];
        long delay = (hidden ? row : ROWS - 1 - row) * STAGGER_MILLIS;
        long elapsed = now - turnedAt - delay;
        if (hidden) {
            float span = Math.max(SHORTEST, 1F - start) * HIDE_MILLIS;
            float u = clamp(elapsed / span);
            return u >= 1F ? 1F : start + (1F - start) * easeInBack(u);
        }
        float span = Math.max(SHORTEST, start) * SHOW_MILLIS;
        float u = clamp(elapsed / span);
        return u >= 1F ? 0F : start * (1F - easeOutBack(u));
    }

    private void turn(long now, boolean hide) {
        for (int row = 0; row < ROWS; row++) {
            from[row] = Math.max(0F, Math.min(1F, progress(row, now)));
        }
        hidden = hide;
        turnedAt = now;
    }

    static float easeInBack(float u) {
        return (ANTICIPATION + 1F) * u * u * u - ANTICIPATION * u * u;
    }

    static float easeOutBack(float u) {
        float v = u - 1F;
        return 1F + (OVERSHOOT + 1F) * v * v * v + OVERSHOOT * v * v;
    }

    private static float clamp(float u) {
        return u < 0F ? 0F : Math.min(1F, u);
    }
}
