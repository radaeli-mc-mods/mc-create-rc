package com.radaeli.create_rc.permissions;

import com.radaeli.create_rc.rcu.AccessMode;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;

/**
 * Access rules for an RCU, with no game types so they can be tested without a world. The server
 * feeds them the index entry and the identity of the player who asked; nothing here trusts a
 * client's word about who it is or where it stands.
 */
public final class RcuAccess {
    /** Provisional cap on the shared list (D08). Not measured; it only stops unbounded growth. */
    public static final int MAX_ALLOWED_PLAYERS = 32;

    private RcuAccess() {
    }

    /**
     * Whether {@code player} may pair with, open sessions on, or otherwise use an installation.
     * Public accepts everyone; Private accepts only the owner; Shared accepts the owner and the list.
     */
    public static boolean mayUse(AccessMode mode, @Nullable UUID owner, Set<UUID> allowedPlayers, UUID player) {
        return switch (mode) {
            case PUBLIC -> true;
            case PRIVATE -> player.equals(owner);
            case SHARED -> player.equals(owner) || allowedPlayers.contains(player);
        };
    }

    /**
     * Whether {@code player} may change the access settings. The owner may; an operator may too, which
     * is the only way to configure an installation that was placed without a player.
     */
    public static boolean mayConfigure(@Nullable UUID owner, UUID player, boolean operator) {
        return operator || (owner != null && owner.equals(player));
    }
}
