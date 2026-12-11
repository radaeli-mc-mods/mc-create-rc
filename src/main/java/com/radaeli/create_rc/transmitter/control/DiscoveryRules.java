package com.radaeli.create_rc.transmitter.control;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Discovery (C8): the pairs of the listening Redstone Links on the installation go to the free buttons in layout
 * order, and the player only organises them afterwards. Pairs the controller already has are skipped; what does not
 * fit is counted. Generic in the pair type, so it needs no Minecraft class. Pure.
 */
public final class DiscoveryRules {
    public record Assignment<F>(String buttonId, F pair) {
    }

    public record Result<F>(List<Assignment<F>> assignments, int alreadyBound, int notFit) {
        public int added() {
            return assignments.size();
        }
    }

    private DiscoveryRules() {
    }

    /**
     * @param found       the pairs the receivers listen to, any order; duplicates count once
     * @param alreadyHas  whether the controller already sends this pair on some slot
     * @param freeButtons the buttons without a pair, in layout order
     */
    public static <F> Result<F> assign(List<F> found, Predicate<F> alreadyHas, List<String> freeButtons) {
        Set<F> seen = new HashSet<>();
        List<Assignment<F>> assignments = new ArrayList<>();
        int already = 0;
        int notFit = 0;
        for (F pair : found) {
            if (!seen.add(pair)) {
                continue;
            }
            if (alreadyHas.test(pair)) {
                already++;
            } else if (assignments.size() < freeButtons.size()) {
                assignments.add(new Assignment<>(freeButtons.get(assignments.size()), pair));
            } else {
                notFit++;
            }
        }
        return new Result<>(assignments, already, notFit);
    }
}
