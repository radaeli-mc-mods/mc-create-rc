package com.radaeli.create_rc.transmitter;

import com.radaeli.create_rc.transmitter.control.ControlLayout;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TransmitterSchematicTest {
    @Test
    void everySlotOfEveryTierHasExactlyOneZone() {
        for (TransmitterTier tier : TransmitterTier.values()) {
            TransmitterSchematic schematic = TransmitterSchematic.of(tier);
            Set<String> zones = new HashSet<>();
            for (TransmitterSchematic.Zone zone : schematic.zones()) {
                assertTrue(zones.add(zone.slotRef()), tier + ": two zones for " + zone.slotRef());
                assertTrue(ControlLayout.of(tier).slot(zone.slotRef()).isPresent(),
                        tier + ": zone " + zone.slotRef() + " is no slot of the layout");
            }
            for (ControlLayout.Slot slot : ControlLayout.of(tier).slots()) {
                assertTrue(zones.contains(slot.ref()), tier + ": no zone for " + slot.ref());
            }
        }
    }

    @Test
    void zonesDoNotOverlapAndEachCentreHitsItsOwnSlot() {
        for (TransmitterTier tier : TransmitterTier.values()) {
            TransmitterSchematic schematic = TransmitterSchematic.of(tier);
            List<TransmitterSchematic.Zone> zones = schematic.zones();
            for (int i = 0; i < zones.size(); i++) {
                TransmitterSchematic.Rect a = zones.get(i).rect();
                for (int j = i + 1; j < zones.size(); j++) {
                    TransmitterSchematic.Rect b = zones.get(j).rect();
                    boolean overlap = a.x1() < b.x2() && b.x1() < a.x2() && a.z1() < b.z2() && b.z1() < a.z2();
                    assertFalse(overlap, tier + ": " + zones.get(i).slotRef() + " overlaps " + zones.get(j).slotRef());
                }
                assertEquals(zones.get(i).slotRef(),
                        schematic.slotAt(a.centerX(), a.centerZ()).orElse(null), tier + ": centre of " + zones.get(i).slotRef());
            }
        }
    }

    @Test
    void aPointJustOutsideAKeyStillHitsItAndFarAwayHitsNothing() {
        TransmitterSchematic t1 = TransmitterSchematic.of(TransmitterTier.BASIC);
        TransmitterSchematic.Rect w = t1.zone("w").orElseThrow().rect();
        assertEquals("w", t1.slotAt(w.centerX(), w.z1() - 0.3F).orElse(null));
        assertTrue(t1.slotAt(-20F, -20F).isEmpty());
    }

    @Test
    void sticksSplitTheirCapIntoDirectionsWithUpAsPlus() {
        TransmitterSchematic t2 = TransmitterSchematic.of(TransmitterTier.INTERMEDIATE);
        TransmitterSchematic.Rect up = t2.zone("left_y+").orElseThrow().rect();
        TransmitterSchematic.Rect down = t2.zone("left_y-").orElseThrow().rect();
        TransmitterSchematic.Rect left = t2.zone("left_x-").orElseThrow().rect();
        TransmitterSchematic.Rect right = t2.zone("left_x+").orElseThrow().rect();
        assertTrue(up.centerZ() < down.centerZ(), "+ is towards the antennas");
        assertTrue(left.centerX() < right.centerX());
        assertTrue(t2.zone("l3").isPresent() && t2.zone("r3").isPresent());
        assertTrue(TransmitterSchematic.of(TransmitterTier.BASIC).zone("l3").isEmpty(), "the T1 stick has no click");
    }

    @Test
    void theChoosingDrawingLiftsOnlyTheSticksAndKeepsEveryControlApart() {
        for (TransmitterTier tier : TransmitterTier.values()) {
            TransmitterSchematic model = TransmitterSchematic.of(tier);
            TransmitterSchematic chooser = TransmitterSchematic.chooser(tier);
            float lift = tier == TransmitterTier.INTERMEDIATE ? 1F : 0F;
            assertEquals(model.zones().size(), chooser.zones().size());
            for (TransmitterSchematic.Zone zone : chooser.zones()) {
                TransmitterSchematic.Rect before = model.zone(zone.slotRef()).orElseThrow().rect();
                float moved = zone.kind() == TransmitterSchematic.Kind.STICK_ZONE ? lift : 0F;
                boolean inLid = zone.kind() == TransmitterSchematic.Kind.KEYPAD_KEY;
                assertEquals(before.z1() - moved + (inLid ? 12F : 0F), zone.rect().z1(), 1e-4, tier + " " + zone.slotRef());
                assertEquals(before.x1() + (inLid ? 19F : 0F), zone.rect().x1(), 1e-4, tier + " " + zone.slotRef());
                assertEquals(zone.slotRef(), chooser.slotAt(zone.rect().centerX(), zone.rect().centerZ()).orElse(null),
                        tier + ": centre of " + zone.slotRef());
            }
        }
        TransmitterSchematic t2 = TransmitterSchematic.chooser(TransmitterTier.INTERMEDIATE);
        float stickBottom = t2.zone("left_y-").orElseThrow().rect().z2();
        float stickTop = t2.zone("left_y+").orElseThrow().rect().z1();
        assertEquals(1F, t2.zone("dpad_up").orElseThrow().rect().z1() - stickBottom, 1e-4, "gap to the pad");
        assertEquals(1F, stickTop - t2.zone("lb").orElseThrow().rect().z2(), 1e-4, "gap to the switches");
    }

    /** Each part and control is the x/z extent of its cube in the Blockbench model. */
    @Test
    void partsAndControlsMatchTheModels() throws IOException {
        check(TransmitterTier.BASIC, "transmitter-t1/basic_controller.bbmodel");
        check(TransmitterTier.INTERMEDIATE, "transmitter-t2/intermediate_controller.bbmodel");
        check(TransmitterTier.ADVANCED, "transmitter-t3/advanced_controller.bbmodel");
    }

    private static void check(TransmitterTier tier, String model) throws IOException {
        Map<String, float[]> cubes = cubes(Path.of("blockbench").resolve(model));
        TransmitterSchematic schematic = TransmitterSchematic.of(tier);
        for (TransmitterSchematic.Part part : schematic.parts()) {
            if (part.kind() == TransmitterSchematic.Kind.ANTENNA && part.name().equals("ant_mast")) {
                // The folded T1 mast is drawn as tip, mast and hinge together.
                float[] tip = cubes.get("ant_tip");
                float[] hinge = cubes.get("ant_hinge");
                assertExtent(tier, part.name(), new float[]{tip[0], 0, tip[2], hinge[3], 0, hinge[5]}, part.rect());
                continue;
            }
            if (part.kind() == TransmitterSchematic.Kind.PAD) {
                // The pad's hub has no cube: it is the cell its four arms surround.
                assertHubBetweenArms(tier.toString(), schematic, part.rect(), "dpad_up", "dpad_left", "dpad_right", "dpad_down");
                continue;
            }
            float[] cube = cubes.get(part.name());
            assertNotNull(cube, tier + ": no cube " + part.name());
            if (part.kind() == TransmitterSchematic.Kind.KEYPAD_PLATE) {
                // The lid, laid flat behind the body: turned about the hinge at z 1.
                assertExtent(tier, part.name(), new float[]{cube[0], 0, 2 - cube[5], cube[3], 0, 2 - cube[2]}, part.rect());
                continue;
            }
            if (part.kind() == TransmitterSchematic.Kind.MAST && tier == TransmitterTier.ADVANCED) {
                // The ends of the open antennas, past the lid: as wide as modelled.
                assertEquals(cube[0], part.rect().x1(), 1e-4, tier + " " + part.name() + " x1");
                assertEquals(cube[3], part.rect().x2(), 1e-4, tier + " " + part.name() + " x2");
                assertTrue(part.rect().z2() <= -11F, tier + " " + part.name() + " is past the lid");
                continue;
            }
            if (part.kind() == TransmitterSchematic.Kind.MAST) {
                // A stowed section shows 1 unit of a section modelled out: same width, inside its length, behind the sleeve.
                assertEquals(cube[0], part.rect().x1(), 1e-4, tier + " " + part.name() + " x1");
                assertEquals(cube[3], part.rect().x2(), 1e-4, tier + " " + part.name() + " x2");
                assertTrue(part.rect().z2() <= 3F && part.rect().height() == 1F, tier + " " + part.name() + " is a unit behind the sleeve");
                continue;
            }
            assertExtent(tier, part.name(), cube, part.rect());
        }
        for (TransmitterSchematic.Zone zone : schematic.zones()) {
            String ref = zone.slotRef();
            String cube = switch (zone.kind()) {
                case TRIGGER -> ref.startsWith("trigger_left") ? "trig_left" : "trig_right";
                case STICK_ZONE, KEYPAD_KEY -> null;
                default -> "btn_" + ref;
            };
            if (cube == null) {
                continue;
            }
            float[] extent = cubes.get(cube);
            assertNotNull(extent, tier + ": no cube " + cube);
            assertExtent(tier, cube, extent, zone.rect());
        }
        // Every keypad key is its cube, turned with the lid.
        for (TransmitterSchematic.Zone zone : schematic.zones()) {
            if (zone.kind() == TransmitterSchematic.Kind.KEYPAD_KEY) {
                float[] key = cubes.get("keypad_key_" + zone.slotRef().replaceAll("\\D", ""));
                assertNotNull(key, tier + ": no cube for " + zone.slotRef());
                assertExtent(tier, zone.slotRef(), new float[]{key[0], 0, 2 - key[5], key[3], 0, 2 - key[2]}, zone.rect());
            }
        }
    }

    private static void assertHubBetweenArms(String what, TransmitterSchematic schematic, TransmitterSchematic.Rect hub,
                                              String up, String left, String right, String down) {
        TransmitterSchematic.Rect u = schematic.zone(up).orElseThrow().rect();
        TransmitterSchematic.Rect l = schematic.zone(left).orElseThrow().rect();
        TransmitterSchematic.Rect r = schematic.zone(right).orElseThrow().rect();
        TransmitterSchematic.Rect d = schematic.zone(down).orElseThrow().rect();
        assertEquals(hub.z1(), u.z2(), 1e-4, what + ": up arm meets the hub");
        assertEquals(hub.z2(), d.z1(), 1e-4, what + ": down arm meets the hub");
        assertEquals(hub.x1(), l.x2(), 1e-4, what + ": left arm meets the hub");
        assertEquals(hub.x2(), r.x1(), 1e-4, what + ": right arm meets the hub");
    }

    @Test
    void thePadsOfTheGamepadsAreCrosses() {
        for (TransmitterTier tier : new TransmitterTier[]{TransmitterTier.INTERMEDIATE, TransmitterTier.ADVANCED}) {
            TransmitterSchematic schematic = TransmitterSchematic.of(tier);
            assertHubBetweenArms(tier.toString(), schematic, hub(schematic), "dpad_up", "dpad_left", "dpad_right", "dpad_down");
        }
        assertHubBetweenArms("tweaked", TransmitterSchematic.TWEAKED, hub(TransmitterSchematic.TWEAKED),
                "button_11", "button_14", "button_12", "button_13");
    }

    private static TransmitterSchematic.Rect hub(TransmitterSchematic schematic) {
        return schematic.parts().stream().filter(p -> p.kind() == TransmitterSchematic.Kind.PAD)
                .findFirst().orElseThrow().rect();
    }

    /** How far a cube may stand off the pixel grid to keep clear of a moving one (the T1's switches and its stick). */
    private static final float NUDGE = 0.051F;

    private static void assertExtent(TransmitterTier tier, String name, float[] cube, TransmitterSchematic.Rect rect) {
        assertEquals(cube[0], rect.x1(), NUDGE, tier + " " + name + " x1");
        assertEquals(cube[2], rect.z1(), 1e-4, tier + " " + name + " z1");
        assertEquals(cube[3], rect.x2(), NUDGE, tier + " " + name + " x2");
        assertEquals(cube[5], rect.z2(), 1e-4, tier + " " + name + " z2");
    }

    private static final Pattern ELEMENT = Pattern.compile(
            "\"name\"\\s*:\\s*\"([^\"]+)\"[^{}]*?\"from\"\\s*:\\s*\\[([^\\]]+)]\\s*,\\s*\"to\"\\s*:\\s*\\[([^\\]]+)]",
            Pattern.DOTALL);

    /** Cube name to {fromX, fromY, fromZ, toX, toY, toZ}, from the model's elements. */
    private static Map<String, float[]> cubes(Path model) throws IOException {
        String json = Files.readString(model);
        int elements = json.indexOf("\"elements\"");
        int outliner = json.indexOf("\"outliner\"");
        String section = json.substring(elements, outliner > elements ? outliner : json.length());
        Map<String, float[]> cubes = new HashMap<>();
        Matcher matcher = ELEMENT.matcher(section);
        while (matcher.find()) {
            String[] from = matcher.group(2).split(",");
            String[] to = matcher.group(3).split(",");
            float[] extent = new float[6];
            for (int i = 0; i < 3; i++) {
                extent[i] = Float.parseFloat(from[i].trim());
                extent[i + 3] = Float.parseFloat(to[i].trim());
            }
            cubes.putIfAbsent(matcher.group(1), extent);
        }
        assertFalse(cubes.isEmpty(), "no cubes read from " + model);
        return cubes;
    }
}
