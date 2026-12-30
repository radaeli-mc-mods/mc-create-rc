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
 * @param upgrades       a copy of what the block holds in its upgrade slots, kept here so their effect can be read
 *                       while the block is not loaded
 * @param name           the name its owner gave it, a copy of the block's, or empty
 */
public record RcuEntry(UUID id, UUID owner, AccessMode accessMode, Set<UUID> allowedPlayers,
                       RcuLocation location, UUID sublevelId, UpgradeMirror upgrades, String name) {
    public RcuEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(accessMode, "accessMode");
        Objects.requireNonNull(location, "location");
        allowedPlayers = Set.copyOf(Objects.requireNonNull(allowedPlayers, "allowedPlayers"));
        Objects.requireNonNull(upgrades, "upgrades");
        Objects.requireNonNull(name, "name");
    }

    /** An entry without a name. */
    public RcuEntry(UUID id, UUID owner, AccessMode accessMode, Set<UUID> allowedPlayers, RcuLocation location,
                    UUID sublevelId, UpgradeMirror upgrades) {
        this(id, owner, accessMode, allowedPlayers, location, sublevelId, upgrades, "");
    }

    /** An entry without upgrades or a name. */
    public RcuEntry(UUID id, UUID owner, AccessMode accessMode, Set<UUID> allowedPlayers, RcuLocation location,
                    UUID sublevelId) {
        this(id, owner, accessMode, allowedPlayers, location, sublevelId, UpgradeMirror.NONE);
    }

    /** The level (1 to 4) of the antenna in the RCU, or 0 without one. */
    public int antennaTier() {
        return upgrades.antennaTier();
    }

    /** The RCU has a GPS module. */
    public boolean gps() {
        return upgrades.gps();
    }

    public RcuEntry withLocation(RcuLocation newLocation, UUID newSublevelId) {
        return new RcuEntry(id, owner, accessMode, allowedPlayers, newLocation, newSublevelId, upgrades, name);
    }

    public RcuEntry withAccess(AccessMode newMode, Set<UUID> newAllowedPlayers) {
        return new RcuEntry(id, owner, newMode, newAllowedPlayers, location, sublevelId, upgrades, name);
    }

    public RcuEntry withUpgrades(UpgradeMirror newUpgrades) {
        return new RcuEntry(id, owner, accessMode, allowedPlayers, location, sublevelId, newUpgrades, name);
    }

    public RcuEntry withName(String newName) {
        return new RcuEntry(id, owner, accessMode, allowedPlayers, location, sublevelId, upgrades, newName);
    }
}
