package com.radaeli.create_rc.rcu;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RcuNameTest {
    @Test
    void aNameIsOneShortCleanLine() {
        assertEquals("Falcon", RcuName.clean("  Falcon "));
        assertEquals("Falcon 2", RcuName.clean("Falcon \t\n  2"));
        assertEquals("cFalcon", RcuName.clean("\u00a7cFal\u0007con"));
        assertEquals("", RcuName.clean("   "));
        assertEquals("", RcuName.clean(null));
    }

    @Test
    void aLongNameIsCutWithoutBreakingACharacter() {
        assertEquals("a".repeat(RcuName.MAX_LENGTH), RcuName.clean("a".repeat(40)));
        String rocket = new String(Character.toChars(0x1F680));
        assertEquals("a".repeat(RcuName.MAX_LENGTH - 1), RcuName.clean("a".repeat(RcuName.MAX_LENGTH - 1) + rocket));
    }
}
