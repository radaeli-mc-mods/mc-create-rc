package com.radaeli.create_rc.transmitter.control;

import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.control.AxisGroup.Drive;
import com.radaeli.create_rc.transmitter.control.AxisGroup.Kind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class AxisGroupTest {
    private static List<Kind> kinds(TransmitterTier tier) {
        return AxisGroup.of(ControlLayout.of(tier)).stream().map(AxisGroup::kind).toList();
    }

    @Test
    void eachTierHasItsSticksAndTriggers() {
        assertEquals(List.of(Kind.LEFT), kinds(TransmitterTier.BASIC));
        assertEquals(List.of(Kind.LEFT, Kind.RIGHT, Kind.TRIGGERS), kinds(TransmitterTier.INTERMEDIATE));
        assertEquals(List.of(Kind.LEFT, Kind.RIGHT, Kind.TRIGGERS), kinds(TransmitterTier.ADVANCED));
    }

    @Test
    void everyAxisIsInOneGroupAndAStickHasBothDirections() {
        for (TransmitterTier tier : TransmitterTier.values()) {
            ControlLayout layout = ControlLayout.of(tier);
            List<AxisGroup> groups = AxisGroup.of(layout);
            assertEquals(layout.axes().size(), groups.stream().mapToInt(group -> group.axes().size()).sum());
            for (AxisGroup group : groups) {
                assertEquals(2, group.axes().size());
                if (group.isStick()) {
                    assertEquals(1, group.axes().stream().filter(AxisGroup::isHorizontal).count());
                }
            }
        }
    }

    @Test
    void aDriveIsReadBackFromTheSourceItSets() {
        for (ControlLayout.Axis axis : ControlLayout.of(TransmitterTier.ADVANCED).axes()) {
            for (Drive drive : Drive.values()) {
                assertEquals(drive, AxisGroup.drive(axis, AxisGroup.source(axis, drive)));
            }
        }
    }

    @Test
    void aCrossedMouseAxisIsNoUsualDrive() {
        ControlLayout.Axis across = ControlLayout.of(TransmitterTier.BASIC).axes().stream()
                .filter(AxisGroup::isHorizontal).findFirst().orElseThrow();
        assertNull(AxisGroup.drive(across, AxisSource.of(AxisSource.Kind.MOUSE_Y.ordinal(), 0)));
    }

    @Test
    void aSettingIsSharedOnlyWhenEveryAxisAgrees() {
        assertEquals(Integer.valueOf(5), AxisGroup.shared(List.of(5, 5), value -> value));
        assertNull(AxisGroup.shared(List.of(5, 6), value -> value));
        assertNull(AxisGroup.shared(List.of(5, 5), value -> null));
    }
}
