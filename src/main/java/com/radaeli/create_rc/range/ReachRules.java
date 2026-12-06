package com.radaeli.create_rc.range;

/**
 * Decides whether a pilot's inputs reach their installation beyond Create's own link range. Pure.
 *
 * <p>The extension exists only while the player is connected through FPV to the same installation: without the
 * view, a controller keeps Create's native range, like any controller. With the view, the range is the one the
 * player's setup provides ({@link Setup#equipment}). Today every setup gives {@link LinkRange#UNLIMITED}; a
 * dedicated remote controller will provide its own range later.
 */
public final class ReachRules {
    private ReachRules() {
    }

    /**
     * What the player brings to the link.
     *
     * @param fpvConnected the player has an active FPV view of the installation they pilot
     * @param equipment    the range the player's equipment would give an extended link
     */
    public record Setup(boolean fpvConnected, LinkRange equipment) {
    }

    /** Where the installation is, seen from the player. */
    public record Position(boolean sameDimension, double distance) {
        /** An installation in another dimension: the distance is not defined. */
        public static final Position ELSEWHERE = new Position(false, Double.POSITIVE_INFINITY);
    }

    /** The extended range the setup gives right now; {@link LinkRange#NONE} without an FPV connection. */
    public static LinkRange extension(Setup setup) {
        return setup.fpvConnected() ? setup.equipment() : LinkRange.NONE;
    }

    /** Whether the pilot's inputs are carried to the installation by the extension. */
    public static boolean routes(Setup setup, Position position) {
        return extension(setup).reaches(position.sameDimension(), position.distance());
    }
}
