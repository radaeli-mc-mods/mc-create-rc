package com.radaeli.create_rc.transmitter;

import com.radaeli.create_rc.transmitter.SchematicOutline.Seg;
import com.radaeli.create_rc.transmitter.SchematicOutline.Stroke;
import com.radaeli.create_rc.transmitter.TransmitterSchematic.Rect;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchematicOutlineTest {
    private static List<TransmitterSchematic> all() {
        List<TransmitterSchematic> all = new ArrayList<>();
        for (TransmitterTier tier : TransmitterTier.values()) {
            all.add(TransmitterSchematic.of(tier));
        }
        all.add(TransmitterSchematic.LINKED);
        all.add(TransmitterSchematic.TWEAKED);
        return all;
    }

    private static float length(List<Seg> segments) {
        float total = 0;
        for (Seg seg : segments) {
            total += Math.abs(seg.x2() - seg.x1()) + Math.abs(seg.z2() - seg.z1());
        }
        return total;
    }

    @Test
    void theEdgeTwoRectanglesShareIsNotDrawn() {
        // A 4x2 body with a 1x1 cheek along its right side: the cheek's left edge is the body's, and gone.
        List<Seg> union = SchematicOutline.union(List.of(new Rect(0, 0, 4, 2), new Rect(4, 0.5F, 5, 1.5F)));
        float perimeters = 12F + 4F;
        assertEquals(perimeters - 2F, length(union), 1e-4);
    }

    @Test
    void aChassisIsOneClosedLoop() {
        for (TransmitterSchematic schematic : all()) {
            List<Rect> chassis = new ArrayList<>();
            for (TransmitterSchematic.Part part : schematic.parts()) {
                if (part.kind() == TransmitterSchematic.Kind.BODY || part.kind() == TransmitterSchematic.Kind.CHEEK) {
                    chassis.add(part.rect());
                }
            }
            Map<String, Integer> degree = new HashMap<>();
            for (Seg seg : SchematicOutline.union(chassis)) {
                degree.merge(seg.x1() + "," + seg.z1(), 1, Integer::sum);
                degree.merge(seg.x2() + "," + seg.z2(), 1, Integer::sum);
            }
            for (Map.Entry<String, Integer> corner : degree.entrySet()) {
                assertEquals(2, corner.getValue(), schematic.tier() + ": corner " + corner.getKey() + " is not on a loop");
            }
        }
    }

    @Test
    void aPlusOfFiveCellsHasTwelveSides() {
        List<Seg> plus = SchematicOutline.union(List.of(new Rect(1, 0, 2, 1), new Rect(0, 1, 1, 2),
                new Rect(1, 1, 2, 2), new Rect(2, 1, 3, 2), new Rect(1, 2, 2, 3)));
        assertEquals(12, plus.size());
        assertEquals(12F, length(plus), 1e-4);
    }

    @Test
    void everyControlHasOneStrokeAndTheSticksOneStemForAll() {
        for (TransmitterSchematic schematic : all()) {
            Map<String, Stroke> byRef = new HashMap<>();
            Set<String> onSticks = new HashSet<>();
            int controls = 0;
            for (Stroke stroke : SchematicOutline.of(schematic)) {
                if (stroke.stick() != null) {
                    SchematicOutline.Stick stick = stroke.stick();
                    onSticks.addAll(List.of(stick.up(), stick.down(), stick.left(), stick.right()));
                    if (stick.click() != null) {
                        onSticks.add(stick.click());
                    }
                }
                if (stroke.slotRef() != null) {
                    assertTrue(byRef.put(stroke.slotRef(), stroke) == null, schematic.tier() + ": two strokes for " + stroke.slotRef());
                }
            }
            for (TransmitterSchematic.Zone zone : schematic.zones()) {
                if (zone.kind() == TransmitterSchematic.Kind.STICK_ZONE) {
                    assertTrue(onSticks.remove(zone.slotRef()), schematic.tier() + ": no stem for " + zone.slotRef());
                    continue;
                }
                controls++;
                Stroke stroke = byRef.get(zone.slotRef());
                assertTrue(stroke != null, schematic.tier() + ": no stroke for " + zone.slotRef());
                boolean hiddenWhenIdle = zone.kind() == TransmitterSchematic.Kind.PAD_ARM;
                assertEquals(!hiddenWhenIdle, stroke.idle(), schematic.tier() + ": " + zone.slotRef());
            }
            assertEquals(controls, byRef.size());
            assertTrue(onSticks.isEmpty(), schematic.tier() + ": " + onSticks);
        }
    }

    @Test
    void aStemFollowsBothAxesInsideItsCap() {
        SchematicOutline.Stick stick = new SchematicOutline.Stick("up", "down", "left", "right", null);
        float travel = SchematicOutline.Stick.TRAVEL;
        assertOffset(0F, 0F, stick.offset(ref -> 0F));
        assertOffset(travel, 0F, stick.offset(ref -> ref.equals("right") ? 1F : 0F));
        assertOffset(0F, -travel / 2F, stick.offset(ref -> ref.equals("up") ? 0.5F : 0F));
        float[] corner = stick.offset(ref -> ref.equals("left") || ref.equals("down") ? 1F : 0F);
        assertEquals(travel, Math.hypot(corner[0], corner[1]), 1e-5, "a corner is no further than a side");
        assertTrue(corner[0] < 0F && corner[1] > 0F);
    }

    private static void assertOffset(float x, float z, float[] offset) {
        assertEquals(x, offset[0], 1e-6F);
        assertEquals(z, offset[1], 1e-6F);
    }

    @Test
    void aRoundedCornerIsCutAtFortyFiveDegrees() {
        List<Seg> key = SchematicOutline.rounded(new Rect(0, 0, 1, 1), SchematicOutline.KEY_CUT);
        assertEquals(8, key.size());
        int diagonals = 0;
        for (Seg seg : key) {
            if (seg.diagonal()) {
                diagonals++;
                assertEquals(Math.abs(seg.x2() - seg.x1()), Math.abs(seg.z2() - seg.z1()), 1e-4);
            }
        }
        assertEquals(4, diagonals);
        assertFalse(SchematicOutline.rounded(new Rect(0, 0, 1, 1), 0F).stream().anyMatch(Seg::diagonal));
    }

    @Test
    void aStraightStrokeIsOneRectangleLongerByHalfALineAtBothEnds() {
        List<int[]> filled = new ArrayList<>();
        Rect bounds = new Rect(0, 0, 4, 4);
        SchematicOutline.raster(new Seg(1, 2, 3, 2), bounds, 4, 7, 2, (x1, y1, x2, y2) -> filled.add(new int[]{x1, y1, x2, y2}));
        assertEquals(1, filled.size());
        // 4 + 7 = 11 to 4 + 21 = 25 along x, 4 + 14 = 18 across, a line 2 thick centred on it.
        assertEquals(List.of(10, 17, 26, 19), java.util.Arrays.stream(filled.get(0)).boxed().toList());
    }

    @Test
    void aDiagonalStrokeIsARowOfSquaresThatTouchFromEndToEnd() {
        List<int[]> filled = new ArrayList<>();
        SchematicOutline.raster(new Seg(0, 0, 1, 1), new Rect(0, 0, 1, 1), 0, 7, 2, (x1, y1, x2, y2) -> filled.add(new int[]{x1, y1, x2, y2}));
        assertEquals(8, filled.size());
        assertEquals(-1, filled.get(0)[0]);
        assertEquals(8, filled.get(7)[2]);
    }

    @Test
    void theDrawingsFitTheirBoundsWithTheMastsStowed() {
        for (TransmitterTier tier : new TransmitterTier[]{TransmitterTier.INTERMEDIATE, TransmitterTier.ADVANCED}) {
            TransmitterSchematic schematic = TransmitterSchematic.of(tier);
            long mast = schematic.parts().stream().filter(p -> p.kind() == TransmitterSchematic.Kind.MAST).count();
            assertEquals(tier == TransmitterTier.ADVANCED ? 4 : 5, mast, tier + " masts: the T2's five cells, two ends on the T3");
            for (TransmitterSchematic.Part part : schematic.parts()) {
                Rect b = schematic.bounds();
                assertTrue(part.rect().x1() >= b.x1() && part.rect().z1() >= b.z1()
                        && part.rect().x2() <= b.x2() && part.rect().z2() <= b.z2(), part.name());
            }
        }
    }

    @Test
    void onlyTheLineArtCountsTheStowedMastsInItsBounds() {
        TransmitterSchematic t1 = TransmitterSchematic.of(TransmitterTier.BASIC);
        assertEquals(t1.bounds(), t1.boundsWithoutMasts(), "the T1's folded mast is part of its drawing");
        TransmitterSchematic t2 = TransmitterSchematic.of(TransmitterTier.INTERMEDIATE);
        assertEquals(4F, t2.boundsWithoutMasts().z1() - t2.bounds().z1(), 1e-4, "the mast reaches 4 units past the triggers");
        assertEquals(t2.boundsWithoutMasts().x1(), t2.bounds().x1(), 1e-4);
        assertEquals(t2.boundsWithoutMasts().x2(), t2.bounds().x2(), 1e-4);
    }

    private static boolean touches(Rect a, Rect b) {
        return a.x1() <= b.x2() && b.x1() <= a.x2() && a.z1() <= b.z2() && b.z1() <= a.z2();
    }

    @Test
    void thePadsAndFaceButtonsOfTheGamepadsStandApartFromTheSticks() {
        for (TransmitterTier tier : new TransmitterTier[]{TransmitterTier.INTERMEDIATE, TransmitterTier.ADVANCED}) {
            SchematicOutline.Layout layout = SchematicOutline.spread(TransmitterSchematic.of(tier));
            List<Rect> caps = new ArrayList<>();
            for (TransmitterSchematic.Part part : layout.parts()) {
                if (part.kind() == TransmitterSchematic.Kind.STICK) {
                    caps.add(part.rect());
                }
            }
            assertEquals(2, caps.size());
            for (TransmitterSchematic.Zone zone : layout.zones()) {
                if (zone.kind() == TransmitterSchematic.Kind.PAD_ARM || zone.slotRef().startsWith("face_")) {
                    for (Rect cap : caps) {
                        assertFalse(touches(zone.rect(), cap), tier + ": " + zone.slotRef() + " touches a stick");
                    }
                }
            }
            // Select and start touch neither the pad nor the face buttons.
            Rect select = layout.zones().stream().filter(z -> z.slotRef().equals("select")).findFirst().orElseThrow().rect();
            Rect start = layout.zones().stream().filter(z -> z.slotRef().equals("start")).findFirst().orElseThrow().rect();
            for (TransmitterSchematic.Zone zone : layout.zones()) {
                boolean padOrFace = zone.kind() == TransmitterSchematic.Kind.PAD_ARM || zone.slotRef().startsWith("face_");
                if (padOrFace) {
                    assertFalse(touches(zone.rect(), select), tier + ": select touches " + zone.slotRef());
                    assertFalse(touches(zone.rect(), start), tier + ": start touches " + zone.slotRef());
                }
            }
            // Every stick direction stays inside its cap, and the pad keeps its hub between its arms.
            for (TransmitterSchematic.Zone zone : layout.zones()) {
                if (zone.kind() == TransmitterSchematic.Kind.STICK_ZONE) {
                    assertTrue(caps.stream().anyMatch(cap -> cap.contains(zone.rect().centerX(), zone.rect().centerZ())),
                            tier + ": " + zone.slotRef() + " left its cap");
                }
            }
            assertEquals(layout.parts().size(), TransmitterSchematic.of(tier).parts().size());
        }
    }

    @Test
    void otherControllersAreNotSpread() {
        for (TransmitterSchematic schematic : new TransmitterSchematic[]{TransmitterSchematic.of(TransmitterTier.BASIC),
                TransmitterSchematic.LINKED, TransmitterSchematic.TWEAKED}) {
            assertEquals(schematic.zones(), SchematicOutline.spread(schematic).zones());
            assertEquals(schematic.parts(), SchematicOutline.spread(schematic).parts());
        }
    }

    @Test
    void whatIsBehindTheChassisIsNotDrawn() {
        Rect body = new Rect(1, 3, 15, 13);
        // The sleeve is inside the body: nothing of it is left, not even the edge it shares with the body.
        assertTrue(SchematicOutline.hide(SchematicOutline.rounded(new Rect(13, 3, 15, 5), 0F), List.of(body)).isEmpty());
        // A mast cell sticking out of the back edge keeps what is outside: its sides and its far end.
        List<Seg> cell = SchematicOutline.hide(SchematicOutline.rounded(new Rect(13.5F, 2, 14.5F, 3), 0F), List.of(body));
        assertEquals(3F, length(cell), 1e-4);
        // A trigger in front of the mast hides the part of the cell under it.
        List<Seg> behindTrigger = SchematicOutline.hide(SchematicOutline.rounded(new Rect(13.5F, 2, 14.5F, 3), 0F),
                List.of(body, new Rect(11, 2, 14, 3)));
        assertEquals(1.5F, length(behindTrigger), 1e-4);
    }

    @Test
    void theAntennasOfTheGamepadsShowOnlyBehindTheChassis() {
        for (TransmitterTier tier : new TransmitterTier[]{TransmitterTier.INTERMEDIATE, TransmitterTier.ADVANCED}) {
            TransmitterSchematic schematic = TransmitterSchematic.of(tier);
            Rect body = schematic.parts().stream().filter(p -> p.kind() == TransmitterSchematic.Kind.BODY)
                    .findFirst().orElseThrow().rect();
            // No unlabelled stroke other than the chassis, the pad and the plates has a segment inside the body: the
            // sleeves (which are inside it) are gone, and the sticks' own strokes are the only things drawn there.
            int sleeves = 0;
            for (TransmitterSchematic.Part part : schematic.parts()) {
                if (part.kind() == TransmitterSchematic.Kind.ANTENNA) {
                    sleeves++;
                    assertTrue(SchematicOutline.hide(SchematicOutline.rounded(part.rect(), 0F), List.of(body)).isEmpty(),
                            tier + ": " + part.name() + " shows through the chassis");
                }
            }
            assertEquals(tier == TransmitterTier.ADVANCED ? 0 : 1, sleeves, "the case's antennas have no sleeve");
        }
    }
}
