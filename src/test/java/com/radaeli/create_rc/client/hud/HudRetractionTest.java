package com.radaeli.create_rc.client.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HudRetractionTest {
    private static final long HIDDEN_AFTER = HudRetraction.HIDE_MILLIS + 2 * HudRetraction.STAGGER_MILLIS;
    private static final long SHOWN_AFTER = HudRetraction.SHOW_MILLIS + 2 * HudRetraction.STAGGER_MILLIS;

    @Test
    void restsInPlaceUntilWanted() {
        HudRetraction hud = new HudRetraction();
        hud.update(1000L, false);
        assertTrue(hud.resting(1000L));
        for (int row = 0; row < HudRetraction.ROWS; row++) {
            assertEquals(0, hud.offset(row, 1000L));
        }
    }

    @Test
    void slidesDownHotbarFirstAfterLiftingABit() {
        HudRetraction hud = new HudRetraction();
        hud.update(0L, true);
        int lowest = 0;
        for (long t = 0; t <= HIDDEN_AFTER; t += 5) {
            lowest = Math.min(lowest, hud.offset(0, t));
        }
        assertTrue(lowest < 0 && lowest >= -4, "lifts a couple of pixels first: " + lowest);
        long late = HudRetraction.HIDE_MILLIS * 4 / 5;
        assertTrue(hud.offset(0, late) > hud.offset(2, late) + 10, "the hotbar leads going down");
        for (int row = 0; row < HudRetraction.ROWS; row++) {
            assertTrue(hud.gone(row, HIDDEN_AFTER));
            assertEquals(HudRetraction.DEPTH, hud.offset(row, HIDDEN_AFTER));
        }
    }

    /** What is drawn beside a row goes and comes back once with it, the lift before and the overshoot after included. */
    @Test
    void aRowHasAPlaceUntilItIsGoneAndNeverBlinks() {
        HudRetraction hud = new HudRetraction();
        hud.update(0L, true);
        int changes = 0;
        boolean shown = true;
        for (long t = 0; t <= 4000L; t += 5) {
            hud.update(t, t < 2000L);
            boolean now = hud.place(0, t).isPresent();
            assertEquals(!hud.gone(0, t), now);
            changes += now == shown ? 0 : 1;
            shown = now;
        }
        assertTrue(shown);
        assertEquals(2, changes, "out once and in once");
    }

    @Test
    void comesBackTopRowFirstOvershootingItsPlace() {
        HudRetraction hud = hiddenAt(0L);
        long released = HIDDEN_AFTER;
        hud.update(released, false);
        long back = released + HudRetraction.RELEASE_MILLIS;
        hud.update(back, false);
        assertFalse(hud.hiding());
        long mid = back + HudRetraction.SHOW_MILLIS / 2;
        assertTrue(hud.offset(2, mid) < hud.offset(0, mid), "the top row leads coming up");
        int highest = 0;
        for (long t = back; t <= back + SHOWN_AFTER; t += 5) {
            highest = Math.min(highest, hud.offset(2, t));
        }
        assertTrue(highest < 0 && highest >= -4, "overshoots a couple of pixels: " + highest);
        assertTrue(hud.resting(back + SHOWN_AFTER));
    }

    @Test
    void rowsNeverPassOverEachOther() {
        HudRetraction hud = new HudRetraction();
        long t = 0;
        hud.update(t, true);
        for (; t < 2000; t += 5) {
            if (t == 150) {
                hud.update(t, false);
            }
            hud.update(t, t < 150 || t > 900);
            for (int row = 0; row + 1 < HudRetraction.ROWS; row++) {
                assertTrue(hud.offset(row + 1, t) <= hud.offset(row, t) + 3, "row " + (row + 1) + " at " + t);
            }
        }
    }

    @Test
    void goingFromTheTransmitterToFpvKeepsItHidden() {
        HudRetraction hud = hiddenAt(0L);
        long t = HIDDEN_AFTER;
        // The transmitter is put away; the FPV view comes a moment later.
        for (long k = 0; k < HudRetraction.RELEASE_MILLIS - 50; k += 10) {
            hud.update(t + k, false);
            assertTrue(hud.gone(0, t + k));
        }
        hud.update(t + HudRetraction.RELEASE_MILLIS - 50, true);
        assertTrue(hud.gone(0, t + 5000));
        assertTrue(hud.hiding());
    }

    @Test
    void comesUpForAWhileWhenThePlayerShouldSeeIt() {
        HudRetraction hud = hiddenAt(0L);
        long hit = HIDDEN_AFTER;
        hud.peek(hit);
        hud.update(hit, true);
        assertTrue(hud.resting(hit + SHOWN_AFTER));
        hud.update(hit + HudRetraction.PEEK_MILLIS - 1, true);
        assertFalse(hud.hiding());
        hud.update(hit + HudRetraction.PEEK_MILLIS, true);
        assertTrue(hud.hiding());
        assertTrue(hud.gone(0, hit + HudRetraction.PEEK_MILLIS + HIDDEN_AFTER));
    }

    @Test
    void peekingDoesNothingWhileNotWanted() {
        HudRetraction hud = new HudRetraction();
        hud.update(0L, false);
        hud.peek(10L);
        hud.update(20L, false);
        assertTrue(hud.resting(20L));
        hud.update(30L, true);
        assertTrue(hud.hiding(), "an old peek does not keep it up");
    }

    @Test
    void turningBackPartWayStartsFromWhereItIs() {
        HudRetraction hud = new HudRetraction();
        hud.update(0L, true);
        long t = HudRetraction.HIDE_MILLIS / 2;
        int before = hud.offset(0, t);
        hud.update(t, false);
        hud.update(t + HudRetraction.RELEASE_MILLIS, false);
        int at = hud.offset(0, t + HudRetraction.RELEASE_MILLIS);
        assertTrue(at > 0, "still on its way down when released: " + before + " then " + at);
        assertTrue(hud.resting(t + HudRetraction.RELEASE_MILLIS + SHOWN_AFTER));
    }

    private static HudRetraction hiddenAt(long t) {
        HudRetraction hud = new HudRetraction();
        hud.update(t, true);
        return hud;
    }
}
