package com.radaeli.create_rc.fpv.goggles;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class GogglesSlotsTest {
    @Test
    void dedicatedSlotBeatsHeadSlot() {
        int dedicated = GogglesSlots.rank(GogglesSlots.DEDICATED);
        int head = GogglesSlots.rank(GogglesSlots.HEAD);
        assertTrue(GogglesSlots.beats(dedicated, 3, head, 0));
        assertFalse(GogglesSlots.beats(head, 0, dedicated, 3));
    }

    @Test
    void sameSlotTypeIsDecidedByIndex() {
        int head = GogglesSlots.rank(GogglesSlots.HEAD);
        assertTrue(GogglesSlots.beats(head, 0, head, 1));
        assertFalse(GogglesSlots.beats(head, 1, head, 0));
        assertFalse(GogglesSlots.beats(head, 1, head, 1));
    }

    @Test
    void otherSlotsNeverCount() {
        for (String slot : new String[] {"curio", "charm", "necklace", "back", "body", "", "HEAD"}) {
            assertEquals(GogglesSlots.NOT_ACCEPTED, GogglesSlots.rank(slot), slot);
        }
    }
}
