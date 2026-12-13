package com.radaeli.create_rc.fpv.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The pure rules of the editable FPV HUD: defaults, anchors, the screen clamp, scale steps and dragging. */
class HudLayoutTest {
    private static final int LINE = 11;
    private final HudLayout layout = new HudLayout();

    /** The sizes the client measures, next to where the fixed HUD drew each one before it became editable. */
    @Test
    void defaultsReproduceTheFixedHud() {
        for (int[] screen : new int[][]{{427, 240}, {854, 480}, {961, 541}, {1920, 1080}}) {
            int w = screen[0];
            int h = screen[1];
            // Top left and top right blocks: a 4x2 scrim around text starting 10 pixels in.
            assertBox(6, 8, layout.resolve(HudElement.CAMERA_STATUS, 90, 3 * LINE + 2, w, h));
            assertBox(w - 10 - 70 - 4, 8, layout.resolve(HudElement.LINK, 70 + 8, 3 * LINE + 2, w, h));
            // Centred texts, at both parities of the text's width.
            for (int text : new int[]{100, 101}) {
                assertBox((w - text) / 2 - 4, 34, layout.resolve(HudElement.SIGNAL_WARNING, text + 8, 13, w, h));
                assertBox((w - text) / 2, h - 80, layout.resolve(HudElement.CAMERA_HINT, text, 9, w, h));
            }
            // The mode's box is padded to the screen's parity by the client, so its text stays centred.
            int box = 80 + ((w - 80) & 1);
            assertBox((w - box) / 2, 10, layout.resolve(HudElement.MODE, box, LINE + 9, w, h));
            for (int text : new int[]{17, 18}) {
                assertEquals((w - text) / 2,
                        layout.resolve(HudElement.MODE, box, LINE + 9, w, h).x() + Math.floorDiv(box - text, 2));
            }
            // Speed flush in the corner, with the text one pixel under the top of its box.
            assertBox(0, h - 9 - 1, layout.resolve(HudElement.SPEED, 50, 10, w, h));
            // Altitude: its text at (w - 10 - its width, h - 40).
            assertBox(w - 10 - 40 - 4, h - 40 - 2, layout.resolve(HudElement.ALTITUDE, 48, 13, w, h));
            // The controller: at x 1, its bottom 3 pixels above the speed's text.
            // The GPS stacks above the altitude, the wide ones clear of the line of the camera keys.
            assertBox(w - 6 - 70, h - 46 - 13, layout.resolve(HudElement.GPS_DISTANCE, 70, 13, w, h));
            assertBox(w - 6 - 110, h - 84 - 13, layout.resolve(HudElement.GPS_COORDINATES, 110, 13, w, h));
            assertBox(w - 6 - 78, h - 101 - 78, layout.resolve(HudElement.GPS_COMPASS, 78, 78, w, h));
            assertBox(1, h - 9 - 3 - 57, layout.resolve(HudElement.CONTROLLER, 120, 57, w, h));
            // The reticle around the centre pixel.
            assertBox(w / 2 - 7, h / 2 - 7, layout.resolve(HudElement.RETICLE, 14, 14, w, h));
        }
    }

    private static void assertBox(int x, int y, HudBox box) {
        assertEquals(x + "," + y, box.x() + "," + box.y());
    }

    @Test
    void everyAnchorCountsOffsetsIntoTheScreen() {
        for (Anchor anchor : Anchor.values()) {
            layout.set(HudElement.SPEED, new HudPlacement(true, anchor, 10, 20, 1F));
            HudBox box = layout.resolve(HudElement.SPEED, 40, 10, 400, 200);
            assertEquals(new int[]{10, 190, 350}[anchor.column()], box.x(), anchor.name());
            assertEquals(new int[]{20, 115, 170}[anchor.row()], box.y(), anchor.name());
        }
    }

    @Test
    void elementsStayOnTheScreen() {
        layout.set(HudElement.SPEED, new HudPlacement(true, Anchor.TOP_LEFT, 900, -50, 2F));
        HudBox box = layout.resolve(HudElement.SPEED, 40, 10, 300, 200);
        assertEquals(new HudBox(220, 0, 80, 20), box);
        // A screen narrower than the element: it starts at the edge.
        assertEquals(0, layout.resolve(HudElement.SPEED, 400, 10, 300, 200).x());
        // The stored offset is kept, so the element goes back when the screen grows.
        assertEquals(900, layout.resolve(HudElement.SPEED, 40, 10, 2000, 200).x());
    }

    @Test
    void anAnchoredElementFollowsTheScreenSize() {
        layout.set(HudElement.LINK, new HudPlacement(true, Anchor.BOTTOM_RIGHT, 6, 6, 1F));
        for (int[] screen : new int[][]{{427, 240}, {960, 540}}) {
            HudBox box = layout.resolve(HudElement.LINK, 50, 30, screen[0], screen[1]);
            assertEquals(screen[0] - 6, box.right());
            assertEquals(screen[1] - 6, box.bottom());
        }
    }

