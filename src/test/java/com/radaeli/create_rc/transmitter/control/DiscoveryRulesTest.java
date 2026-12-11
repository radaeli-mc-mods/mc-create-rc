package com.radaeli.create_rc.transmitter.control;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class DiscoveryRulesTest {
    @Test
    void foundPairsTakeTheFreeButtonsInOrder() {
        DiscoveryRules.Result<String> result = DiscoveryRules.assign(List.of("x", "y"), p -> false, List.of("w", "a", "s"));
        assertEquals(2, result.added());
        assertEquals("w", result.assignments().get(0).buttonId());
        assertEquals("a", result.assignments().get(1).buttonId());
        assertEquals(0, result.notFit());
    }

    @Test
    void aPairAlreadyOnTheControllerIsNotAddedAgain() {
        DiscoveryRules.Result<String> result = DiscoveryRules.assign(List.of("x", "y"), Set.of("x")::contains,
                List.of("w"));
        assertEquals(1, result.alreadyBound());
        assertEquals("y", result.assignments().get(0).pair());
    }

    @Test
    void duplicatesCountOnceAndWhatDoesNotFitIsReported() {
        DiscoveryRules.Result<String> result = DiscoveryRules.assign(List.of("x", "x", "y", "z"), p -> false,
                List.of("w"));
        assertEquals(1, result.added());
        assertEquals(2, result.notFit());
    }
}
