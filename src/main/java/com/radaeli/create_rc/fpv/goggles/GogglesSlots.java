package com.radaeli.create_rc.fpv.goggles;

/**
 * Which Curios slots count as wearing the goggles, and which one wins when more than one pair is worn. Pure, so
 * the rule can be tested without Curios or a world.
 *
 * <p>The vanilla helmet slot always comes first. After it, the dedicated slot this mod adds, then any Curios head
 * slot. Other slots never count, even when a pack lets the goggles in. Only one pair is ever read, so a player
 * wearing two pairs bound to different installations still has a single binding and a single FPV session.
 */
public final class GogglesSlots {
    /** The slot this mod adds to players (data/create_rc/curios). */
    public static final String DEDICATED = "fpv_goggles";
    /** Curios' own head slot, whoever assigns it to players. */
    public static final String HEAD = "head";
    /** The rank of a slot that does not count. */
    public static final int NOT_ACCEPTED = Integer.MAX_VALUE;

    private GogglesSlots() {
    }

    /** Lower wins. {@link #NOT_ACCEPTED} for a slot whose goggles are not worn as goggles. */
    public static int rank(String identifier) {
        if (DEDICATED.equals(identifier)) {
            return 0;
        }
        if (HEAD.equals(identifier)) {
            return 1;
        }
        return NOT_ACCEPTED;
    }

    /** Whether a pair in a slot at {@code rankA}/{@code indexA} beats one at {@code rankB}/{@code indexB}. */
    public static boolean beats(int rankA, int indexA, int rankB, int indexB) {
        return rankA != rankB ? rankA < rankB : indexA < indexB;
    }
}
