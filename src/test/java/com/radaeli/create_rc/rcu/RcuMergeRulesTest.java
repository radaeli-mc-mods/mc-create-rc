package com.radaeli.create_rc.rcu;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RcuMergeRulesTest {
    private static final UUID A = new UUID(0, 1);
    private static final UUID B = new UUID(0, 2);
    private static final UUID ONE = new UUID(1, 1);
    private static final UUID TWO = new UUID(1, 2);

    private static RcuMergeRules.Unit unit(UUID id, UUID origin) {
        return new RcuMergeRules.Unit(id, origin);
    }

    @Test
    void unitsFromTwoStructuresAreAMerge() {
        assertTrue(RcuMergeRules.isMerge(List.of(unit(A, ONE), unit(B, TWO))));
    }

    @Test
    void unitsThatCameTogetherAreNotAMerge() {
        // A split or an assembly carries both from the same structure.
        assertFalse(RcuMergeRules.isMerge(List.of(unit(A, ONE), unit(B, ONE))));
        assertFalse(RcuMergeRules.isMerge(List.of(unit(A, ONE))));
        assertFalse(RcuMergeRules.isMerge(List.of()));
    }

    @Test
    void theRollDecidesWhateverTheOrderTheBlocksMovedIn() {
        List<RcuMergeRules.Unit> forward = List.of(unit(A, ONE), unit(B, TWO));
        List<RcuMergeRules.Unit> backward = List.of(unit(B, TWO), unit(A, ONE));

        assertEquals(A, RcuMergeRules.survivor(forward, 0));
        assertEquals(A, RcuMergeRules.survivor(backward, 0));
        assertEquals(B, RcuMergeRules.survivor(forward, 1));
        assertEquals(B, RcuMergeRules.survivor(backward, 1));
        assertEquals(A, RcuMergeRules.survivor(forward, 2));
    }

    @Test
    void thereIsNoSurvivorOfNothing() {
        assertThrows(IllegalArgumentException.class, () -> RcuMergeRules.survivor(List.of(), 0));
    }
}
