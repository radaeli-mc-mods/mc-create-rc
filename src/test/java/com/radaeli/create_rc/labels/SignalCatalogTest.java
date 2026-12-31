package com.radaeli.create_rc.labels;

import com.radaeli.create_rc.labels.SignalCatalog.Entry;
import com.radaeli.create_rc.labels.SignalCatalog.Found;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SignalCatalogTest {
    private static Found<String> link(String signal, String label, boolean aboard) {
        return new Found<>(signal, label, "", aboard);
    }

    @Test
    void labelsComeFirstInOrderAndUnlabelledSignalsLast() {
        assertEquals(List.of("ailerons", "Brakes", "wheels", ""), SignalCatalog.of(List.of(
                link("a", "", true), link("b", "wheels", false), link("c", "Brakes", true), link("d", "ailerons", false)))
                .stream().map(Entry::label).toList());
    }

    @Test
    void linksOfOneSignalAndLabelAreOneEntry() {
        assertEquals(List.of(new Entry<>("a", "Lights", List.of(), 2, true)), SignalCatalog.of(List.of(
                link("a", "Lights", false), link("a", "Lights", true))));
    }

    @Test
    void aSignalSomeoneLabelledIsNotUnlabelledToo() {
        assertEquals(List.of(new Entry<>("a", "Lights", List.of(), 1, true)), SignalCatalog.of(List.of(
                link("a", "", true), link("a", "Lights", true), link("a", "", true))));
    }

    @Test
    void aSignalWithoutALabelTellsEachBlockItsLinksAreOnOnce() {
        assertEquals(List.of(new Entry<>("a", "", List.of("oak", "stone"), 4, true)), SignalCatalog.of(List.of(
                new Found<>("a", "", "stone", false), new Found<>("a", "", "oak", true), new Found<>("a", "", "stone", true),
                new Found<>("a", "", "", true))));
    }

    @Test
    void twoLabelsForOneSignalAreBothOffered() {
        assertEquals(List.of("Left", "Right"), SignalCatalog.of(List.of(
                link("a", "Right", true), link("a", "Left", true))).stream().map(Entry::label).toList());
    }

    @Test
    void theVehiclesOwnSignalComesFirstOnATie() {
        assertEquals(List.of("b", "a"), SignalCatalog.of(List.of(
                link("a", "Lights", false), link("b", "Lights", true))).stream().map(Entry::signal).toList());
    }

    @Test
    void labelsAreShortAndOnOneLine() {
        assertEquals("Landing gear", SignalLabel.clean("  Landing\n gear "));
        assertEquals(SignalLabel.MAX_LENGTH, SignalLabel.clean("x".repeat(80)).length());
        assertEquals("", SignalLabel.clean("   "));
    }
}
