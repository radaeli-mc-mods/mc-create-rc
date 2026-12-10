package com.radaeli.create_rc.rcu;

import java.util.Optional;
import java.util.UUID;

/**
 * Decides what the index must do when the server finds an RCU block with a given identity at a
 * location. Pure rules, so the duplicate and move cases can be tested without a world.
 */
public final class RcuReconciler {

    public enum Action {
        /** The block has no identity yet (new placement): mint one. */
        ASSIGN_NEW_ID,
        /** Identity known to the block but not to the index: record it here. */
        REGISTER,
        /** The index already points at this location: refresh the sublevel link only. */
        CONFIRM,
        /** The identity moved here and the old location no longer holds it: update the location. */
        RELOCATE,
        /**
         * The identity is still alive at its recorded location, so this block is a copy (for
         * example a copied block entity or a schematic). It must mint a new identity.
         */
        REPLACE_COPIED_ID,
        /** A merge retired this identity: the block stays where it is and is no installation (D06). */
        IGNORE_RETIRED
    }

    private RcuReconciler() {
    }

    /**
     * @param blockId              identity stored on the block, or {@code null} if none
     * @param existing             index entry for {@code blockId}, if any
     * @param observedAt           where the block was found
     * @param liveAtExistingLocation whether an RCU with {@code blockId} is loaded at
     *                             {@code existing.location()}; only consulted when that location differs
     * @param retired              whether a merge retired {@code blockId}
     */
    public static Action decide(UUID blockId, Optional<RcuEntry> existing, RcuLocation observedAt,
                                boolean liveAtExistingLocation, boolean retired) {
        if (blockId == null) {
            return Action.ASSIGN_NEW_ID;
        }
        if (retired) {
            return Action.IGNORE_RETIRED;
        }
        if (existing.isEmpty()) {
            return Action.REGISTER;
        }
        if (existing.get().location().equals(observedAt)) {
            return Action.CONFIRM;
        }
        return liveAtExistingLocation ? Action.REPLACE_COPIED_ID : Action.RELOCATE;
    }
}
