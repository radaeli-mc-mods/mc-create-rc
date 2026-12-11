package com.radaeli.create_rc.transmitter.control;

import com.radaeli.create_rc.transmitter.TransmitterTier;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ControlLayoutTest {
    @Test
    void everyTierHasStableConsecutiveIndices() {
        for (TransmitterTier tier : TransmitterTier.values()) {
            ControlLayout layout = ControlLayout.of(tier);
            for (int i = 0; i < layout.buttons().size(); i++) {
                assertEquals(i, layout.buttons().get(i).index(), tier + " button " + i);
            }
            for (int i = 0; i < layout.axes().size(); i++) {
                assertEquals(i, layout.axes().get(i).index(), tier + " axis " + i);
            }
            assertTrue(layout.buttonCount() <= ControlSignals.MAX_BUTTONS, "the mask has room");
        }
    }

    @Test
    void theCountsOfEachTier() {
        assertEquals(8, ControlLayout.of(TransmitterTier.BASIC).buttonCount());
        assertEquals(2, ControlLayout.of(TransmitterTier.BASIC).axisCount());
        assertEquals(16, ControlLayout.of(TransmitterTier.INTERMEDIATE).buttonCount());
        assertEquals(6, ControlLayout.of(TransmitterTier.INTERMEDIATE).axisCount());
        ControlLayout t3 = ControlLayout.of(TransmitterTier.ADVANCED);
        assertEquals(16 + 6 + ControlLayout.KEYPAD_KEYS, t3.buttonCount());
        assertEquals(22, t3.bodyButtonCount());
    }

    @Test
    void defaultKeysAreUniqueInsideATier() {
        for (TransmitterTier tier : TransmitterTier.values()) {
            ControlLayout layout = ControlLayout.of(tier);
            Set<KeyRef> seen = new HashSet<>();
            for (ControlLayout.Button button : layout.buttons()) {
                if (!button.defaultKey().isNone()) {
                    assertTrue(seen.add(button.defaultKey()), tier + " repeats the key of " + button.id());
                }
            }
            for (ControlLayout.Axis axis : layout.axes()) {
                for (KeyRef key : new KeyRef[]{axis.defaultNegative(), axis.defaultPositive()}) {
                    if (!key.isNone()) {
                        assertTrue(seen.add(key), tier + " repeats the key of " + axis.id());
                    }
                }
            }
        }
    }

    @Test
    void slotsAreNamedByTheirReference() {
        ControlLayout t2 = ControlLayout.of(TransmitterTier.INTERMEDIATE);
        assertTrue(t2.slot("m1").isPresent());
        assertEquals(ControlLayout.SlotKind.AXIS_POSITIVE, t2.slot("left_x+").orElseThrow().kind());
        assertEquals("left_x-", t2.slot("left_x-").orElseThrow().ref());
        assertTrue(t2.slot("trigger_left-").isEmpty(), "a trigger has no negative side");
        assertTrue(t2.slot("key_1").isEmpty(), "the keypad is the T3's");
        assertTrue(ControlLayout.of(TransmitterTier.ADVANCED).slot("key_40").isPresent());
    }

    @Test
    void theT1BecomesTheT2InTheSameRelativePlace() {
        Map<String, String> map = ControlLayout.upgradeMap(TransmitterTier.BASIC, TransmitterTier.INTERMEDIATE);
        assertEquals("face_up", map.get("w"));
        assertEquals("face_left", map.get("a"));
        assertEquals("face_down", map.get("s"));
        assertEquals("face_right", map.get("d"));
        assertEquals("m1", map.get("q"));
        assertEquals("lb", map.get("shift"));
        assertEquals("rb", map.get("space"));
        assertEquals("m2", map.get("e"));
        assertEquals(8, map.size());
    }

    @Test
    void theT2KeepsItsIdsOnTheT3AndNothingGoesDown() {
        for (ControlLayout.Button button : ControlLayout.of(TransmitterTier.INTERMEDIATE).buttons()) {
            assertEquals(button.id(), ControlLayout.upgradedButton(TransmitterTier.INTERMEDIATE,
                    TransmitterTier.ADVANCED, button.id()));
        }
        assertEquals("left_x", ControlLayout.upgradedAxis(TransmitterTier.BASIC, TransmitterTier.ADVANCED, "left_x"));
        assertNull(ControlLayout.upgradedButton(TransmitterTier.ADVANCED, TransmitterTier.BASIC, "w"));
        assertEquals("face_up", ControlLayout.upgradedButton(TransmitterTier.BASIC, TransmitterTier.ADVANCED, "w"));
    }

    @Test
    void aCarriedKeyTakesTheDefaultOutOfTheWay() {
        KeyRef w = KeyRef.key(GlfwKeys.W);
        assertEquals(KeyRef.NONE, ControlLayout.dropConflicting(w, Set.of(w)));
        assertEquals(w, ControlLayout.dropConflicting(w, Set.of(KeyRef.key(GlfwKeys.A))));
        assertEquals(KeyRef.NONE, ControlLayout.dropConflicting(KeyRef.NONE, Set.of(w)));
    }

    @Test
    void everyT1ButtonLandsOnADistinctPartOfTheT2AndTheT3() {
        for (TransmitterTier to : new TransmitterTier[]{TransmitterTier.INTERMEDIATE, TransmitterTier.ADVANCED}) {
            Map<String, String> map = ControlLayout.upgradeMap(TransmitterTier.BASIC, to);
            ControlLayout target = ControlLayout.of(to);
            assertEquals(ControlLayout.of(TransmitterTier.BASIC).buttonCount(), map.size(), "none is lost on " + to);
            assertEquals(map.size(), new HashSet<>(map.values()).size(), "two commands met on one button of " + to);
            for (String id : map.values()) {
                assertTrue(target.button(id) != null, id + " is not a button of " + to);
            }
        }
        for (ControlLayout.Axis axis : ControlLayout.of(TransmitterTier.BASIC).axes()) {
            assertEquals(axis.id(), ControlLayout.upgradedAxis(TransmitterTier.BASIC, TransmitterTier.INTERMEDIATE, axis.id()));
        }
    }

    @Test
    void theT2ToT3MapIsTheIdentityOnAllSixteenButtonsAndSixAxes() {
        Map<String, String> map = ControlLayout.upgradeMap(TransmitterTier.INTERMEDIATE, TransmitterTier.ADVANCED);
        assertEquals(16, map.size());
        map.forEach((from, to) -> assertEquals(from, to));
        for (ControlLayout.Axis axis : ControlLayout.of(TransmitterTier.INTERMEDIATE).axes()) {
            assertEquals(axis.id(), ControlLayout.upgradedAxis(TransmitterTier.INTERMEDIATE, TransmitterTier.ADVANCED, axis.id()));
        }
    }

    @Test
    void goingToTheT3ThroughTheT2GivesTheSamePlaceAsGoingDirectly() {
        for (ControlLayout.Button button : ControlLayout.of(TransmitterTier.BASIC).buttons()) {
            String viaT2 = ControlLayout.upgradedButton(TransmitterTier.INTERMEDIATE, TransmitterTier.ADVANCED,
                    ControlLayout.upgradedButton(TransmitterTier.BASIC, TransmitterTier.INTERMEDIATE, button.id()));
            assertEquals(viaT2, ControlLayout.upgradedButton(TransmitterTier.BASIC, TransmitterTier.ADVANCED, button.id()));
        }
    }

    @Test
    void theNewDefaultsOfTheCarriedSlotsDoNotClashWithEachOther() {
        // What a T1 that kept every default key becomes on the T2: each carried slot takes the new slot's default.
        ControlLayout t2 = ControlLayout.of(TransmitterTier.INTERMEDIATE);
        Set<KeyRef> keys = new HashSet<>();
        for (String id : ControlLayout.upgradeMap(TransmitterTier.BASIC, TransmitterTier.INTERMEDIATE).values()) {
            KeyRef key = t2.button(id).defaultKey();
            assertTrue(key.isNone() || keys.add(key), "the default of " + id + " repeats");
        }
        // A key the player chose on the T1 is kept, and the new default that would clash with it is given up.
        KeyRef chosen = t2.button("face_up").defaultKey();
        assertEquals(KeyRef.NONE, ControlLayout.dropConflicting(t2.button("face_up").defaultKey(), Set.of(chosen)));
    }
}
