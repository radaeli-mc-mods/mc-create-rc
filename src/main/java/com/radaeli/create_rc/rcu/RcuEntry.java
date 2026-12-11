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
 * @param antennaTier    the level (1 to 4) of the antenna in the RCU, or 0 without one. A copy of what the block
 *                       holds, kept here so the range of an installation can be read while its block is not loaded
 */
public record RcuEntry(UUID id, UUID owner, AccessMode accessMode, Set<UUID> allowedPlayers,
                       RcuLocation location, UUID sublevelId, int antennaTier) {
    public RcuEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accessMode, "accessMode");
        Objects.requireNonNull(location, "location");
        allowedPlayers = Set.copyOf(Objects.requireNonNull(allowedPlayers, "allowedPlayers"));
        antennaTier = Math.max(0, antennaTier);
    }

    /** An entry without an antenna. */
    public RcuEntry(UUID id, UUID owner, AccessMode accessMode, Set<UUID> allowedPlayers, RcuLocation location,
                    UUID sublevelId) {
        this(id, owner, accessMode, allowedPlayers, location, sublevelId, 0);
    }

    public RcuEntry withLocation(RcuLocation newLocation, UUID newSublevelId) {
        return new RcuEntry(id, owner, accessMode, allowedPlayers, newLocation, newSublevelId, antennaTier);
    }

    public RcuEntry withAccess(AccessMode newMode, Set<UUID> newAllowedPlayers) {
        return new RcuEntry(id, owner, newMode, newAllowedPlayers, location, sublevelId, antennaTier);
    }

    public RcuEntry withAntenna(int newAntennaTier) {
        return new RcuEntry(id, owner, accessMode, allowedPlayers, location, sublevelId, newAntennaTier);
    }
}
