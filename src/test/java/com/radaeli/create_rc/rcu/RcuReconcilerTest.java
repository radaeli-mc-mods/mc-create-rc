package com.radaeli.create_rc.rcu;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class RcuReconcilerTest {
    private static final RcuLocation HERE = new RcuLocation("minecraft:overworld", 4, 80, 4);
    private static final RcuLocation THERE = new RcuLocation("minecraft:overworld", 40, 80, 40);

    @Test
    void aBlockWithoutIdentityMintsOne() {
        assertEquals(RcuReconciler.Action.ASSIGN_NEW_ID,
                RcuReconciler.decide(null, Optional.empty(), HERE, false, false));
    }

    @Test
    void aKnownIdentityMissingFromTheIndexIsRegistered() {
        assertEquals(RcuReconciler.Action.REGISTER,
                RcuReconciler.decide(UUID.randomUUID(), Optional.empty(), HERE, false, false));
    }

    @Test
    void aBlockAtItsRecordedLocationIsConfirmed() {
        RcuEntry entry = entry(HERE);

        assertEquals(RcuReconciler.Action.CONFIRM,
                RcuReconciler.decide(entry.id(), Optional.of(entry), HERE, false, false));
    }

    @Test
    void anIdentityWhoseOldLocationIsEmptyHasMoved() {
        RcuEntry entry = entry(HERE);

        assertEquals(RcuReconciler.Action.RELOCATE,
                RcuReconciler.decide(entry.id(), Optional.of(entry), THERE, false, false));
    }

    @Test
    void anIdentityStillAliveAtItsOldLocationMeansACopy() {
        RcuEntry entry = entry(HERE);

        assertEquals(RcuReconciler.Action.REPLACE_COPIED_ID,
                RcuReconciler.decide(entry.id(), Optional.of(entry), THERE, true, false));
    }

    @Test
    void liveElsewhereIsIgnoredAtTheRecordedLocation() {
        RcuEntry entry = entry(HERE);

        assertEquals(RcuReconciler.Action.CONFIRM,
                RcuReconciler.decide(entry.id(), Optional.of(entry), HERE, true, false));
    }

    @Test
    void copyingABlockGivesTheCopyANewIdentityAndKeepsTheOriginal() {
        RcuIndex index = new RcuIndex();
        RcuEntry original = entry(HERE);
        index.put(original);

        RcuReconciler.Action action = RcuReconciler.decide(original.id(), index.find(original.id()), THERE, true, false);
        assertEquals(RcuReconciler.Action.REPLACE_COPIED_ID, action);
        UUID copyId = UUID.randomUUID();
        index.put(new RcuEntry(copyId, null, AccessMode.PUBLIC, Set.of(), THERE, null));

        assertEquals(original.id(), index.idAt(HERE).orElseThrow());
        assertEquals(copyId, index.idAt(THERE).orElseThrow());
        assertNotEquals(original.id(), copyId);
        assertEquals(2, index.size());
    }

    @Test
    void movingAnIdentityKeepsItsSingleEntry() {
        RcuIndex index = new RcuIndex();
        RcuEntry original = entry(HERE);
        index.put(original);

        assertEquals(RcuReconciler.Action.RELOCATE,
                RcuReconciler.decide(original.id(), index.find(original.id()), THERE, false, false));
        index.put(original.withLocation(THERE, UUID.randomUUID()));

        assertEquals(1, index.size());
        assertEquals(Optional.of(original.id()), index.idAt(THERE));
        assertEquals(Optional.empty(), index.idAt(HERE));
    }

    @Test
    void aBlockRetiredByAMergeIsLeftAlone() {
        UUID retired = UUID.randomUUID();

        assertEquals(RcuReconciler.Action.IGNORE_RETIRED,
                RcuReconciler.decide(retired, Optional.empty(), HERE, false, true));
        // Even somewhere it was never seen: it is never registered again.
        assertEquals(RcuReconciler.Action.IGNORE_RETIRED,
                RcuReconciler.decide(retired, Optional.empty(), THERE, true, true));
    }

    private static RcuEntry entry(RcuLocation location) {
        return new RcuEntry(UUID.randomUUID(), UUID.randomUUID(), AccessMode.PRIVATE, Set.of(), location, null);
    }
}
