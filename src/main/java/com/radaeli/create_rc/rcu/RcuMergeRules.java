package com.radaeli.create_rc.rcu;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Decides whether RCUs that ended up on one sublevel got there by a merge (PRD 7.4), and which one stays. Pure
 * rules, free of game types.
 *
 * <p>A merge is the union of structures that each had an RCU. Two RCUs placed on one vehicle, or carried together
 * by a split or an assembly, share an origin and are left alone.
 */
public final class RcuMergeRules {

    /**
     * One RCU now on the destination sublevel.
     *
     * @param id     its identity
     * @param origin the sublevel it was on before: the destination itself for one that was already there
     */
    public record Unit(UUID id, UUID origin) {
        public Unit {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(origin, "origin");
        }
    }

    private RcuMergeRules() {
    }

    /** Whether {@code units} come from at least two different sublevels. */
    public static boolean isMerge(Collection<Unit> units) {
        Set<UUID> origins = new HashSet<>();
        units.forEach(unit -> origins.add(unit.origin()));
        return origins.size() > 1;
    }

    /**
     * The effective unit after a merge. The candidates are sorted before drawing, so that the draw alone decides
     * and not the order in which the blocks happened to move.
     *
     * @param roll any non-negative number drawn at random by the caller
     */
    public static UUID survivor(Collection<Unit> units, int roll) {
        if (units.isEmpty()) {
            throw new IllegalArgumentException("no unit to choose from");
        }
        List<UUID> candidates = new ArrayList<>(units.stream().map(Unit::id).distinct().toList());
        candidates.sort(null);
        return candidates.get(Math.floorMod(roll, candidates.size()));
    }
}
