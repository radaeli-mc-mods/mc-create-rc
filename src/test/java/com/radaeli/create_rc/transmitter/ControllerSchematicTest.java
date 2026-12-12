package com.radaeli.create_rc.transmitter;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The flat drawings of the Linked and Tweaked controllers the FPV HUD shows (A4.3). */
class ControllerSchematicTest {

    @Test
    void linkedControllerHasItsSixKeys() {
        assertZones(TransmitterSchematic.LINKED, List.of("up", "down", "left", "right", "jump", "sneak"));
        assertNull(TransmitterSchematic.LINKED.tier());
    }

    @Test
    void tweakedControllerHasEveryGamepadButtonAndAxisDirection() {
        List<String> expected = Stream.concat(
                IntStream.range(0, 15).mapToObj(i -> "button_" + i),
                IntStream.range(0, 10).mapToObj(i -> "axis_" + i)).toList();
        assertZones(TransmitterSchematic.TWEAKED, expected);
    }

    @Test
    void tweakedSticksPushUpOnTheirNegativeY() {
        TransmitterSchematic.Rect up = TransmitterSchematic.TWEAKED.zone("axis_3").orElseThrow().rect();
        TransmitterSchematic.Rect down = TransmitterSchematic.TWEAKED.zone("axis_2").orElseThrow().rect();
        assertTrue(up.z1() < down.z1(), "left stick: -y is drawn above +y");
        TransmitterSchematic.Rect right = TransmitterSchematic.TWEAKED.zone("axis_0").orElseThrow().rect();
        TransmitterSchematic.Rect left = TransmitterSchematic.TWEAKED.zone("axis_1").orElseThrow().rect();
        assertTrue(right.x1() > left.x1(), "left stick: +x is drawn to the right");
    }

    private static void assertZones(TransmitterSchematic schematic, List<String> expected) {
        List<TransmitterSchematic.Zone> zones = schematic.zones();
        Set<String> refs = new HashSet<>();
        for (TransmitterSchematic.Zone zone : zones) {
            assertTrue(refs.add(zone.slotRef()), "zone twice: " + zone.slotRef());
        }
        assertEquals(Set.copyOf(expected), refs);
        for (int i = 0; i < zones.size(); i++) {
            for (int j = i + 1; j < zones.size(); j++) {
                TransmitterSchematic.Rect a = zones.get(i).rect();
                TransmitterSchematic.Rect b = zones.get(j).rect();
                boolean overlap = a.x1() < b.x2() && b.x1() < a.x2() && a.z1() < b.z2() && b.z1() < a.z2();
                assertFalse(overlap, zones.get(i).slotRef() + " overlaps " + zones.get(j).slotRef());
            }
        }
    }
}
