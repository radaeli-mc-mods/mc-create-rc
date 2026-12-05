package com.radaeli.create_rc.rcu;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RcuIndexTest {
    private static final RcuLocation HERE = new RcuLocation("minecraft:overworld", 10, 64, -3);
    private static final RcuLocation ELSEWHERE = new RcuLocation("minecraft:the_nether", 0, 70, 0);

    @Test
    void storesEntryByIdentityAndLocation() {
        RcuIndex index = new RcuIndex();
        UUID id = UUID.randomUUID();
        RcuEntry entry = entry(id, HERE, null);

        assertTrue(index.put(entry).isEmpty());

        assertEquals(Optional.of(entry), index.find(id));
        assertEquals(Optional.of(id), index.idAt(HERE));
        assertEquals(1, index.size());
    }

    @Test
    void relocatingAnIdentityFreesTheOldLocation() {
        RcuIndex index = new RcuIndex();
        UUID id = UUID.randomUUID();
        index.put(entry(id, HERE, null));

        index.put(entry(id, ELSEWHERE, null));

        assertEquals(Optional.empty(), index.idAt(HERE));
        assertEquals(Optional.of(id), index.idAt(ELSEWHERE));
        assertEquals(1, index.size());
    }

    @Test
    void aStaleEntryAtTheSameLocationIsDisplaced() {
        RcuIndex index = new RcuIndex();
        UUID stale = UUID.randomUUID();
        UUID current = UUID.randomUUID();
        index.put(entry(stale, HERE, null));

        Optional<RcuEntry> displaced = index.put(entry(current, HERE, null));

        assertEquals(stale, displaced.orElseThrow().id());
        assertEquals(Optional.empty(), index.find(stale));
        assertEquals(Optional.of(current), index.idAt(HERE));
        assertEquals(1, index.size());
    }

    @Test
    void removingAnEntryFreesItsLocation() {
        RcuIndex index = new RcuIndex();
        UUID id = UUID.randomUUID();
        index.put(entry(id, HERE, null));

        assertTrue(index.remove(id).isPresent());

        assertEquals(Optional.empty(), index.idAt(HERE));
        assertEquals(Optional.empty(), index.find(id));
        assertTrue(index.remove(id).isEmpty());
    }

    @Test
    void entriesReturnsASnapshot() {
        RcuIndex index = new RcuIndex();
        index.put(entry(UUID.randomUUID(), HERE, null));

        index.entries().clear();

        assertEquals(1, index.entries().size());
    }

    @Test
    void sublevelLinkIsKeptWithTheEntry() {
        RcuIndex index = new RcuIndex();
        UUID id = UUID.randomUUID();
        UUID sublevel = UUID.randomUUID();
        RcuEntry entry = entry(id, HERE, null);
        index.put(entry);

        index.put(entry.withLocation(HERE, sublevel));

        assertSame(sublevel, index.find(id).orElseThrow().sublevelId());
    }

    @Test
    void clearEmptiesBothMaps() {
        RcuIndex index = new RcuIndex();
        index.put(entry(UUID.randomUUID(), HERE, null));

        index.clear();

        assertEquals(0, index.size());
        assertFalse(index.idAt(HERE).isPresent());
    }

    @Test
    void rememberChunkReportsWhetherTheRecordChanged() {
        RcuIndex index = new RcuIndex();
        UUID sublevel = UUID.randomUUID();
        SublevelChunk chunk = new SublevelChunk("minecraft:overworld", 3, -4);

        assertTrue(index.rememberChunk(sublevel, chunk));
        assertFalse(index.rememberChunk(sublevel, new SublevelChunk("minecraft:overworld", 3, -4)));
        assertTrue(index.rememberChunk(sublevel, new SublevelChunk("minecraft:overworld", 4, -4)));

        assertEquals(Optional.of(new SublevelChunk("minecraft:overworld", 4, -4)), index.lastChunk(sublevel));
        assertEquals(Optional.empty(), index.lastChunk(UUID.randomUUID()));
        assertEquals(1, index.lastChunks().size());
    }

    @Test
    void pruneChunksKeepsOnlySublevelsThatHoldAnIndexedRcu() {
        RcuIndex index = new RcuIndex();
        UUID used = UUID.randomUUID();
        UUID orphan = UUID.randomUUID();
        index.put(entry(UUID.randomUUID(), HERE, used));
        index.rememberChunk(used, new SublevelChunk("minecraft:overworld", 0, 0));
        index.rememberChunk(orphan, new SublevelChunk("minecraft:overworld", 1, 1));

        assertTrue(index.pruneChunks());

        assertTrue(index.lastChunk(used).isPresent());
        assertTrue(index.lastChunk(orphan).isEmpty());
        assertFalse(index.pruneChunks(), "nothing left to forget");
    }

    @Test
    void pruneChunksForgetsASublevelOnceItsRcuIsRemoved() {
        RcuIndex index = new RcuIndex();
        UUID sublevel = UUID.randomUUID();
        UUID rcu = UUID.randomUUID();
        index.put(entry(rcu, HERE, sublevel));
        index.rememberChunk(sublevel, new SublevelChunk("minecraft:overworld", 0, 0));

        index.remove(rcu);
        assertTrue(index.pruneChunks());

        assertTrue(index.lastChunks().isEmpty());
    }

    @Test
    void clearAlsoForgetsChunks() {
        RcuIndex index = new RcuIndex();
        index.rememberChunk(UUID.randomUUID(), new SublevelChunk("minecraft:overworld", 0, 0));

        index.clear();

        assertTrue(index.lastChunks().isEmpty());
    }

    private static RcuEntry entry(UUID id, RcuLocation location, UUID sublevel) {
        return new RcuEntry(id, null, AccessMode.PUBLIC, Set.of(), location, sublevel);
    }
}
