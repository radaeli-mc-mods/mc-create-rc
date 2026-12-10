package com.radaeli.create_rc.rcu;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RcuAliasTest {
    private static final RcuLocation HERE = new RcuLocation("minecraft:overworld", 4, 80, 4);
    private static final RcuLocation THERE = new RcuLocation("minecraft:overworld", 40, 80, 40);

    @Test
    void anIdentityThatWasNeverMergedStandsForItself() {
        RcuIndex index = new RcuIndex();
        UUID id = UUID.randomUUID();

        assertEquals(id, index.resolve(id));
        assertFalse(index.isRetired(id));
    }

    @Test
    void retiringRemovesTheEntryAndRedirectsToTheSurvivor() {
        RcuIndex index = new RcuIndex();
        RcuEntry survivor = entry(HERE);
        RcuEntry retired = entry(THERE);
        index.put(survivor);
        index.put(retired);

        assertTrue(index.retire(retired.id(), survivor.id()));

        assertEquals(survivor.id(), index.resolve(retired.id()));
        assertTrue(index.isRetired(retired.id()));
        assertTrue(index.find(retired.id()).isEmpty());
        assertTrue(index.idAt(THERE).isEmpty());
        assertEquals(1, index.size());
    }

    @Test
    void aSecondMergeCarriesTheEarlierAliasesAlong() {
        RcuIndex index = new RcuIndex();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        UUID third = UUID.randomUUID();

        index.retire(first, second);
        index.retire(second, third);

        assertEquals(third, index.resolve(first));
        assertEquals(third, index.resolve(second));
        assertEquals(Map.of(first, second, second, third), index.aliases());
    }

    @Test
    void anAliasNeverLoopsBackOnItself() {
        RcuIndex index = new RcuIndex();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        assertFalse(index.retire(first, first));
        assertTrue(index.retire(first, second));
        assertFalse(index.retire(second, first), "the survivor cannot be retired in favour of what it replaced");
        assertEquals(second, index.resolve(first));
    }

    @Test
    void retiringTheSameTwiceChangesNothing() {
        RcuIndex index = new RcuIndex();
        UUID retired = UUID.randomUUID();
        UUID survivor = UUID.randomUUID();

        assertTrue(index.retire(retired, survivor));
        assertFalse(index.retire(retired, survivor));
        assertEquals(1, index.aliases().size());
    }

    @Test
    void clearingTheIndexForgetsTheAliases() {
        RcuIndex index = new RcuIndex();
        index.retire(UUID.randomUUID(), UUID.randomUUID());

        index.clear();

        assertTrue(index.aliases().isEmpty());
    }

    private static RcuEntry entry(RcuLocation location) {
        return new RcuEntry(UUID.randomUUID(), UUID.randomUUID(), AccessMode.PUBLIC, Set.of(), location, null);
    }
}
