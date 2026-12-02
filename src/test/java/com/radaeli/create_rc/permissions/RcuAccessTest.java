package com.radaeli.create_rc.permissions;

import com.radaeli.create_rc.rcu.AccessMode;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RcuAccessTest {
    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID GUEST = UUID.randomUUID();
    private static final UUID STRANGER = UUID.randomUUID();
    private static final Set<UUID> GUEST_LIST = Set.of(GUEST);

    @Test
    void publicAcceptsEveryPlayer() {
        assertTrue(RcuAccess.mayUse(AccessMode.PUBLIC, OWNER, Set.of(), STRANGER));
    }

    @Test
    void privateAcceptsOnlyTheOwnerEvenWhenAPlayerIsListed() {
        assertTrue(RcuAccess.mayUse(AccessMode.PRIVATE, OWNER, GUEST_LIST, OWNER));
        assertFalse(RcuAccess.mayUse(AccessMode.PRIVATE, OWNER, GUEST_LIST, GUEST));
        assertFalse(RcuAccess.mayUse(AccessMode.PRIVATE, OWNER, GUEST_LIST, STRANGER));
    }

    @Test
    void sharedAcceptsTheOwnerAndTheListedPlayers() {
        assertTrue(RcuAccess.mayUse(AccessMode.SHARED, OWNER, GUEST_LIST, OWNER));
        assertTrue(RcuAccess.mayUse(AccessMode.SHARED, OWNER, GUEST_LIST, GUEST));
        assertFalse(RcuAccess.mayUse(AccessMode.SHARED, OWNER, GUEST_LIST, STRANGER));
    }

    @Test
    void anOwnerlessPrivateInstallationIsUsableByNobodyButOperatorsConfigureIt() {
        assertFalse(RcuAccess.mayUse(AccessMode.PRIVATE, null, Set.of(), STRANGER));
        assertFalse(RcuAccess.mayConfigure(null, STRANGER, false));
        assertTrue(RcuAccess.mayConfigure(null, STRANGER, true));
    }

    @Test
    void onlyTheOwnerOrAnOperatorConfigures() {
        assertTrue(RcuAccess.mayConfigure(OWNER, OWNER, false));
        assertFalse(RcuAccess.mayConfigure(OWNER, GUEST, false));
        assertFalse(RcuAccess.mayConfigure(OWNER, STRANGER, false));
        assertTrue(RcuAccess.mayConfigure(OWNER, STRANGER, true));
    }
}
