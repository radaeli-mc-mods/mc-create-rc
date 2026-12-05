package com.radaeli.create_rc.loading;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Who keeps which sublevel loaded (PRD 8.4). A holder is a session; a sublevel stays requested while at
 * least one holder references it, and for a grace period after the last one leaves.
 *
 * <p>Quotas (plan D08, proposed semantics):
 * <ul>
 *     <li>Global: each requested sublevel counts once, however many sessions, players or RCUs use it.
 *     A sublevel still in its grace period counts, because it is still loaded.</li>
 *     <li>Per player: the distinct sublevels referenced by that player's sessions. Two sessions of one player
 *     on the same sublevel (pilot and FPV, or two RCUs of the same vehicle) count once. A player joining a
 *     sublevel that someone else already loads still uses one of their own slots.</li>
 * </ul>
 *
 * <p>Pure bookkeeping, free of game types. Not thread-safe: the server thread is the only caller.
 */
public final class LoadReferences {
    /** The answer to a request for a reference. */
    public enum Admission {
        /** The sublevel was not requested before; it now is. */
        ACQUIRED,
        /** The sublevel was already requested (by someone, or in its grace period); one more holder. */
        JOINED,
        /** The player already references as many distinct sublevels as allowed. */
        PLAYER_LIMIT,
        /** As many sublevels as allowed are already requested on the server. */
        GLOBAL_LIMIT;

        public boolean admitted() {
            return this == ACQUIRED || this == JOINED;
        }
    }

    private record Holding(UUID player, UUID sublevel) {
    }

    private static final class Entry {
        private final Set<UUID> holders = new HashSet<>();
        /** Tick at which the grace period ends, or {@code -1} while the sublevel has holders. */
        private long releaseAt = -1;
    }

    private final Map<UUID, Holding> byHolder = new LinkedHashMap<>();
    private final Map<UUID, Entry> bySublevel = new LinkedHashMap<>();

    /** What {@link #acquire} would answer, without changing anything. */
    public Admission admission(UUID player, UUID sublevel, int perPlayerLimit, int globalLimit) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(sublevel, "sublevel");
        boolean known = bySublevel.containsKey(sublevel);
        if (!referencedBy(player).contains(sublevel) && referencedBy(player).size() >= perPlayerLimit) {
            return Admission.PLAYER_LIMIT;
        }
        if (known) {
            return Admission.JOINED;
        }
        return bySublevel.size() >= globalLimit ? Admission.GLOBAL_LIMIT : Admission.ACQUIRED;
    }

    /**
     * Adds {@code holder} as a reference to {@code sublevel} when the quotas allow it. A holder references one
     * sublevel at a time; to change it, use {@link #move}.
     *
     * @throws IllegalStateException when the holder already references another sublevel
     */
    public Admission acquire(UUID holder, UUID player, UUID sublevel, int perPlayerLimit, int globalLimit) {
        Objects.requireNonNull(holder, "holder");
        Holding current = byHolder.get(holder);
        if (current != null) {
            if (current.sublevel().equals(sublevel)) {
                return Admission.JOINED;
            }
            throw new IllegalStateException("holder " + holder + " already references " + current.sublevel());
        }
        Admission admission = admission(player, sublevel, perPlayerLimit, globalLimit);
        if (!admission.admitted()) {
            return admission;
        }
        attach(holder, new Holding(player, sublevel));
        return admission;
    }

    /**
     * Moves a holder to another sublevel without a quota check. Used when the installation itself changes
     * sublevel (split or merge): the session did not ask for anything new.
     *
     * @return the sublevel left without holders, which now starts its grace period
     */
    public Optional<UUID> move(UUID holder, UUID sublevel, long now, int graceTicks) {
        Holding current = byHolder.get(holder);
        if (current == null || current.sublevel().equals(sublevel)) {
            return Optional.empty();
        }
        Optional<UUID> idle = detach(holder, current, now, graceTicks);
        attach(holder, new Holding(current.player(), sublevel));
        return idle;
    }

    /**
     * Removes a holder. When it was the last one of its sublevel, the grace period starts.
     *
     * @return the sublevel left without holders, if any
     */
    public Optional<UUID> release(UUID holder, long now, int graceTicks) {
        Holding current = byHolder.get(holder);
        return current == null ? Optional.empty() : detach(holder, current, now, graceTicks);
    }

    /** Removes and returns the sublevels whose grace period has ended. */
    public List<UUID> expire(long now) {
        List<UUID> expired = bySublevel.entrySet().stream()
                .filter(e -> e.getValue().holders.isEmpty() && e.getValue().releaseAt <= now)
                .map(Map.Entry::getKey)
                .toList();
        expired.forEach(bySublevel::remove);
        return expired;
    }

    /** Removes a sublevel and all of its holders at once, for example when it was destroyed. */
    public Set<UUID> drop(UUID sublevel) {
        Entry entry = bySublevel.remove(sublevel);
        if (entry == null) {
            return Set.of();
        }
        entry.holders.forEach(byHolder::remove);
        return Set.copyOf(entry.holders);
    }

    public Optional<UUID> sublevelOf(UUID holder) {
        Holding holding = byHolder.get(holder);
        return holding == null ? Optional.empty() : Optional.of(holding.sublevel());
    }

    /** Sublevels that are requested, including those in their grace period. */
    public Set<UUID> sublevels() {
        return Set.copyOf(bySublevel.keySet());
    }

    public boolean isRequested(UUID sublevel) {
        return bySublevel.containsKey(sublevel);
    }

    public int holderCount(UUID sublevel) {
        Entry entry = bySublevel.get(sublevel);
        return entry == null ? 0 : entry.holders.size();
    }

    public Set<UUID> holdersOf(UUID sublevel) {
        Entry entry = bySublevel.get(sublevel);
        return entry == null ? Set.of() : Set.copyOf(entry.holders);
    }

    /** Whether the sublevel is waiting out its grace period. */
    public boolean inGrace(UUID sublevel) {
        Entry entry = bySublevel.get(sublevel);
        return entry != null && entry.holders.isEmpty();
    }

    /** The distinct sublevels the player's holders reference. Grace periods do not count. */
    public Set<UUID> referencedBy(UUID player) {
        Set<UUID> result = new HashSet<>();
        for (Holding holding : byHolder.values()) {
            if (holding.player().equals(player)) {
                result.add(holding.sublevel());
            }
        }
        return result;
    }

    public int holderTotal() {
        return byHolder.size();
    }

    public void clear() {
        byHolder.clear();
        bySublevel.clear();
    }

    private void attach(UUID holder, Holding holding) {
        byHolder.put(holder, holding);
        Entry entry = bySublevel.computeIfAbsent(holding.sublevel(), id -> new Entry());
        entry.holders.add(holder);
        entry.releaseAt = -1;
    }

    private Optional<UUID> detach(UUID holder, Holding holding, long now, int graceTicks) {
        byHolder.remove(holder);
        Entry entry = bySublevel.get(holding.sublevel());
        if (entry == null || !entry.holders.remove(holder) || !entry.holders.isEmpty()) {
            return Optional.empty();
        }
        entry.releaseAt = now + graceTicks;
        return Optional.of(holding.sublevel());
    }
}
