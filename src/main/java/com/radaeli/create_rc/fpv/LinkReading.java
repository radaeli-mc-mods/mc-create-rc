package com.radaeli.create_rc.fpv;

/**
 * The one link the HUD shows: the weaker of what arrives of the camera's world ({@link StreamCoverage}) and the
 * antenna's reach, as that is what holds the player back now. Pure.
 *
 * @param percent 0 to 100, or -1 while nothing is known yet
 * @param bars    0 to 4 signal bars; 0 only without a link
 * @param level   how it reads
 */
public record LinkReading(int percent, int bars, Level level) {
    public enum Level { UNKNOWN, CLEAR, WEAKENED, CRITICAL }

    /**
     * @param coverage    the share of the camera's world received, 0 to 100, or -1 while unknown
     * @param antenna     the antenna's quality, 0 to 100
     * @param antennaBars the antenna's bars, 0 to 4
     */
    public static LinkReading of(int coverage, int antenna, int antennaBars, boolean outOfRange) {
        if (outOfRange) {
            return new LinkReading(0, 0, Level.CRITICAL);
        }
        if (coverage < 0) {
            return new LinkReading(-1, 0, Level.UNKNOWN);
        }
        int percent = Math.min(coverage, antenna);
        int bars = Math.min(barsOf(coverage), antennaBars);
        Level level = antennaBars <= 1 ? Level.CRITICAL : percent >= 100 ? Level.CLEAR : Level.WEAKENED;
        return new LinkReading(percent, bars, level);
    }

    private static int barsOf(int coverage) {
        return coverage >= 95 ? 4 : coverage >= 70 ? 3 : coverage >= 40 ? 2 : 1;
    }
}
