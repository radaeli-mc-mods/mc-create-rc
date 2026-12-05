package com.radaeli.create_rc.loading;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoadReferencesTest {
    private static final int PER_PLAYER = 2;
    private static final int GLOBAL = 3;
    private static final int GRACE = 100;

    private final LoadReferences references = new LoadReferences();
    private final UUID alice = UUID.randomUUID();
    private final UUID bob = UUID.randomUUID();
    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();

    private LoadReferences.Admission acquire(UUID holder, UUID player, UUID sublevel) {
        return references.acquire(holder, player, sublevel, PER_PLAYER, GLOBAL);
    }

    @Test
    void theFirstReferenceAcquiresAndTheNextOnesJoin() {
        UUID h1 = UUID.randomUUID();
        UUID h2 = UUID.randomUUID();

        assertEquals(LoadReferences.Admission.ACQUIRED, acquire(h1, alice, a));
        assertEquals(LoadReferences.Admission.JOINED, acquire(h2, bob, a));

        assertEquals(2, references.holderCount(a));
        assertEquals(Set.of(h1, h2), references.holdersOf(a));
        assertEquals(Set.of(a), references.sublevels());
        assertTrue(references.isRequested(a));
        assertEquals(Optional.of(a), references.sublevelOf(h1));
        assertEquals(2, references.holderTotal());
    }

    @Test
    void aHolderAcquiringTheSameSublevelAgainIsIdempotent() {
        UUID h = UUID.randomUUID();
        acquire(h, alice, a);

        assertEquals(LoadReferences.Admission.JOINED, acquire(h, alice, a));

        assertEquals(1, references.holderCount(a));
    }

    @Test
    void acquiringAnotherSublevelWithTheSameHolderThrows() {
        UUID h = UUID.randomUUID();
        acquire(h, alice, a);

        assertThrows(IllegalStateException.class, () -> acquire(h, alice, b));
    }

    @Test
    void theLimitPerPlayerCountsDistinctSublevels() {
        acquire(UUID.randomUUID(), alice, a);
        acquire(UUID.randomUUID(), alice, b);

        assertEquals(LoadReferences.Admission.PLAYER_LIMIT, acquire(UUID.randomUUID(), alice, c));
        assertFalse(references.isRequested(c));
        assertEquals(Set.of(a, b), references.referencedBy(alice));
        // Another player is unaffected.
        assertEquals(LoadReferences.Admission.ACQUIRED, acquire(UUID.randomUUID(), bob, c));
    }

    @Test
    void samePlayerWithTwoSessionsOnTheSameSublevelCountsOnce() {
        acquire(UUID.randomUUID(), alice, a);
        acquire(UUID.randomUUID(), alice, a);

        assertEquals(Set.of(a), references.referencedBy(alice));
        assertEquals(LoadReferences.Admission.ACQUIRED, acquire(UUID.randomUUID(), alice, b));
        assertEquals(LoadReferences.Admission.PLAYER_LIMIT, acquire(UUID.randomUUID(), alice, c));
    }

    @Test
    void joiningSomeoneElsesSublevelStillUsesOneOfThePlayersOwnSlots() {
        acquire(UUID.randomUUID(), bob, a);
        acquire(UUID.randomUUID(), bob, b);
        acquire(UUID.randomUUID(), alice, a);
        acquire(UUID.randomUUID(), alice, b);

        assertEquals(LoadReferences.Admission.PLAYER_LIMIT, acquire(UUID.randomUUID(), alice, c));
    }

    @Test
    void theGlobalLimitCountsEachSublevelOnceAndRefusesNewOnes() {
        acquire(UUID.randomUUID(), alice, a);
        acquire(UUID.randomUUID(), bob, a);
        acquire(UUID.randomUUID(), alice, b);
        UUID carol = UUID.randomUUID();
        acquire(UUID.randomUUID(), carol, c);

        assertEquals(3, references.sublevels().size());
        assertEquals(LoadReferences.Admission.GLOBAL_LIMIT, acquire(UUID.randomUUID(), bob, d));
        assertEquals(LoadReferences.Admission.JOINED, acquire(UUID.randomUUID(), bob, c),
                "an already requested sublevel does not need a new global slot");
    }

    @Test
    void admissionPredictsAcquireWithoutChangingAnything() {
        assertEquals(LoadReferences.Admission.ACQUIRED, references.admission(alice, a, PER_PLAYER, GLOBAL));
        assertEquals(0, references.sublevels().size());
        assertEquals(LoadReferences.Admission.PLAYER_LIMIT, references.admission(alice, a, 0, GLOBAL));
        assertEquals(LoadReferences.Admission.GLOBAL_LIMIT, references.admission(alice, a, PER_PLAYER, 0));
    }

    @Test
    void releasingTheLastHolderStartsTheGracePeriodAndKeepsTheSublevelCounted() {
        UUID h1 = UUID.randomUUID();
        UUID h2 = UUID.randomUUID();
        acquire(h1, alice, a);
        acquire(h2, bob, a);

        assertEquals(Optional.empty(), references.release(h1, 10, GRACE));
        assertFalse(references.inGrace(a));
        assertEquals(Optional.of(a), references.release(h2, 20, GRACE));

        assertTrue(references.inGrace(a));
        assertTrue(references.isRequested(a));
        assertEquals(0, references.holderCount(a));
        assertTrue(references.referencedBy(bob).isEmpty(), "grace does not count against the player");
    }

    @Test
    void aSublevelInGraceStillCountsAgainstTheGlobalLimit() {
        UUID h = UUID.randomUUID();
        acquire(h, alice, a);
        acquire(UUID.randomUUID(), bob, b);
        acquire(UUID.randomUUID(), bob, c);
        references.release(h, 0, GRACE);

        assertEquals(LoadReferences.Admission.GLOBAL_LIMIT, acquire(UUID.randomUUID(), alice, d));
    }

    @Test
    void graceExpiresAtExactlyItsDeadline() {
        UUID h = UUID.randomUUID();
        acquire(h, alice, a);
        references.release(h, 50, GRACE);

        assertEquals(List.of(), references.expire(50 + GRACE - 1));
        assertTrue(references.isRequested(a));
        assertEquals(List.of(a), references.expire(50 + GRACE));
        assertFalse(references.isRequested(a));
        assertEquals(List.of(), references.expire(50 + GRACE + 1));
    }

    @Test
    void expireNeverTouchesASublevelWithHolders() {
        acquire(UUID.randomUUID(), alice, a);

        assertEquals(List.of(), references.expire(Long.MAX_VALUE));
        assertTrue(references.isRequested(a));
    }

    @Test
    void joiningDuringGraceCancelsTheRelease() {
        UUID h1 = UUID.randomUUID();
        acquire(h1, alice, a);
        references.release(h1, 0, GRACE);

        assertEquals(LoadReferences.Admission.JOINED, acquire(UUID.randomUUID(), bob, a));

        assertFalse(references.inGrace(a));
        assertEquals(List.of(), references.expire(GRACE + 1000));
        assertTrue(references.isRequested(a));
    }

    @Test
    void aZeroGraceExpiresOnTheSameTick() {
        UUID h = UUID.randomUUID();
        acquire(h, alice, a);
        references.release(h, 7, 0);

        assertEquals(List.of(a), references.expire(7));
    }

    @Test
    void releaseIsIdempotentAndIgnoresUnknownHolders() {
        UUID h = UUID.randomUUID();
        acquire(h, alice, a);

        assertEquals(Optional.of(a), references.release(h, 0, GRACE));
        assertEquals(Optional.empty(), references.release(h, 5, GRACE));
        assertEquals(Optional.empty(), references.release(UUID.randomUUID(), 5, GRACE));

        assertEquals(List.of(a), references.expire(GRACE), "the second release did not push the deadline");
    }

    @Test
    void movingAHolderStartsGraceOnTheOldSublevelWithoutAQuotaCheck() {
        UUID h = UUID.randomUUID();
        acquire(h, alice, a);
        acquire(UUID.randomUUID(), alice, b);
        // The player is at the limit, yet the installation changed sublevel by itself.

        assertEquals(Optional.of(a), references.move(h, c, 10, GRACE));

        assertEquals(Optional.of(c), references.sublevelOf(h));
        assertTrue(references.inGrace(a));
        assertEquals(1, references.holderCount(c));
        assertEquals(Set.of(b, c), references.referencedBy(alice));
    }

    @Test
    void movingToTheSameSublevelOrWithoutAHolderDoesNothing() {
        UUID h = UUID.randomUUID();
        acquire(h, alice, a);

        assertEquals(Optional.empty(), references.move(h, a, 0, GRACE));
        assertEquals(Optional.empty(), references.move(UUID.randomUUID(), b, 0, GRACE));

        assertEquals(1, references.holderCount(a));
        assertFalse(references.isRequested(b));
    }

    @Test
    void movingOneOfSeveralHoldersDoesNotStartGrace() {
        UUID h1 = UUID.randomUUID();
        acquire(h1, alice, a);
        acquire(UUID.randomUUID(), bob, a);

        assertEquals(Optional.empty(), references.move(h1, b, 0, GRACE));

        assertFalse(references.inGrace(a));
        assertEquals(1, references.holderCount(a));
    }

    @Test
    void dropRemovesTheSublevelAndReturnsItsHolders() {
        UUID h1 = UUID.randomUUID();
        UUID h2 = UUID.randomUUID();
        acquire(h1, alice, a);
        acquire(h2, bob, a);

        assertEquals(Set.of(h1, h2), references.drop(a));

        assertFalse(references.isRequested(a));
        assertEquals(Optional.empty(), references.sublevelOf(h1));
        assertEquals(0, references.holderTotal());
        assertEquals(Set.of(), references.drop(a));
    }

    @Test
    void clearForgetsEverything() {
        acquire(UUID.randomUUID(), alice, a);

        references.clear();

        assertTrue(references.sublevels().isEmpty());
        assertEquals(0, references.holderTotal());
    }
}
