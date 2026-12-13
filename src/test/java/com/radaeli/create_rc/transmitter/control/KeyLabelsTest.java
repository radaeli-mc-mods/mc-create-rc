package com.radaeli.create_rc.transmitter.control;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KeyLabelsTest {
    @Test
    void longKeyNamesHaveFixedAbbreviations() {
        assertEquals("SPC", KeyLabels.shortName(KeyRef.key(GlfwKeys.SPACE), "Space"));
        assertEquals("LSH", KeyLabels.shortName(KeyRef.key(GlfwKeys.LEFT_SHIFT), "Left Shift"));
        assertEquals("F5", KeyLabels.shortName(KeyRef.key(294), "F5"));
        assertEquals("N7", KeyLabels.shortName(KeyRef.key(327), "Keypad 7"));
    }

    @Test
    void mouseButtonsAreNamedByTheirButton() {
        assertEquals("LMB", KeyLabels.shortName(KeyRef.mouse(0), "Left Button"));
        assertEquals("M4", KeyLabels.shortName(KeyRef.mouse(3), "Button 4"));
    }

    @Test
    void otherKeysKeepTheirNameCutToFit() {
        assertEquals("W", KeyLabels.shortName(KeyRef.key(GlfwKeys.W), "w"));
        assertEquals("WOR", KeyLabels.shortName(new KeyRef(KeyRef.SCANCODE, 90), "World 1"));
        assertEquals("", KeyLabels.shortName(KeyRef.NONE, "-"));
    }

    @Test
    void anAxisOnTheMouseShowsTheMotionThatPushesIt() {
        AxisSource vertical = AxisSource.of(AxisSource.Kind.MOUSE_Y.ordinal(), 0);
        assertEquals("M↑", KeyLabels.sourceName(vertical, true));
        assertEquals("M↓", KeyLabels.sourceName(vertical, false));
        assertEquals("", KeyLabels.sourceName(AxisSource.KEYS, true));
    }
}
