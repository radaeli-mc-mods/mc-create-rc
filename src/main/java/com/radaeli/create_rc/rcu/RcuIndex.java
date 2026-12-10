package com.radaeli.create_rc.rcu;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * In-memory index of RCUs keyed by identity and by location. It keeps the two maps consistent and
 * enforces that one location holds at most one identity. It knows nothing about the world: the
 * server service decides what an entry means and persists the result.
 *
 * <p>Not thread-safe. The server thread is the only writer.
 */
public final class RcuIndex {
    private final Map<UUID, RcuEntry> byId = new HashMap<>();
    private final Map<RcuLocation, UUID> byLocation = new HashMap<>();
    /** Last world chunk of each sublevel that holds an indexed RCU. */
    private final Map<UUID, SublevelChunk> lastChunks = new HashMap<>();
    /**
     * Identities retired by a merge (D06), each pointing at the RCU that took its place. Kept for good: a retired
     * block never becomes an installation again, and items bound to it keep reaching the survivor.
     */
    private final Map<UUID, UUID> aliases = new HashMap<>();

    /** The identity that answers for {@code id}: itself, or the survivor of the merges that retired it. */
    public UUID resolve(UUID id) {
        UUID current = id;
        // A chain is as long as the number of merges; the bound only guards a corrupted file against a cycle.
        for (int hops = 0; hops <= aliases.size(); hops++) {
            UUID next = aliases.get(current);
            if (next == null) {
                return current;
            }
            current = next;
        }
        return id;
    }

    /** Whether a merge retired {@code id}. */
    public boolean isRetired(UUID id) {
        return aliases.containsKey(id);
    }

    /**
     * Retires {@code retired} in favour of {@code survivor}: its entry is removed and the identity becomes an alias.
     *
     * @return whether anything changed; a retirement that would point an identity at itself is refused
     */
    public boolean retire(UUID retired, UUID survivor) {
        if (retired.equals(survivor) || resolve(survivor).equals(retired)) {
            return false;
        }
        remove(retired);
        return !survivor.equals(aliases.put(retired, survivor));
    }

    /** A snapshot of every alias, for saving. */
    public Map<UUID, UUID> aliases() {
        return Map.copyOf(aliases);
    }

    public Optional<RcuEntry> find(UUID id) {
        return Optional.ofNullable(byId.get(id));
    }

    /** The identity last recorded at {@code location}, if any. */
    public Optional<UUID> idAt(RcuLocation location) {
        return Optional.ofNullable(byLocation.get(location));
    }

    /** A snapshot of all entries. Modifying the index does not change the returned list. */
    public List<RcuEntry> entries() {
        return new ArrayList<>(byId.values());
    }

    public int size() {
        return byId.size();
    }

    /**
     * Inserts or replaces the entry with the same identity. If another identity was recorded at the
     * new location, that entry is stale (the block at that location is this one) and is removed.
     *
     * @return the displaced stale entry, if any
     */
    public Optional<RcuEntry> put(RcuEntry entry) {
        RcuEntry previous = byId.put(entry.id(), entry);
        if (previous != null) {
            byLocation.remove(previous.location(), entry.id());
        }
        UUID occupant = byLocation.put(entry.location(), entry.id());
        RcuEntry displaced = null;
        if (occupant != null && !occupant.equals(entry.id())) {
            displaced = byId.remove(occupant);
        }
        return Optional.ofNullable(displaced);
    }

    public Optional<RcuEntry> remove(UUID id) {
        RcuEntry removed = byId.remove(id);
        if (removed != null) {
            byLocation.remove(removed.location(), id);
        }
        return Optional.ofNullable(removed);
    }

    /**
     * Records where a sublevel was last seen.
     *
     * @return whether the recorded chunk changed, so the caller knows when to save
     */
    public boolean rememberChunk(UUID sublevel, SublevelChunk chunk) {
        return !chunk.equals(lastChunks.put(sublevel, chunk));
    }

    public Optional<SublevelChunk> lastChunk(UUID sublevel) {
        return Optional.ofNullable(lastChunks.get(sublevel));
    }

    /** A snapshot of every recorded chunk, for saving. */
    public Map<UUID, SublevelChunk> lastChunks() {
        return Map.copyOf(lastChunks);
    }

    /**
     * Forgets the chunks of sublevels that no indexed RCU sits on any more.
     *
     * @return whether anything was forgotten
     */
    public boolean pruneChunks() {
        Set<UUID> used = byId.values().stream()
                .map(RcuEntry::sublevelId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        return lastChunks.keySet().retainAll(used);
    }

    public void clear() {
        byId.clear();
        byLocation.clear();
        lastChunks.clear();
        aliases.clear();
    }
}
