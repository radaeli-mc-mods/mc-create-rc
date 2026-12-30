package com.radaeli.create_rc.transmitter.control;

import com.radaeli.create_rc.transmitter.TransmitterTier;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ImportMapperTest {
    private static ControlLayout layout(TransmitterTier tier) {
        return ControlLayout.of(tier);
    }

    @Test
    void linkedOnTheT1GoesToTheStickAndTheSwitches() {
        ImportMapper.Result result = ImportMapper.linked(layout(TransmitterTier.BASIC), i -> true);
        assertEquals(6, result.placements().size());
        assertTrue(result.leftOut().isEmpty());
        assertEquals("left_y+", result.placements().get(0).slotRef());
        assertEquals("left_y-", result.placements().get(1).slotRef());
        assertEquals("left_x-", result.placements().get(2).slotRef());
        assertEquals("left_x+", result.placements().get(3).slotRef());
        assertEquals("space", result.placements().get(4).id());
        assertEquals(KeyRef.key(GlfwKeys.LEFT_SHIFT), result.placements().get(5).key());
    }

    @Test
    void linkedOnTheT2GoesToTheLeftStickAndTwoFaceButtons() {
        ImportMapper.Result result = ImportMapper.linked(layout(TransmitterTier.INTERMEDIATE), i -> i == 0 || i == 4);
        assertEquals(2, result.placements().size());
        assertEquals("left_y+", result.placements().get(0).slotRef());
        assertEquals("face_down", result.placements().get(1).id());
        assertEquals(KeyRef.key(GlfwKeys.SPACE), result.placements().get(1).key());
    }

    @Test
    void tweakedPlacesByGamepadPositionAndSendsGuideToM1() {
        ImportMapper.Result result = ImportMapper.tweaked(layout(TransmitterTier.INTERMEDIATE),
                i -> i == GlfwKeys.PAD_GUIDE || i == GlfwKeys.PAD_UP || i == GlfwKeys.PAD_LB);
        assertEquals(3, result.placements().size());
        Set<String> ids = new HashSet<>();
        result.placements().forEach(p -> ids.add(p.id()));
        assertEquals(Set.of("m1", "dpad_up", "lb"), ids);
        assertTrue(result.leftOut().isEmpty());
    }

    @Test
    void tweakedAxisDirectionsFollowTheGlfwSign() {
        // d0 = left X +, d3 = left Y - in GLFW (up): the layouts read up as positive.
        ImportMapper.Result result = ImportMapper.tweaked(layout(TransmitterTier.INTERMEDIATE),
                i -> i == ImportMapper.TWEAKED_BUTTONS || i == ImportMapper.TWEAKED_BUTTONS + 3);
        assertEquals(2, result.placements().size());
        assertEquals("left_x+", result.placements().get(0).slotRef());
        assertEquals("left_y+", result.placements().get(1).slotRef());
    }

    @Test
    void tweakedOnTheT1LeavesOutWhatItHasNoPlaceFor() {
        ImportMapper.Result result = ImportMapper.tweaked(layout(TransmitterTier.BASIC), i -> true);
        assertTrue(result.leftOut().size() > 0);
        assertTrue(result.leftOut().contains(GlfwKeys.PAD_GUIDE));
        assertEquals(ImportMapper.TWEAKED_SOURCES, result.placements().size() + result.leftOut().size());
        assertTrue(result.leftOut().contains(ImportMapper.TWEAKED_BUTTONS + 4), "no right stick on the T1");
    }

    @Test
    void typewriterMatchesTheDefaultKeyFirstThenFillsFreeButtons() {
        ImportMapper.Result result = ImportMapper.typewriter(layout(TransmitterTier.BASIC),
                new int[]{GlfwKeys.F, GlfwKeys.W}, id -> true);
        assertEquals(2, result.placements().size());
        assertEquals("left_y+", result.placements().get(1).slotRef(), "W goes to the stick, which has W");
        assertEquals(KeyRef.key(GlfwKeys.F), result.placements().get(0).key(), "the key is kept");
    }

    @Test
    void typewriterOverflowsToTheKeypadOnTheT3AndIsLeftOutOnTheT1() {
        int[] keys = new int[30];
        for (int i = 0; i < keys.length; i++) {
            keys[i] = 100 + i;
        }
        ImportMapper.Result t3 = ImportMapper.typewriter(layout(TransmitterTier.ADVANCED), keys, id -> true);
        assertTrue(t3.leftOut().isEmpty());
        assertTrue(t3.placements().stream().anyMatch(p -> p.id().startsWith(ControlLayout.KEYPAD_PREFIX)));
        ImportMapper.Result t1 = ImportMapper.typewriter(layout(TransmitterTier.BASIC), keys, id -> true);
        assertEquals(8, t1.placements().size());
        assertEquals(22, t1.leftOut().size());
    }

    @Test
    void typewriterSkipsButtonsThatAlreadyHaveAPair() {
        ImportMapper.Result result = ImportMapper.typewriter(layout(TransmitterTier.BASIC),
                new int[]{200}, id -> !id.equals("w"));
        assertEquals("a", result.placements().get(0).id());
        assertEquals(List.of(), result.leftOut());
    }

    @Test
    void aWholeTweakedControllerFitsTheT2AndTheT3() {
        for (TransmitterTier tier : new TransmitterTier[]{TransmitterTier.INTERMEDIATE, TransmitterTier.ADVANCED}) {
            ImportMapper.Result result = ImportMapper.tweaked(layout(tier), i -> true);
            assertTrue(result.leftOut().isEmpty(), tier + " left out " + result.leftOut());
            assertEquals(ImportMapper.TWEAKED_SOURCES, result.placements().size());
            Set<String> slots = new HashSet<>();
            result.placements().forEach(p -> assertTrue(slots.add(p.slotRef()), tier + " put two on " + p.slotRef()));
        }
    }

    @Test
    void aWholeTweakedControllerIntoTheT1ListsWhatDidNotFit() {
        ImportMapper.Result result = ImportMapper.tweaked(layout(TransmitterTier.BASIC), i -> true);
        // The T1 has the d-pad, A, B, both shoulders and the left stick (two directions each way: 4 of 10).
        assertEquals(8 + 4, result.placements().size());
        assertEquals(ImportMapper.TWEAKED_SOURCES - 12, result.leftOut().size());
        assertTrue(result.leftOut().contains(GlfwKeys.PAD_START));
        assertTrue(result.leftOut().contains(ImportMapper.TWEAKED_SOURCES - 1), "the right trigger has no place");
    }

    @Test
    void aTypewriterWithSixtyTwoKeysFillsTheT3BodyThenTheKeypad() {
        int[] keys = new int[ControlLayout.of(TransmitterTier.ADVANCED).buttonCount()];
        for (int i = 0; i < keys.length; i++) {
            keys[i] = 1000 + i;
        }
        assertEquals(62, keys.length);
        ImportMapper.Result result = ImportMapper.typewriter(layout(TransmitterTier.ADVANCED), keys, id -> true);
        assertTrue(result.leftOut().isEmpty());
        assertEquals(62, result.placements().size());
        Set<String> ids = new HashSet<>();
        result.placements().forEach(p -> assertTrue(ids.add(p.id()), "a button took two keys: " + p.id()));
        long keypad = result.placements().stream().filter(p -> p.id().startsWith(ControlLayout.KEYPAD_PREFIX)).count();
        assertEquals(40, keypad);
        // The first twenty-two entries take the body, in layout order, before any keypad key is used.
        for (int i = 0; i < 22; i++) {
            assertTrue(!result.placements().get(i).id().startsWith(ControlLayout.KEYPAD_PREFIX), "entry " + i);
        }
    }

    @Test
    void aTypewriterKeyOnABodyButtonsOwnKeyGoesThereFirst() {
        int[] keys = new int[62];
        for (int i = 0; i < keys.length; i++) {
            keys[i] = 1000 + i;
        }
        keys[50] = GlfwKeys.BACKSPACE;
        ImportMapper.Result result = ImportMapper.typewriter(layout(TransmitterTier.ADVANCED), keys, id -> true);
        assertEquals("select", result.placements().get(50).id());
        assertTrue(result.leftOut().isEmpty());
    }

    @Test
    void aTypewriterWithMoreKeysThanTheT3HasReportsTheRest() {
        int[] keys = new int[65];
        for (int i = 0; i < keys.length; i++) {
            keys[i] = 1000 + i;
        }
        ImportMapper.Result result = ImportMapper.typewriter(layout(TransmitterTier.ADVANCED), keys, id -> true);
        assertEquals(62, result.placements().size());
        assertEquals(List.of(62, 63, 64), result.leftOut());
    }
}
