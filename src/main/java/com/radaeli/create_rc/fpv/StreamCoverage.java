package com.radaeli.create_rc.fpv;

import java.util.function.BiPredicate;

/**
 * The link quality of the HUD (PRD 12.2): how much of the streamed square around the camera the client has
 * received. It is a measure of what really arrived, not a simulated signal: 100% means the remote world is
 * complete up to the streamed radius.
 */
public final class StreamCoverage {
    private StreamCoverage() {
    }

    /**
     * The share, from 0 to 1, of chunks within {@code radius} (a square, as the server streams it) of
     * {@code (centerX, centerZ)} for which {@code received} holds.
     */
    public static float fraction(int centerX, int centerZ, int radius, BiPredicate<Integer, Integer> received) {
        int r = Math.max(0, radius);
        int total = 0;
        int present = 0;
        for (int x = centerX - r; x <= centerX + r; x++) {
            for (int z = centerZ - r; z <= centerZ + r; z++) {
                total++;
                if (received.test(x, z)) {
                    present++;
                }
            }
        }
        return total == 0 ? 0F : present / (float) total;
    }

    /**
     * The share, from 0 to 1, of chunks within view distance {@code radius} of {@code (centerX, centerZ)} as vanilla's
     * chunk tracking counts it ({@code ChunkTrackingView.isInViewDistance}: a rounded square), for which
     * {@code received} holds. This is the shape of the camera island the server adds to the player's own tracking.
     */
    public static float fractionTracked(int centerX, int centerZ, int radius,
                                        BiPredicate<Integer, Integer> received) {
        int r = Math.max(0, radius);
        int total = 0;
        int present = 0;
        for (int x = centerX - r - 1; x <= centerX + r + 1; x++) {
            for (int z = centerZ - r - 1; z <= centerZ + r + 1; z++) {
                if (!inViewDistance(centerX, centerZ, r, x, z)) {
                    continue;
                }
                total++;
                if (received.test(x, z)) {
                    present++;
                }
            }
        }
        return total == 0 ? 0F : present / (float) total;
    }

    /** Vanilla's {@code ChunkTrackingView.isInViewDistance}, without its outer ring. */
    static boolean inViewDistance(int centerX, int centerZ, int radius, int x, int z) {
        long i = Math.max(0, Math.abs(x - centerX) - 1);
        long j = Math.max(0, Math.abs(z - centerZ) - 1);
        long far = Math.max(i, j);
        long near = Math.min(i, j);
        return near * near + far * far < (long) radius * radius;
    }

    /** As a whole percentage; anything short of complete never rounds up to 100. */
    public static int percent(float fraction) {
        if (fraction >= 1F) {
            return 100;
        }
        return Math.max(0, Math.min(99, (int) Math.floor(fraction * 100F)));
    }
}
