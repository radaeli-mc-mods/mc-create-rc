package com.radaeli.create_rc.fpv;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The measured HUD values: link coverage and echo latency. */
class HudMeasuresTest {
    @Test
    void coverageCountsTheStreamedSquare() {
        assertEquals(1F, StreamCoverage.fraction(0, 0, 2, (x, z) -> true));
        assertEquals(0F, StreamCoverage.fraction(0, 0, 2, (x, z) -> false));
        // Radius 1 is a 3x3 square; only the centre arrived.
        assertEquals(1F / 9F, StreamCoverage.fraction(5, -3, 1, (x, z) -> x == 5 && z == -3), 1e-6);
        // The square is centred on the camera's chunk.
        assertEquals(1F, StreamCoverage.fraction(10, 10, 1, (x, z) -> x >= 9 && x <= 11 && z >= 9 && z <= 11));
    }

    @Test
    void aLocalViewCountsTheShapeVanillaTracks() {
        // Radius 1 is the 3x3 square, as vanilla's view distance 1.
        assertEquals(1F / 9F, StreamCoverage.fractionTracked(0, 0, 1, (x, z) -> x == 0 && z == 0), 1e-6);
        // The corners of the square are not tracked: a full island reads 100% without them.
        assertEquals(1F, StreamCoverage.fractionTracked(4, -7, 8,
                (x, z) -> Math.abs(x - 4) + Math.abs(z + 7) < 14));
        assertEquals(false, StreamCoverage.inViewDistance(0, 0, 8, 8, 8));
        assertEquals(true, StreamCoverage.inViewDistance(0, 0, 8, 8, 0));
        assertEquals(false, StreamCoverage.inViewDistance(0, 0, 8, 10, 0));
    }

    @Test
    void anIncompleteStreamNeverShowsAHundredPercent() {
        assertEquals(100, StreamCoverage.percent(1F));
        assertEquals(99, StreamCoverage.percent(0.999F));
        assertEquals(0, StreamCoverage.percent(0F));
        assertEquals(50, StreamCoverage.percent(0.5F));
    }

    @Test
    void theLinkShownIsTheWeakerOfTheTwo() {
        assertEquals(new LinkReading(100, 4, LinkReading.Level.CLEAR), LinkReading.of(100, 100, 4, false));
        assertEquals(new LinkReading(60, 2, LinkReading.Level.WEAKENED), LinkReading.of(60, 100, 4, false));
        assertEquals(new LinkReading(55, 2, LinkReading.Level.WEAKENED), LinkReading.of(100, 55, 2, false));
        assertEquals(new LinkReading(20, 1, LinkReading.Level.CRITICAL), LinkReading.of(100, 20, 1, false));
        assertEquals(new LinkReading(-1, 0, LinkReading.Level.UNKNOWN), LinkReading.of(-1, 100, 4, false));
        assertEquals(new LinkReading(0, 0, LinkReading.Level.CRITICAL), LinkReading.of(100, 100, 4, true));
    }

    @Test
    void latencyIsSmoothedAndForgottenWithoutReplies() {
        EchoLatency latency = new EchoLatency();
        assertEquals(-1, latency.millis(0));
        latency.reply(1_000, 1_040);
        assertEquals(40, latency.millis(1_040));
        latency.reply(2_000, 2_140);
        // 40 + (140 - 40) * 0.3
        assertEquals(70, latency.millis(2_140));
        assertEquals(-1, latency.millis(2_140 + EchoLatency.STALE_MILLIS + 1));
    }

    @Test
    void impossibleRoundTripsAreIgnored() {
        EchoLatency latency = new EchoLatency();
        latency.reply(5_000, 4_000);
        assertEquals(-1, latency.millis(5_000));
        latency.reply(0, 120_000);
        assertEquals(-1, latency.millis(120_000));
    }
}
