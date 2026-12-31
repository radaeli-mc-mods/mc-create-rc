package com.radaeli.create_rc.rcu;

/**
 * How the moving antennas of the RCU move. Pure; angles in degrees, times in game ticks.
 *
 * <p>The dish points at whoever pilots through the RCU, and at rest straight ahead and level, like a small servo: once a second it takes a new direction ({@link #slot}), then
 * sweeps there in one eased move that starts and ends at rest, runs a touch past and settles back. It only takes
 * another direction once it has stopped, so nothing is looked up while it moves. The ender antenna's hoop is a
 * {@link Rotor}: it gathers speed instead of starting at it, and turns faster while someone pilots. Its crystal grows
 * into place once the antenna is seated, then floats and turns the other way.
 */
public final class AntennaMotion {
    /** Ticks between two directions of the dish. */
    public static final int AIM_INTERVAL = 20;
    /** How far the dish leans up or down. */
    public static final float MAX_PITCH = 8F;
    /** Smaller corrections than this are not worth a move. */
    static final double DEADBAND = 1.0;
    /** The part of a sweep that reaches the target; the rest settles back from the overshoot. */
    private static final double REACH = 0.76;

    /** Degrees per tick of the hoop: at rest, and while piloted. */
    public static final double HOOP_IDLE = 2.0;
    public static final double HOOP_PILOTED = 5.5;
    /** How quickly the hoop closes on its speed, per tick. */
    private static final double HOOP_RATE = 0.08;

    public static final float CRYSTAL_GROW_TICKS = 14F;
    private static final double CRYSTAL_TURN = -0.8;
    private static final double CRYSTAL_PERIOD = 90.0;
    /** How far the crystal floats from its place, in model pixels. */
    static final float CRYSTAL_FLOAT = 0.45F;

    private AntennaMotion() {
    }

    /** The turn about +Y that brings a part facing north to face (x, z). */
    public static double yaw(double x, double z) {
        return Math.toDegrees(Math.atan2(-x, -z));
    }

    /** The lean up towards something {@code up} above and {@code away} along the ground, within {@link #MAX_PITCH}. */
    public static double pitch(double up, double away) {
        return Math.max(-MAX_PITCH, Math.min(MAX_PITCH, Math.toDegrees(Math.atan2(up, away))));
    }

    /** Which direction-taking second {@code now} belongs to; {@code seed} keeps many dishes from moving at once. */
    public static long slot(double now, int seed) {
        return (long) Math.floor((now + Math.floorMod(seed, AIM_INTERVAL)) / AIM_INTERVAL);
    }

    /** Ticks a sweep of {@code degrees} takes: a wide one is quicker per degree, never a jerk. */
    static double sweepTicks(double degrees) {
        return 10.0 + 26.0 * Math.pow(Math.min(180.0, Math.abs(degrees)) / 180.0, 0.6);
    }

    /** Where the dish points, and the sweep it is on. */
    public static final class Aim {
        private double fromYaw;
        private double fromPitch;
        private double yawGap;
        private double pitchGap;
        private double startedAt;
        private double ticks;
        private long slot = Long.MIN_VALUE;

        /** Whether to look for the player now: a new second has begun and the dish is still. */
        public boolean due(double now, int seed) {
            long current = slot(now, seed);
            if (current == slot || moving(now)) {
                return false;
            }
            slot = current;
            return true;
        }

        /** Takes a direction as soon as the dish is still, without waiting for the second to end. */
        public void hurry() {
            slot = Long.MIN_VALUE;
        }

        public boolean moving(double now) {
            return now >= startedAt && now < startedAt + ticks;
        }

        /** Points there at once, as when the dish is first seen. */
        public void place(double yaw, double pitch) {
            fromYaw = yaw;
            fromPitch = pitch;
            yawGap = 0;
            pitchGap = 0;
            ticks = 0;
        }

