package com.radaeli.create_rc.fpv.camera;

import org.joml.Quaterniondc;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

/**
 * The boxes of the camera's outline and collision for a camera looking north, in model pixels: {x1, y1, z1, x2, y2, z2}.
 * Nothing stands in front of z 0, where the view is taken from. The head turns about the fork's pins, at the block's
 * centre. Pure; {@code AssetsTest} holds the outline against the models.
 */
public final class CameraOutline {
    /** The base and the fork (docs/polimento/fpv_camera.md). */
    private static final int[][] BASE = {
            {0, 0, 14, 16, 16, 16},  // bulkhead
            {1, 5, 4, 3, 11, 14},    // fork_west
            {13, 5, 4, 15, 11, 14},  // fork_east
            {5, 6, 11, 11, 10, 14},  // coil, lower than the arms: level with them it flickers in a head turned 90 degrees
            {13, 11, 12, 15, 15, 14}, // dipole
            {13, 15, 12, 15, 16, 14} // dipole_tip
    };
    /** The head the fork holds. */
    private static final int[][] HEAD = {
            {3, 3, 3, 13, 13, 11},   // body
            {5, 11, 1, 11, 12, 3},   // rim_top
            {5, 4, 1, 11, 5, 3},     // rim_bottom
            {4, 5, 1, 5, 11, 3},     // rim_west
            {11, 5, 1, 12, 11, 3},   // rim_east
            {5, 5, 2, 11, 11, 3},    // glass
            {6, 13, 4, 10, 14, 6}    // tally
    };
    /** A simpler body around it. */
    private static final int[][] COLLISION = {{0, 0, 14, 16, 16, 16}, {1, 3, 1, 15, 13, 14}};

    /**
     * Where a value is set on one face of the camera: the middle of the box, on the surface it sits on.
     *
     * @param side the face, for a camera looking north, as Minecraft's {@code Direction} names it
     */
    public record Spot(String side, double x, double y, double z) {
    }

    /** The field of view, on the back of the bulkhead. */
    private static final Spot FOV_BACK = new Spot("SOUTH", 8, 8, 16);
    /** And on the head, which carries them along as it turns: its glass, its top behind the tally light, its bottom. */
    private static final List<Spot> FOV_HEAD = List.of(
            new Spot("NORTH", 8, 8, 2),
            new Spot("UP", 8, 13, 8.5),
            new Spot("DOWN", 8, 3, 7));
    /** The angle, on the pins of the two arms the head turns about. */
    private static final List<Spot> ANGLE = List.of(
            new Spot("WEST", 1, 8, 8),
            new Spot("EAST", 15, 8, 8));

    private CameraOutline() {
    }

    public static Spot fovBack() {
        return FOV_BACK;
    }

    public static List<Spot> fovHead() {
        return FOV_HEAD;
    }

    public static List<Spot> angleSpots() {
        return ANGLE;
    }

    public static List<int[]> base() {
        return List.of(BASE);
    }

    public static List<int[]> head() {
        return List.of(HEAD);
    }

    /**
     * What is outlined and aimed at on a camera mounted by {@code mount} ({@link CameraPose#mount}) with its head at
     * {@code view} ({@link CameraPose#viewRotation}). A head that is not square to its base is outlined by one box
     * around it, since boxes cannot lean.
     */
    public static List<double[]> selection(Quaterniondc mount, Quaterniondc view, boolean square) {
        List<double[]> boxes = new ArrayList<>();
        for (int[] box : BASE) {
            boxes.add(turned(box, mount));
        }
        double[] around = null;
        for (int[] box : HEAD) {
            double[] turned = turned(box, view);
            if (square) {
                boxes.add(turned);
            } else {
                around = around == null ? turned : union(around, turned);
            }
        }
        if (around != null) {
            boxes.add(around);
        }
        return boxes;
    }

    /** What stops an entity, whatever the head's angle. */
    public static List<double[]> collision(Quaterniondc mount) {
        List<double[]> boxes = new ArrayList<>();
        for (int[] box : COLLISION) {
            boxes.add(turned(box, mount));
        }
        return boxes;
    }

    /** The box around {@code box} turned about the block's centre, kept inside the block. */
    private static double[] turned(int[] box, Quaterniondc turn) {
        double[] around = null;
        for (int corner = 0; corner < 8; corner++) {
            Vector3d at = turn.transform(new Vector3d(box[(corner & 1) * 3] - 8, box[1 + (corner >> 1 & 1) * 3] - 8,
                    box[2 + (corner >> 2) * 3] - 8));
            double[] point = {inside(at.x), inside(at.y), inside(at.z), inside(at.x), inside(at.y), inside(at.z)};
            around = around == null ? point : union(around, point);
        }
        return around;
    }

    /** A coordinate from the centre as a model pixel, without the noise of a quarter turn. */
    private static double inside(double fromCentre) {
        return Math.max(0, Math.min(16, Math.round((fromCentre + 8) * 1000) / 1000.0));
    }

    private static double[] union(double[] a, double[] b) {
        double[] union = new double[6];
        for (int i = 0; i < 6; i++) {
            union[i] = i < 3 ? Math.min(a[i], b[i]) : Math.max(a[i], b[i]);
        }
        return union;
    }
}
