package com.radaeli.create_rc.control;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RemoteInputBookTest {
    private static final UUID PILOT = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();

    @Test
    void anInputIsReportedAsChangedOnlyWhenItsStrengthChanges() {
        RemoteInputBook<String> book = new RemoteInputBook<>();
        book.open(PILOT);

        assertTrue(book.accept(PILOT, "red", 7, 0));
        assertFalse(book.accept(PILOT, "red", 7, 1), "same strength, nothing to recompute");
        assertTrue(book.accept(PILOT, "red", 15, 2));
        assertEquals(15, book.strongest(PILOT, "red"));
    }

    @Test
    void strengthIsClampedToTheRedstoneRange() {
        RemoteInputBook<String> book = new RemoteInputBook<>();
        book.open(PILOT);

        book.accept(PILOT, "red", 99, 0);
        assertEquals(RemoteInputBook.MAX_STRENGTH, book.strongest(PILOT, "red"));

        book.accept(PILOT, "red", -4, 1);
        assertEquals(0, book.strongest(PILOT, "red"));
        assertEquals(0, book.size());
    }

    @Test
    void zeroRemovesTheInputAtOnceAndReportsItOnlyWhenItExisted() {
        RemoteInputBook<String> book = new RemoteInputBook<>();
        book.open(PILOT);

        assertFalse(book.accept(PILOT, "red", 0, 0), "nothing was there to remove");
        book.accept(PILOT, "red", 5, 0);
        assertTrue(book.accept(PILOT, "red", 0, 1));
        assertTrue(book.keys(PILOT).isEmpty());
    }

    @Test
    void anInputExpiresUnlessItIsRefreshed() {
        RemoteInputBook<String> book = new RemoteInputBook<>();
        book.open(PILOT);
        book.accept(PILOT, "red", 5, 0);

        assertTrue(book.expire(RemoteInputBook.TIMEOUT_TICKS - 1).isEmpty());

        book.accept(PILOT, "red", 5, 20);
        assertTrue(book.expire(RemoteInputBook.TIMEOUT_TICKS).isEmpty(), "refreshed at 20, so alive until 50");

        assertEquals(Map.of(PILOT, Set.of("red")), book.expire(20 + RemoteInputBook.TIMEOUT_TICKS));
        assertEquals(0, book.size());
    }

    @Test
    void sessionsNeverOverwriteEachOthersInputs() {
        RemoteInputBook<String> book = new RemoteInputBook<>();
        book.open(PILOT);
        book.open(OTHER);
        book.accept(PILOT, "red", 4, 0);
        book.accept(OTHER, "red", 9, 0);

        assertEquals(4, book.strongest(PILOT, "red"));
        assertEquals(9, book.strongest(OTHER, "red"));
    }

    @Test
    void closingASessionDropsOnlyItsOwnInputs() {
        RemoteInputBook<String> book = new RemoteInputBook<>();
        book.open(PILOT);
        book.open(OTHER);
        book.accept(PILOT, "red", 4, 0);
        book.accept(PILOT, "blue", 6, 0);
        book.accept(OTHER, "red", 9, 0);

        assertEquals(Set.of("red", "blue"), book.close(PILOT));
        assertEquals(9, book.strongest(OTHER, "red"));
        assertEquals(1, book.size());
    }

    @Test
    void anUnknownSessionRecordsNothing() {
        RemoteInputBook<String> book = new RemoteInputBook<>();

        assertFalse(book.accept(PILOT, "red", 5, 0));
        assertEquals(0, book.size());
        assertEquals(0, book.strongest(PILOT, "red"));
        assertTrue(book.close(PILOT).isEmpty());
    }

    @Test
    void reopeningASessionKeepsItsInputs() {
        RemoteInputBook<String> book = new RemoteInputBook<>();
        book.open(PILOT);
        book.accept(PILOT, "red", 5, 0);

        book.open(PILOT);

        assertEquals(5, book.strongest(PILOT, "red"));
    }

    @Test
    void expiryReportsOnlyTheSessionsThatLostAnInput() {
        RemoteInputBook<String> book = new RemoteInputBook<>();
        book.open(PILOT);
        book.open(OTHER);
        book.accept(PILOT, "red", 5, 0);
        book.accept(OTHER, "red", 5, 25);

        assertEquals(Map.of(PILOT, Set.of("red")), book.expire(RemoteInputBook.TIMEOUT_TICKS));
        assertEquals(5, book.strongest(OTHER, "red"));
    }
}
