package com.radaeli.create_rc.fpv;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FailureBudgetTest {
    @Test
    void theBudgetIsSpentByTheFirstFailureBeyondIt() {
        FailureBudget budget = new FailureBudget(2);

        assertFalse(budget.fail());
        assertFalse(budget.fail());
        assertTrue(budget.fail());
        assertTrue(budget.fail(), "a spent budget stays spent");
    }

    @Test
    void aSuccessForgivesTheFailuresBeforeIt() {
        FailureBudget budget = new FailureBudget(1);

        assertFalse(budget.fail());
        budget.reset();

        assertFalse(budget.fail());
        assertTrue(budget.fail());
    }

    @Test
    void noBudgetMeansTheFirstFailureEndsIt() {
        assertTrue(new FailureBudget(0).fail());
    }
}