        /** Starts a sweep to there, the short way round. */
        public void turnTo(double yaw, double pitch, double now) {
            double yawNow = yaw(now);
            double pitchNow = pitch(now);
            double turn = wrap(yaw - yawNow);
            double lean = pitch - pitchNow;
            if (Math.abs(turn) < DEADBAND && Math.abs(lean) < DEADBAND) {
                return;
            }
            fromYaw = yawNow;
            fromPitch = pitchNow;
            yawGap = turn;
            pitchGap = lean;
            startedAt = now;
            ticks = sweepTicks(Math.max(Math.abs(turn), Math.abs(lean)));
        }

        public double yaw(double now) {
            return wrap(fromYaw + yawGap * settle(progress(now), yawGap));
        }

        /** The lean follows a little behind the turn, and never overshoots its limit. */
        public double pitch(double now) {
            return fromPitch + pitchGap * minimumJerk((progress(now) - 0.15) / 0.85);
        }

        private double progress(double now) {
            return ticks <= 0 || now >= startedAt + ticks ? 1.0 : Math.max(0.0, (now - startedAt) / ticks);
        }
    }

    /** Something that turns and takes time to change its speed. */
    public static final class Rotor {
        private double angle;
        private double speed;
        private double at = Double.NaN;

        /** The angle at {@code now}, having closed on {@code target} degrees per tick since the last call. */
        public double advance(double now, double target) {
            double past = Double.isNaN(at) ? 0.0 : Math.max(0.0, now - at);
            double kept = Math.exp(-past * HOOP_RATE);
            angle = wrap(angle + target * past + (speed - target) * (1.0 - kept) / HOOP_RATE);
            speed = target + (speed - target) * kept;
            at = now;
            return angle;
        }

        /** Already turning at {@code target}, as when the antenna is first seen. */
        public void run(double target) {
            speed = target;
        }
    }

    /** The speed the hoop goes for {@code seated} ticks after the antenna clicked into its socket: none before that. */
    public static double hoopSpeed(float seated, boolean piloted) {
        return seated < 0F ? 0.0 : piloted ? HOOP_PILOTED : HOOP_IDLE;
    }

    /** The crystal's size {@code seated} ticks after the antenna clicked into its socket: 1 once grown. */
    public static float crystalScale(float seated) {
        if (seated <= 0F) {
            return 0F;
        }
        if (seated >= CRYSTAL_GROW_TICKS) {
            return 1F;
        }
        float u = seated / CRYSTAL_GROW_TICKS - 1F;
        return 1F + 2.4F * u * u * u + 1.4F * u * u;
    }

    /** How far the crystal floats above its place, in model pixels. */
    public static float crystalLift(double now) {
        return CRYSTAL_FLOAT * (float) Math.sin(phase(now));
    }

    /** The crystal's brightness: it glows a little more as it rises. */
    public static float crystalGlow(double now) {
        return 0.93F + 0.07F * (float) Math.sin(phase(now));
    }

    public static float crystalTurn(double now) {
        return (float) (now * CRYSTAL_TURN % 360.0);
    }

    private static double phase(double now) {
        return now % CRYSTAL_PERIOD / CRYSTAL_PERIOD * 2.0 * Math.PI;
    }

    /** From 0 to 1, passing it by at most 4% or 3 degrees of {@code gap}, still at both ends and at the peak. */
    static double settle(double t, double gap) {
        double over = Math.abs(gap) < 1e-6 ? 0.0 : Math.min(0.04, 3.0 / Math.abs(gap));
        return t < REACH ? (1.0 + over) * minimumJerk(t / REACH) : 1.0 + over * (1.0 - minimumJerk((t - REACH) / (1.0 - REACH)));
    }

    /** The smoothest way from 0 to 1: speed and acceleration are zero at both ends. */
    static double minimumJerk(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return t * t * t * (10.0 - 15.0 * t + 6.0 * t * t);
    }

    static double wrap(double degrees) {
        double turned = (degrees + 180.0) % 360.0;
        return turned < 0.0 ? turned + 180.0 : turned - 180.0;
    }
}
