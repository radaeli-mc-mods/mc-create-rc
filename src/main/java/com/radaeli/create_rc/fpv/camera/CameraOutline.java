package com.radaeli.create_rc.fpv.camera;

import java.util.List;

/**
 * The boxes of the camera's outline and collision for a camera looking north, in model pixels: {x1, y1, z1, x2, y2, z2}.
 * Nothing stands in front of z 0, where the view is taken from. Pure; {@code AssetsTest} holds the outline against the
 * models.
 */
public final class CameraOutline {
    /** A head held by a fork (docs/polimento/fpv_camera.md). */
    private static final int[][] SELECTION = {
            {0, 0, 14, 16, 16, 16},  // bulkhead
            {3, 3, 3, 13, 13, 11},   // body
            {1, 5, 4, 3, 11, 14},    // fork_west
            {13, 5, 4, 15, 11, 14},  // fork_east
            {5, 5, 11, 11, 11, 14},  // coil
            {5, 11, 1, 11, 12, 3},   // rim_top
            {5, 4, 1, 11, 5, 3},     // rim_bottom
            {4, 5, 1, 5, 11, 3},     // rim_west
            {11, 5, 1, 12, 11, 3},   // rim_east
            {5, 5, 2, 11, 11, 3},    // glass
            {6, 13, 4, 10, 14, 6},   // tally
            {13, 11, 12, 15, 15, 14}, // dipole
            {13, 15, 12, 15, 16, 14} // dipole_tip
    };
    /** A simpler body around it. */
    private static final int[][] COLLISION = {{0, 0, 14, 16, 16, 16}, {1, 3, 1, 15, 13, 14}};

    private CameraOutline() {
    }

    /** What is outlined and aimed at. */
    public static List<int[]> selection() {
        return List.of(SELECTION);
    }

    /** What stops an entity. */
    public static List<int[]> collision() {
        return List.of(COLLISION);
    }
}
