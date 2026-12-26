package com.radaeli.create_rc.rcu;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RcuScreenLayoutTest {
    @Test
    void thereIsRoomForEveryUpgrade() {
        assertEquals(UpgradeType.values().length, RcuScreenLayout.UPGRADES);
    }

    @Test
    void nothingOverlapsAndAllIsInsideThePanel() {
        List<RcuScreenLayout.Area> areas = RcuScreenLayout.areas();
        for (int i = 0; i < areas.size(); i++) {
            RcuScreenLayout.Area a = areas.get(i);
            assertTrue(a.x() >= 1 && a.y() >= 1 && a.x() + a.width() <= RcuScreenLayout.WIDTH - 1
                    && a.y() + a.height() <= RcuScreenLayout.HEIGHT - 1, a + " leaves the panel");
            for (RcuScreenLayout.Area b : areas.subList(i + 1, areas.size())) {
                assertTrue(a.x() + a.width() <= b.x() || b.x() + b.width() <= a.x()
                        || a.y() + a.height() <= b.y() || b.y() + b.height() <= a.y(), a + " overlaps " + b);
            }
        }
    }

    @Test
    void thePanelAndThePlayersFitTheSmallestWindow() {
        assertTrue(RcuScreenLayout.HEIGHT <= 240);
        for (int width : new int[]{320, 427, 480, 960}) {
            int alone = RcuScreenLayout.left(width, false);
            assertTrue(alone >= 0 && alone + RcuScreenLayout.WIDTH <= width, "alone at " + width);
            int shared = RcuScreenLayout.left(width, true);
            assertTrue(shared - RcuScreenLayout.PLATE_GAP - RcuScreenLayout.PLATE_WIDTH >= 0
                    && shared + RcuScreenLayout.WIDTH <= width, "with the players at " + width);
        }
    }
}
