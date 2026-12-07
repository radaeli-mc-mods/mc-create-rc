package com.radaeli.create_rc.fpv;

/**
 * The latency the HUD shows (PRD 12.2): the round trip of a small echo through the FPV channel, answered by the
 * server on its own thread, so it includes the network both ways and the wait for the server's next tick. The
 * shown value is smoothed so it does not flicker; without a recent answer it is unknown.
 */
public final class EchoLatency {
    /** Weight of a new sample in the smoothed value. */
    static final double SMOOTHING = 0.3;
    /** Without an answer for this long, the latency is unknown. */
    public static final long STALE_MILLIS = 3_000;

    private double smoothed = -1;
    private long lastReplyAt = Long.MIN_VALUE;

    /** A reply arrived at {@code now} for an echo sent at {@code sentAt} (milliseconds of one clock). */
    public void reply(long sentAt, long now) {
        long rtt = now - sentAt;
        if (rtt < 0 || rtt > 60_000) {
            return;
        }
        smoothed = smoothed < 0 ? rtt : smoothed + (rtt - smoothed) * SMOOTHING;
        lastReplyAt = now;
    }

    /** The smoothed round trip in whole milliseconds, or -1 when unknown at {@code now}. */
    public int millis(long now) {
        if (smoothed < 0 || now - lastReplyAt > STALE_MILLIS) {
            return -1;
        }
        return (int) Math.round(smoothed);
    }

    public void reset() {
        smoothed = -1;
        lastReplyAt = Long.MIN_VALUE;
    }
}
