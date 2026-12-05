package com.radaeli.create_rc.loading;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The world chunks to keep loaded around a moving structure (PRD 8.5). Pure math, free of game types.
 *
 * <p>A vanilla region ticket of distance {@code d} at a chunk makes the chunks within {@code d - 2} (Chebyshev)
 * entity-ticking, the level that physics, entities, block entities and redstone need. The distance is
 * therefore {@code ceil(halfExtent / 16) + radius + 2}: the whole horizontal extent of the structure, plus the
 * configured radius, stays ticking. A second anchor of the same distance is placed ahead of the structure along
 * its horizontal velocity, so chunks are requested before the structure reaches them.
 *
 * <p>Anchors are compared by value. As long as a structure stays in the same chunk, the same anchors are
 * produced, and the loader does not recreate any ticket.
 */
public final class LoadRegion {
    /** Below this horizontal speed (blocks per second, squared) no anticipation anchor is placed. */
    static final double MIN_ANTICIPATION_SPEED_SQR = 1.0;

    /** A region ticket: its centre chunk and its distance. */
    public record Anchor(int chunkX, int chunkZ, int distance) {
    }

    private LoadRegion() {
    }

    /** The ticket distance that keeps a structure of this half extent, plus {@code radius} chunks, ticking. */
    public static int distanceFor(double halfExtent, int radius) {
        return (int) Math.ceil(Math.max(0, halfExtent) / 16.0) + Math.max(0, radius) + 2;
    }

    /**
     * Anchors for a structure centred at ({@code x}, {@code z}) in block coordinates.
     *
     * @param halfExtent       half of the largest horizontal side of the structure's world bounds, in blocks
     * @param velocityX        horizontal velocity, blocks per second
     * @param velocityZ        horizontal velocity, blocks per second
     * @param radius           extra simulation radius, in chunks
     * @param anticipation     how far ahead to request chunks, in chunks; 0 disables anticipation
     */
    public static Set<Anchor> anchors(double x, double z, double halfExtent, double velocityX, double velocityZ,
                                      int radius, int anticipation) {
        int distance = distanceFor(halfExtent, radius);
        Set<Anchor> anchors = new LinkedHashSet<>();
        anchors.add(anchorAt(x, z, distance));
        double speedSqr = velocityX * velocityX + velocityZ * velocityZ;
        if (anticipation > 0 && speedSqr > MIN_ANTICIPATION_SPEED_SQR) {
            double scale = anticipation * 16.0 / Math.sqrt(speedSqr);
            anchors.add(anchorAt(x + velocityX * scale, z + velocityZ * scale, distance));
        }
        return anchors;
    }

    static Anchor anchorAt(double x, double z, int distance) {
        return new Anchor(Math.floorDiv((int) Math.floor(x), 16), Math.floorDiv((int) Math.floor(z), 16), distance);
    }
}
