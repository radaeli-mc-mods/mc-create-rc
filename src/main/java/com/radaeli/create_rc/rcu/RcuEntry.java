package com.radaeli.create_rc.rcu;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * One installation known to the server index.
 *
 * @param id             persistent identity, the same value stored on the block entity
 * @param owner          player who placed the RCU, or {@code null} when placed without a player
 * @param accessMode     who may use the installation; see {@code RcuAccess}
 * @param allowedPlayers players added to the shared list; only consulted in {@link AccessMode#SHARED}
 * @param location       last known location, used to find the installation while it is unloaded
 * @param sublevelId     sublevel that holds the block at {@link #location}, or {@code null} for a
 *                       static installation
 */
public record RcuEntry(UUID id, UUID owner, AccessMode accessMode, Set<UUID> allowedPlayers,
                       RcuLocation location, UUID sublevelId) {
    public RcuEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accessMode, "accessMode");
        Objects.requireNonNull(location, "location");
        allowedPlayers = Set.copyOf(Objects.requireNonNull(allowedPlayers, "allowedPlayers"));
    }

    public RcuEntry withLocation(RcuLocation newLocation, UUID newSublevelId) {
        return new RcuEntry(id, owner, accessMode, allowedPlayers, newLocation, newSublevelId);
    }

    public RcuEntry withAccess(AccessMode newMode, Set<UUID> newAllowedPlayers) {
        return new RcuEntry(id, owner, newMode, newAllowedPlayers, location, sublevelId);
    }
}
