package com.radaeli.create_rc.fpv.gps;

import com.radaeli.create_rc.rcu.UpgradeImpact;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GpsTrackTest {
    private static final GpsFix HERE = new GpsFix(10, 70, -20, true);
    private static final GpsFix THERE = new GpsFix(40, 80, -20, true);

    @Test
    void thereIsNothingToShowWithoutTheModule() {
        GpsTrack track = new GpsTrack();
        assertNull(track.view());
        track.update(GpsReport.NONE);
        assertNull(track.view());
    }

    @Test
    void beforeTheFirstPositionThereIsNoFix() {
        GpsTrack track = new GpsTrack();
        track.update(GpsReport.NO_FIX);
        assertNull(track.view().fix());
        assertFalse(track.view().current());
    }

    @Test
    void withoutSignalTheLastPositionAndHeadingStay() {
        GpsTrack track = new GpsTrack();
        track.update(new GpsReport(true, HERE));
        track.heading(-90);
        track.update(GpsReport.NO_FIX);
        assertEquals(new GpsTrack.View(HERE, false, 270), track.view());
        track.update(new GpsReport(true, THERE));
        assertTrue(track.view().current());
        assertEquals(THERE, track.view().fix());
    }

    @Test
    void takingTheModuleOutForgetsThePosition() {
        GpsTrack track = new GpsTrack();
        track.update(new GpsReport(true, HERE));
        track.update(GpsReport.NONE);
        assertNull(track.view());
        track.update(GpsReport.NO_FIX);
        assertNull(track.view().fix());
    }

    @Test
    void aPositionNeedsTheModule() {
        assertThrows(IllegalArgumentException.class, () -> new GpsReport(false, HERE));
    }

    @Test
    void theHomeSaysWhatTheModuleAddsOrThatThereIsNone() {
        assertEquals("upgrade.create_rc.gps.fpv", GpsImpact.describe(true).get(0).valueKey());
        assertEquals(2, GpsImpact.describe(true).size());
        UpgradeImpact.Line empty = GpsImpact.describe(false).get(0);
        assertEquals("upgrade.create_rc.gps.none", empty.valueKey());
        assertEquals(UpgradeImpact.Emphasis.MUTED, empty.emphasis());
    }
}
