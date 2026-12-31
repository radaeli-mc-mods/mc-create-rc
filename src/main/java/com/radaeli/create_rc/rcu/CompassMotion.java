package com.radaeli.create_rc.rcu;

import com.radaeli.create_rc.fpv.gps.GpsReadout;

/**
 * How the marks of the RCU's heading ring find north: like a damped compass card, they gather speed, swing a little
 * past and settle, and trail slightly while the vehicle turns under them. Solved exactly for each frame, so the frame
 * rate changes nothing and a long pause cannot make it unstable. Pure; degrees and game ticks.
 */
public final class CompassMotion {
    /** How stiffly the marks are drawn to north, and how much of the swing is damped away (1 would be all of it). */
    private static final double PULL = 0.28;
    private static final double DAMPING = 0.6;
    /** How far from north the marks of a newly fitted module start. */
    static final double FITTED_OFF = 140.0;

    private double angle = Double.NaN;
    private double speed;
    private double at;

    /** A ring closer to upright than this against world north has no north of its own to point at. */
    private static final double FLAT = 0.2;

    /**
     * The turn that lays the marks towards world north on a ring in the plane of the RCU's top, both directions given in
     * the RCU's own axes. On a wall that faces north or south, or a vehicle standing on end, north goes straight through
     * the ring: there the marks point up, as on a map hung on that wall.
     */
    public static double towardsNorth(double northX, double northZ, double upX, double upZ) {
        boolean flat = Math.hypot(northX, northZ) >= FLAT;
        // Turning the marks by -bearing about the ring's axis lays them along the bearing.
        return -GpsReadout.bearing(flat ? northX : upX, flat ? northZ : upZ);
    }

    /** The marks as a module just fitted has them: away from {@code north}, about to swing to it. */
    public void fit(double north, double now) {
        angle = AntennaMotion.wrap(north + FITTED_OFF);
        speed = 0.0;
        at = now;
    }

    /** Where the marks are at {@code now}, with north at {@code north}; the first call finds them already there. */
    public double follow(double north, double now) {
        if (Double.isNaN(angle)) {
            angle = AntennaMotion.wrap(north);
            at = now;
            return angle;
        }
        double past = Math.max(0.0, now - at);
        double gap = AntennaMotion.wrap(angle - north);
        double decay = DAMPING * PULL;
        double swing = PULL * Math.sqrt(1.0 - DAMPING * DAMPING);
        double kept = Math.exp(-decay * past);
        double cos = Math.cos(swing * past);
        double sin = Math.sin(swing * past);
        double push = (speed + decay * gap) / swing;
        double left = kept * (gap * cos + push * sin);
        speed = kept * ((push * swing - decay * gap) * cos - (gap * swing + decay * push) * sin);
        angle = AntennaMotion.wrap(north + left);
        at = now;
        return angle;
    }
}
