package com.radaeli.create_rc.fpv;

/**
 * Whether an FPV view needs a remote stream at all, or the camera is already inside what the observing player's own
 * client holds (docs/ANALISE-FPV-MODPACK.md, A1, step P1). Pure rule: no Minecraft classes.
 *
 * <p>The tracked area is the player's {@code ChunkTrackingView.Positioned}: the vanilla server sends every chunk
 * within {@code viewDistance} of its center chunk, and that area is a rounded square. Its corners are cut, so the
 * rule measures the euclidean distance, in chunks, from the center to the camera's chunk, and not the Chebyshev
 * one: a circle of radius {@code viewDistance - 2} fits inside the tracked area however vanilla rounds it, while a
 * square of that half-width would reach its cut corners.
 *
 * <p>Hysteresis, so a camera drifting along the edge does not flip every tick:
 * <ul>
 *     <li>enter local only when the camera chunk is at least {@link #ENTER_MARGIN} chunks inside the edge:
 *     {@code distance <= viewDistance - 2}, and only if {@code viewDistance - 2 >= 1};</li>
 *     <li>stay local until it is within {@link #LEAVE_MARGIN} chunk of the edge or beyond:
 *     {@code distance > viewDistance - 1} leaves;</li>
 *     <li>a camera in another dimension than the player is always remote.</li>
 * </ul>
 * Between the two thresholds the current mode is kept.
 */
public final class LocalViewRule {
    public static final int ENTER_MARGIN = 2;
    public static final int LEAVE_MARGIN = 1;

    private LocalViewRule() {
    }

    /**
     * @param enabled        the {@code fpv.localView} server switch
     * @param sameDimension  the camera is in the dimension the player is in
     * @param cameraChunkX   chunk X of the lens, in world coordinates
     * @param cameraChunkZ   chunk Z of the lens, in world coordinates
     * @param centerChunkX   center chunk X of the player's tracking view
     * @param centerChunkZ   center chunk Z of the player's tracking view
     * @param viewDistance   the player's tracking view distance, in chunks
     * @param currentlyLocal the mode in force now
     * @return whether the view should be local
     */
    public static boolean local(boolean enabled, boolean sameDimension, int cameraChunkX, int cameraChunkZ,
                                int centerChunkX, int centerChunkZ, int viewDistance, boolean currentlyLocal) {
        if (!enabled || !sameDimension) {
            return false;
        }
        long dx = (long) cameraChunkX - centerChunkX;
        long dz = (long) cameraChunkZ - centerChunkZ;
        long squared = dx * dx + dz * dz;
        if (currentlyLocal) {
            long leave = viewDistance - LEAVE_MARGIN;
            return leave >= 1 && squared <= leave * leave;
        }
        long enter = viewDistance - ENTER_MARGIN;
        return enter >= 1 && squared <= enter * enter;
    }
}
