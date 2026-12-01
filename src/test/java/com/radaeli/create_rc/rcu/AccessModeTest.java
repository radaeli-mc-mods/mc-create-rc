package com.radaeli.create_rc.rcu;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AccessModeTest {

    @Test
    void parsesKnownNamesIgnoringCase() {
        assertEquals(AccessMode.PUBLIC, AccessMode.fromSerializedName("PUBLIC"));
        assertEquals(AccessMode.SHARED, AccessMode.fromSerializedName("shared"));
        assertEquals(AccessMode.PRIVATE, AccessMode.fromSerializedName("Private"));
    }

    @Test
    void unknownOrMissingNamesFallBackToTheMostRestrictiveMode() {
        assertEquals(AccessMode.PRIVATE, AccessMode.fromSerializedName(""));
        assertEquals(AccessMode.PRIVATE, AccessMode.fromSerializedName("open"));
        assertEquals(AccessMode.PRIVATE, AccessMode.fromSerializedName(null));
    }
}
