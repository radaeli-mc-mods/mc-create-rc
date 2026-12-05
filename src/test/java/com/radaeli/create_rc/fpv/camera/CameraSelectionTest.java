package com.radaeli.create_rc.fpv.camera;

import com.radaeli.create_rc.fpv.camera.CameraSelection.Camera;
import com.radaeli.create_rc.fpv.camera.CameraSelection.Installation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CameraSelectionTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private static final String NETHER = "minecraft:the_nether";

    /** Mirrors {@code CameraRegistry.STATIC_LINK_RANGE}, so that this test loads no game classes. */
    private static final int RANGE = 32;

    private static UUID id(long low) {
        return new UUID(0, low);
    }

    private static final UUID RCU = id(1000);
    private static final UUID SUB = id(2000);

    @Test
    void sublevelInstallationOwnsEverythingOnItsSublevel() {
        Installation rcu = new Installation(RCU, OVERWORLD, SUB, 5, 5, 5);
        Camera onSub = new Camera(id(3), OVERWORLD, SUB, 1, 1, 1, null);
        Camera onOther = new Camera(id(1), OVERWORLD, id(2001), 1, 1, 1, null);
        Camera staticLinked = new Camera(id(2), OVERWORLD, null, 5, 5, 6, RCU);
        assertEquals(List.of(onSub), CameraSelection.select(rcu, List.of(onOther, staticLinked, onSub), RANGE));
    }

    @Test
    void staticInstallationOwnsOnlyLinkedStaticCamerasInRange() {
        Installation rcu = new Installation(RCU, OVERWORLD, null, 0, 64, 0);
        Camera near = new Camera(id(1), OVERWORLD, null, 10, 64, 10, RCU);
        Camera unlinked = new Camera(id(2), OVERWORLD, null, 1, 64, 1, null);
        Camera linkedElsewhere = new Camera(id(3), OVERWORLD, null, 1, 64, 1, id(999));
        Camera far = new Camera(id(4), OVERWORLD, null, 40, 64, 0, RCU);
        Camera otherDimension = new Camera(id(5), NETHER, null, 1, 64, 1, RCU);
        Camera onSublevel = new Camera(id(6), OVERWORLD, SUB, 1, 64, 1, RCU);
        assertEquals(List.of(near), CameraSelection.select(rcu,
                List.of(far, unlinked, near, linkedElsewhere, otherDimension, onSublevel), RANGE));
    }

    @Test
    void resultIsSortedByIdWhateverTheInputOrder() {
        Installation rcu = new Installation(RCU, OVERWORLD, SUB, 0, 0, 0);
        Camera a = new Camera(id(1), OVERWORLD, SUB, 0, 0, 0, null);
        Camera b = new Camera(id(2), OVERWORLD, SUB, 0, 0, 0, null);
        Camera c = new Camera(id(3), OVERWORLD, SUB, 0, 0, 0, null);
        assertEquals(List.of(a, b, c), CameraSelection.select(rcu, List.of(c, a, b), RANGE));
        assertEquals(List.of(a, b, c), CameraSelection.select(rcu, List.of(b, c, a), RANGE));
    }

    @Test
    void rangeIsEuclideanAndInclusive() {
        assertTrue(CameraSelection.withinRange(0, 0, 0, 32, 0, 0, 32));
        assertFalse(CameraSelection.withinRange(0, 0, 0, 33, 0, 0, 32));
        // 19^2 * 3 = 1083 > 1024: inside the cube of side 32 but outside the sphere.
        assertFalse(CameraSelection.withinRange(0, 0, 0, 19, 19, 19, 32));
        assertTrue(CameraSelection.withinRange(0, 0, 0, 18, 18, 18, 32));
        assertTrue(CameraSelection.withinRange(-10, 5, -10, -10, 5, -10, 32));
    }

    @Test
    void emptyInputGivesEmptyResult() {
        assertTrue(CameraSelection.select(new Installation(RCU, OVERWORLD, null, 0, 0, 0), List.of(), RANGE).isEmpty());
    }
}
