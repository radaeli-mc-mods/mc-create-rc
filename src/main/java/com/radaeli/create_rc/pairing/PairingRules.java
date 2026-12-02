package com.radaeli.create_rc.pairing;

import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * What a pairing attempt does to the item. Pure, so the replacement and refusal rules can be tested
 * without a world. The server applies the outcome to the item in {@link PairingService}.
 */
public final class PairingRules {

    public enum Outcome {
        /** The item had no RCU and now holds this one. */
        CREATED,
        /** The item held another RCU, which is now replaced. Nothing else on the item changes. */
        REPLACED,
        /** The item already held this RCU. */
        UNCHANGED,
        /** The player may not use the installation. The item is not touched. */
        DENIED,
        /** The block has no identity or no index entry yet, so there is nothing to bind to. */
        UNKNOWN_RCU
    }

    private PairingRules() {
    }

    /**
     * @param current  the RCU the item is bound to now, or {@code null}
     * @param target   the identity of the block clicked, or {@code null} when it has none
     * @param indexed  whether the server index knows {@code target}
     * @param allowed  whether the player may use that installation
     */
    public static Outcome decide(@Nullable UUID current, @Nullable UUID target, boolean indexed, boolean allowed) {
        if (target == null || !indexed) {
            return Outcome.UNKNOWN_RCU;
        }
        if (!allowed) {
            return Outcome.DENIED;
        }
        if (target.equals(current)) {
            return Outcome.UNCHANGED;
        }
        return current == null ? Outcome.CREATED : Outcome.REPLACED;
    }
}
