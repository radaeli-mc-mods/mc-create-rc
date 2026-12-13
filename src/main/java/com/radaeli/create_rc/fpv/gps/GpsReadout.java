package com.radaeli.create_rc.fpv.gps;

import java.util.Locale;

/**
 * The numbers of the GPS element (PLANO-HUD-E-GPS H2). Compass angles are degrees clockwise from north, in [0, 360):
 * north is -Z and east is +X, so Minecraft's yaw (south 0, west 90) is the compass heading minus 180. Pure.
 */
public final class GpsReadout {
    /** Nearer than this on the ground, the direction to the player means nothing. */
    public static final double OVERHEAD = 1;
    /** A look direction whose horizontal part is shorter than this gives no heading of its own. */
    private static final double VERTICAL = 0.1;

    /** The eight points of the compass, clockwise from north. */
    public enum Cardinal {
        N, NE, E, SE, S, SW, W, NW;

        public String translationKey() {
            return "hud.create_rc.fpv.gps.cardinal." + name().toLowerCase(Locale.ROOT);
        }

        public static Cardinal of(double bearing) {
            return values()[(int) Math.floor(wrap(bearing) / 45 + 0.5) % 8];
        }
    }

    private GpsReadout() {
    }

    /** {@code degrees} brought into [0, 360). */
    public static double wrap(double degrees) {
        double wrapped = degrees % 360;
        return wrapped < 0 ? wrapped + 360 : wrapped;
    }

    /** The compass heading of a Minecraft yaw. */
    public static double headingOfYaw(double yaw) {
        return wrap(yaw + 180);
    }

    /** The compass bearing of the point ({@code dx}, {@code dz}) blocks away; 0 for the point itself. */
    public static double bearing(double dx, double dz) {
        return dx == 0 && dz == 0 ? 0 : wrap(Math.toDegrees(Math.atan2(dx, -dz)));
    }

    /**
     * The heading of a view looking along ({@code fx}, {@code fy}, {@code fz}) with ({@code ux}, {@code uy},
     * {@code uz}) up. A view looking straight down or up takes it from the up vector: the top of the image is ahead
     * when looking down, and behind when looking up.
     */
    public static double heading(double fx, double fy, double fz, double ux, double uy, double uz) {
        if (Math.hypot(fx, fz) >= VERTICAL) {
            return bearing(fx, fz);
        }
        return fy < 0 ? bearing(ux, uz) : bearing(-ux, -uz);
    }

    /** Where {@code bearing} is on a rose turned so that {@code heading} is at the top, clockwise from the top. */
    public static double relative(double bearing, double heading) {
        return wrap(bearing - heading);
    }

    public static double horizontalDistance(double dx, double dz) {
        return Math.hypot(dx, dz);
    }

    public static double distance(double dx, double dy, double dz) {
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Whole blocks below a thousand, and thousands with one decimal from there: {@code 350 bl}, {@code 1.2k bl}. */
    public static String format(double blocks) {
        long whole = Math.round(blocks);
        return whole < 1000 ? whole + " bl" : String.format(Locale.ROOT, "%.1fk bl", blocks / 1000);
    }
}