    @Test
    void scaleSnapsToStepsInRange() {
        assertEquals(0.5F, HudLayout.snapScale(0.1F));
        assertEquals(2F, HudLayout.snapScale(9F));
        assertEquals(1.25F, HudLayout.snapScale(1.2F));
        assertEquals(1F, HudLayout.snapScale(1.1F));
        assertEquals(1F, HudLayout.snapScale(Float.NaN));
        layout.scaleBy(HudElement.LINK, 2);
        assertEquals(1.5F, layout.placement(HudElement.LINK).scale());
        layout.scaleBy(HudElement.LINK, 10);
        assertEquals(2F, layout.placement(HudElement.LINK).scale());
        layout.scaleBy(HudElement.LINK, -100);
        assertEquals(0.5F, layout.placement(HudElement.LINK).scale());
        assertEquals(15, HudLayout.scaled(20, 0.75F));
        assertEquals(16, HudLayout.scaled(21, 0.75F));
    }

    @Test
    void droppingAnElementHangsItFromTheNearestAnchor() {
        int w = 300;
        int h = 210;
        for (Anchor anchor : Anchor.values()) {
            int x = new int[]{12, 130, 248}[anchor.column()];
            int y = new int[]{14, 100, 180}[anchor.row()];
            layout.move(HudElement.SPEED, x, y, 40, 10, w, h, false);
            assertEquals(anchor, layout.placement(HudElement.SPEED).anchor());
            HudBox box = layout.resolve(HudElement.SPEED, 40, 10, w, h);
            assertEquals(x, box.x(), anchor.name());
            assertEquals(y, box.y(), anchor.name());
        }
    }

    @Test
    void theGridSnapsOffsetsAndTheCentreLines() {
        layout.move(HudElement.SPEED, 13, 17, 40, 10, 300, 200, true);
        assertEquals(new HudPlacement(true, Anchor.TOP_LEFT, 14, 18, 1F), layout.placement(HudElement.SPEED));
        // Three pixels off the centre of the screen: onto it.
        layout.move(HudElement.SPEED, 133, 98, 40, 10, 300, 200, true);
        assertEquals(new HudPlacement(true, Anchor.CENTER, 0, 0, 1F), layout.placement(HudElement.SPEED));
        layout.move(HudElement.SPEED, 133, 98, 40, 10, 300, 200, false);
        assertEquals(new HudPlacement(true, Anchor.CENTER, 3, 3, 1F), layout.placement(HudElement.SPEED));
        // Dragged past the corner: held at the edge.
        layout.move(HudElement.SPEED, 999, 999, 40, 10, 300, 200, true);
        assertEquals(new HudBox(260, 190, 40, 10), layout.resolve(HudElement.SPEED, 40, 10, 300, 200));
    }

    @Test
    void draggingAScaledElementUsesItsScaledSize() {
        layout.scaleBy(HudElement.SPEED, 4);
        layout.move(HudElement.SPEED, 220, 180, 40, 10, 300, 200, false);
        assertEquals(new HudPlacement(true, Anchor.BOTTOM_RIGHT, 0, 0, 2F), layout.placement(HudElement.SPEED));
    }

    @Test
    void theReticleOnlyTurnsOnAndOff() {
        assertFalse(layout.enabled(HudElement.RETICLE));
        layout.set(HudElement.RETICLE, new HudPlacement(true, Anchor.TOP_LEFT, 5, 5, 2F));
        layout.move(HudElement.RETICLE, 0, 0, 14, 14, 300, 200, false);
        layout.scaleBy(HudElement.RETICLE, 1);
        assertEquals(HudElement.RETICLE.defaultPlacement().withEnabled(true), layout.placement(HudElement.RETICLE));
    }

    @Test
    void resettingOneElementOrAll() {
        assertTrue(layout.isDefault());
        layout.setEnabled(HudElement.LINK, false);
        layout.scaleBy(HudElement.SPEED, 1);
        assertFalse(layout.isDefault());
        assertFalse(layout.isDefault(HudElement.LINK));
        layout.reset(HudElement.LINK);
        assertTrue(layout.isDefault(HudElement.LINK));
        assertFalse(layout.isDefault());
        layout.resetAll();
        assertTrue(layout.isDefault());
        assertEquals(new HudLayout(), layout);
    }

    @Test
    void editingBackToTheDefaultValuesIsDefaultAgain() {
        layout.setEnabled(HudElement.MODE, false);
        layout.setEnabled(HudElement.MODE, true);
        layout.scaleBy(HudElement.MODE, 1);
        layout.scaleBy(HudElement.MODE, -1);
        assertTrue(layout.isDefault());
    }

    @Test
    void aCopyIsIndependent() {
        HudLayout copy = layout.copy();
        copy.setEnabled(HudElement.ALTITUDE, false);
        assertTrue(layout.enabled(HudElement.ALTITUDE));
        assertNotEquals(layout, copy);
        layout.copyFrom(copy);
        assertEquals(copy, layout);
    }
}
