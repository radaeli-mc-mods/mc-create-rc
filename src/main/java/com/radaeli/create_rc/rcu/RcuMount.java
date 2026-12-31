package com.radaeli.create_rc.rcu;

import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

/**
 * How an RCU modelled standing on a floor is turned onto the face it is mounted on: about the block's centre, its top to
 * the {@code facing} given as a unit vector, exactly as the block state turns its model ({@code AssetsTest} holds the two
 * together). Its dipoles stay side by side along a wall. Pure.
 */
public final class RcuMount {
    private RcuMount() {
    }

    public static Quaterniond turn(int facingX, int facingY, int facingZ) {
        if (facingY != 0) {
            return new Quaterniond().rotateX(facingY > 0 ? 0 : -Math.PI);
        }
        // A block state turns its model about x first and then about y, both the other way round from JOML.
        return new Quaterniond().rotateY(-Math.atan2(facingX, -facingZ)).rotateX(-Math.PI / 2);
    }

    /** {@code boxes} of a standing RCU, in model pixels, where {@code turn} puts them. */
    public static List<double[]> turned(List<double[]> boxes, Quaterniondc turn) {
        List<double[]> turned = new ArrayList<>();
        for (double[] box : boxes) {
            Vector3d a = turn.transform(new Vector3d(box[0] - 8, box[1] - 8, box[2] - 8));
            Vector3d b = turn.transform(new Vector3d(box[3] - 8, box[4] - 8, box[5] - 8));
            turned.add(new double[]{pixel(Math.min(a.x, b.x)), pixel(Math.min(a.y, b.y)), pixel(Math.min(a.z, b.z)),
                    pixel(Math.max(a.x, b.x)), pixel(Math.max(a.y, b.y)), pixel(Math.max(a.z, b.z))});
        }
        return turned;
    }

    /** A coordinate from the centre as a model pixel, without the noise of a quarter turn. */
    private static double pixel(double fromCentre) {
        return Math.round((fromCentre + 8) * 1000) / 1000.0;
    }
}
