package com.radaeli.create_rc.range;

/**
 * Decides whether a pilot's inputs reach their installation beyond Create's own link range. Pure.
 *
 * <p>The extension exists only while the player is connected through FPV to the same installation: without the
 * view, a controller keeps Create's native range, like any controller. With the view, the range is the one the
 * installation's antenna provides ({@link Setup#installation}); an RCU without an antenna gives
 * {@link LinkRange#NONE}, so only Create's native range applies (PROPOSTA-ALCANCE-E-CONTROLE A2).
 */
public final class ReachRules {
    private ReachRules() {
    }

    /**
     * What the link has: the player's view and the installation's antenna.
     *
     * @param fpvConnected the player has an active FPV view of the installation they pilot
     * @param installation the range the installation's antenna gives an extended link
     */
    public record Setup(boolean fpvConnected, LinkRange installation) {
    }

    /** Where the installation is, seen from the player. */
    public record Position(boolean sameDimension, double distance) {
        /** An installation in another dimension: the distance is not defined. */
        public static final Position ELSEWHERE = new Position(false, Double.POSITIVE_INFINITY);
    }

    /** The extended range the setup gives right now; {@link LinkRange#NONE} without an FPV connection. */
    public static LinkRange extension(Setup setup) {
        return setup.fpvConnected() ? setup.installation() : LinkRange.NONE;
    }

    /** Whether the pilot's inputs are carried to the installation by the extension. */
    public static boolean routes(Setup setup, Position position) {
        return extension(setup).reaches(position.sameDimension(), position.distance());
    }

    /**
     * Whether a worn transmitter's inputs reach the installation. The transmitter has no transmission of its own in
     * Create, so both ways are ours: the player is within Create's native link range of the installation in its
     * dimension (piloting by sight, A3), or the extension carries them ({@link #routes}).
     */
    public static boolean transmitterRoutes(Setup setup, Position position, int nativeRange) {
        return position.sameDimension() && position.distance() <= nativeRange || routes(setup, position);
    }
}
