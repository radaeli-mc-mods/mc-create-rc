package com.radaeli.create_rc.rcu;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The boxes of the RCU's outline and collision, in model pixels: {x1, y1, z1, x2, y2, z2}. The dipoles belong to them
 * only while they stand on the crown, that is without an antenna ({@link DipoleMotion#retracted}). The antenna and the
 * GPS are outlined but never collided with. What turns (the dish, the hoop, the marks) is left out: an outline that
 * stays still would be wrong most of the time. Pure; {@code AssetsTest} holds the boxes against the models.
 */
public enum RcuOutline {
    ORIGINAL(new double[][]{{0, 0, 0, 16, 4, 16}, {1, 4, 1, 15, 7, 15}, {0, 7, 0, 16, 12, 16}, {6, 12, 6, 10, 14, 10}}, false),
    /** The remodel under review (docs/polimento/remote_control_unit.md): cabinet, coil, lid and dome. */
    PREVIEW(new double[][]{{0, 0, 0, 16, 7, 16}, {1, 7, 1, 15, 10, 15}, {0, 10, 0, 16, 12, 16}, {6, 12, 6, 10, 14, 10}}, true);

    static final int TIERS = 4;
    private static final double[][] DIPOLES = {{2, 12, 7, 4, 16, 9}, {12, 12, 7, 14, 16, 9}};
    private static final double[] COLLAR = {6, 14, 6, 10, 15, 10};
    /** By tier, from 1: what stands still of each antenna of the preview. */
    private static final double[][][] ANTENNAS = {
            {COLLAR, {7, 15, 7, 9, 28, 9}, {7, 28, 7, 9, 29, 9}, {6, 18, 6, 10, 19, 10}, {6, 20, 6, 10, 21, 10}, {6, 22, 6, 10, 23, 10}},
            {COLLAR, {7, 15, 7, 9, 19, 9}, {7, 19, 7, 9, 21, 9}, {3, 21, 7, 13, 22, 9}, {7, 22, 7, 9, 25, 9}, {4, 25, 7, 12, 26, 9},
                    {7, 26, 7, 9, 29, 9}, {5, 29, 7, 11, 30, 9}},
            {COLLAR, {7, 15, 7, 9, 20, 9}},
            {COLLAR, {7, 15, 7, 9, 20, 9}}
    };
    private static final double[][] GPS = {{5, 12, 4, 11, 13, 5}, {4, 12, 5, 12, 13, 11}, {5, 12, 11, 11, 13, 12}};

    private final double[][] body;
    private final boolean showsUpgrades;

    RcuOutline(double[][] body, boolean showsUpgrades) {
        this.body = body;
        this.showsUpgrades = showsUpgrades;
    }

    /** What stops an entity: the body, and the dipoles while they are out. */
    public List<double[]> collision(int antennaTier) {
        List<double[]> boxes = new ArrayList<>(Arrays.asList(body));
        if (!DipoleMotion.retracted(antennaTier)) {
            boxes.addAll(Arrays.asList(DIPOLES));
        }
        return boxes;
    }

    /** What is outlined and aimed at: the collision and, on the preview, the installed upgrades. */
    public List<double[]> selection(int antennaTier, boolean gps) {
        List<double[]> boxes = collision(antennaTier);
        if (showsUpgrades && antennaTier > 0) {
            boxes.addAll(Arrays.asList(ANTENNAS[antennaTier - 1]));
        }
        if (showsUpgrades && gps) {
            boxes.addAll(Arrays.asList(GPS));
        }
        return boxes;
    }
}
