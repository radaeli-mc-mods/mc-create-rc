package com.radaeli.create_rc.fpv;

/**
 * Whether an FPV view is drawn with the observing player's own level (docs/ANALISE-FPV-MODPACK.md, A1): the server
 * adds an island of chunks around the camera to what the player's client receives, so a camera in the player's
 * dimension needs no stream at any distance up to a configured limit. Pure rule: no Minecraft classes.
 *
 * <p>The distance is the euclidean one, in chunks, between the camera's chunk and the player's chunk. Hysteresis, so
 * a camera drifting along the limit does not flip every tick:
 * <ul>
 *     <li>enter local when {@code distance <= max - ENTER_MARGIN} (never below half of {@code max});</li>
 *     <li>stay local while {@code distance <= max}; between the two the current mode is kept;</li>
 *     <li>another dimension, or the switch off, is always remote.</li>
 * </ul>
 */
public final class LocalViewRule {
    /** Chunks inside the limit a camera must be to enter local mode. */
    public static final int ENTER_MARGIN = 16;

    private LocalViewRule() {
    }

    /**
     * @param enabled        the {@code fpv.localView} server switch
     * @param sameDimension  the camera is in the dimension the player is in
     * @param cameraChunkX   chunk X of the lens, in world coordinates
     * @param cameraChunkZ   chunk Z of the lens, in world coordinates
     * @param playerChunkX   chunk X of the observing player's body
     * @param playerChunkZ   chunk Z of the observing player's body
     * @param maxDistance    the {@code fpv.localViewMaxDistance} server limit, in chunks
     * @param currentlyLocal the mode in force now
     * @return whether the view should be local
     */
    public static boolean local(boolean enabled, boolean sameDimension, int cameraChunkX, int cameraChunkZ,
                                int playerChunkX, int playerChunkZ, int maxDistance, boolean currentlyLocal) {
        if (!enabled || !sameDimension || maxDistance < 1) {
            return false;
        }
        long dx = (long) cameraChunkX - playerChunkX;
        long dz = (long) cameraChunkZ - playerChunkZ;
        long squared = dx * dx + dz * dz;
        long limit = currentlyLocal ? maxDistance : enterLimit(maxDistance);
        return squared <= limit * limit;
    }

    /** The distance a camera must be within to enter local mode. */
    public static int enterLimit(int maxDistance) {
        return Math.max(maxDistance - ENTER_MARGIN, maxDistance / 2);
    }
}
