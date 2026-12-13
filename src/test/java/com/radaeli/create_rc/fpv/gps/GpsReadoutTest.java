package com.radaeli.create_rc.fpv.gps;

import com.radaeli.create_rc.fpv.gps.GpsReadout.Cardinal;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GpsReadoutTest {
    private static final double EPSILON = 1e-9;

    @Test
    void theBearingGoesClockwiseFromNorthInAllFourQuadrants() {
        // North is -Z, east is +X.
        assertEquals(0, GpsReadout.bearing(0, -10), EPSILON);
        assertEquals(45, GpsReadout.bearing(10, -10), EPSILON);
        assertEquals(90, GpsReadout.bearing(10, 0), EPSILON);
        assertEquals(135, GpsReadout.bearing(10, 10), EPSILON);
        assertEquals(180, GpsReadout.bearing(0, 10), EPSILON);
        assertEquals(225, GpsReadout.bearing(-10, 10), EPSILON);
        assertEquals(270, GpsReadout.bearing(-10, 0), EPSILON);
        assertEquals(315, GpsReadout.bearing(-10, -10), EPSILON);
    }

    @Test
    void aPlayerExactlyOnTopHasNoDirection() {
        assertEquals(0, GpsReadout.bearing(0, 0), EPSILON);
        assertEquals(0, GpsReadout.horizontalDistance(0, 0), EPSILON);
        assertEquals(12, GpsReadout.distance(0, 12, 0), EPSILON);
        assertEquals("0 bl", GpsReadout.format(0));
    }

    @Test
    void minecraftYawCountsFromSouth() {
        assertEquals(180, GpsReadout.headingOfYaw(0), EPSILON);
        assertEquals(270, GpsReadout.headingOfYaw(90), EPSILON);
        assertEquals(0, GpsReadout.headingOfYaw(180), EPSILON);
        assertEquals(90, GpsReadout.headingOfYaw(-90), EPSILON);
        assertEquals(180, GpsReadout.headingOfYaw(720), EPSILON);
    }

    @Test
    void theHeadingIsTheLookDirectionOnTheGround() {
        assertEquals(0, GpsReadout.heading(0, 0, -1, 0, 1, 0), EPSILON);
        assertEquals(90, GpsReadout.heading(1, 0, 0, 0, 1, 0), EPSILON);
        // Pitched up, or rolled over, it is still where the camera points.
        assertEquals(180, GpsReadout.heading(0, 0.8, 0.6, 0, 0.6, -0.8), EPSILON);
        assertEquals(270, GpsReadout.heading(-1, 0, 0, 0, -1, 0), EPSILON);
    }

    @Test
    void lookingStraightDownOrUpTheImageStillHasAHeading() {
        // Down: the top of the image is ahead. An east-facing view tipped over keeps east.
        assertEquals(90, GpsReadout.heading(0, -1, 0, 1, 0, 0), EPSILON);
        // Up: the top of the image is behind.
        assertEquals(90, GpsReadout.heading(0, 1, 0, -1, 0, 0), EPSILON);
    }

    @Test
    void theRoseTurnsSoTheHeadingIsAtTheTop() {
        assertEquals(0, GpsReadout.relative(90, 90), EPSILON);
        assertEquals(270, GpsReadout.relative(0, 90), EPSILON);
        assertEquals(20, GpsReadout.relative(10, 350), EPSILON);
    }

    @Test
    void theEightPointsSplitHalfway() {
        assertEquals(Cardinal.N, Cardinal.of(0));
        assertEquals(Cardinal.N, Cardinal.of(22.4));
        assertEquals(Cardinal.NE, Cardinal.of(22.5));
        assertEquals(Cardinal.E, Cardinal.of(90));
        assertEquals(Cardinal.S, Cardinal.of(180));
        assertEquals(Cardinal.W, Cardinal.of(-90));
        assertEquals(Cardinal.NW, Cardinal.of(315));
        assertEquals(Cardinal.N, Cardinal.of(350));
        assertEquals("hud.create_rc.fpv.gps.cardinal.sw", Cardinal.SW.translationKey());
    }

    @Test
    void distancesAreBlocksThenThousands() {
        assertEquals(5, GpsReadout.horizontalDistance(3, 4), EPSILON);
        assertEquals(13, GpsReadout.distance(3, 12, 4), EPSILON);
        assertEquals("12 bl", GpsReadout.format(12.4));
        assertEquals("999 bl", GpsReadout.format(999.4));
        assertEquals("1.0k bl", GpsReadout.format(999.6));
        assertEquals("1.3k bl", GpsReadout.format(1280));
        assertEquals("12.0k bl", GpsReadout.format(12_000));
    }
}
