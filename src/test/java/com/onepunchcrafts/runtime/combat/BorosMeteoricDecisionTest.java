package com.onepunchcrafts.runtime.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BorosMeteoricDecisionTest {
    private static final double FULL = 703_000_000, LOW = 450_000_000;

    /** Twenty seconds of a fight: each second he deals `dealt` and takes `taken`. */
    private static BorosMeteoricDecision fight(double dealt, double taken) {
        var decision = new BorosMeteoricDecision();
        for (int s = 0; s < 20; s++) { decision.dealt(s * 20L, dealt); decision.taken(s * 20L, taken); }
        return decision;
    }

    @Test
    void againstSaitamaOnlyTheThresholdMatters() {
        var decision = new BorosMeteoricDecision();
        assertFalse(decision.wants(0, true, FULL, 1));
        assertTrue(decision.wants(0, true, BorosMeteoricDecision.LIFE_THRESHOLD, 1));
    }

    @Test
    void aboveTheThresholdHeHoldsBackEvenWhenLosing() {
        assertFalse(fight(1, 50_000_000).wants(19 * 20, false, FULL, 1e9));
    }

    @Test
    void belowTheThresholdHeBurstsOnlyWhenTheOpponentWouldOutlastHim() {
        // Losing: 120 M of opponent at 1 M/s is 120 s; 450 M of him at 10 M/s is 45 s.
        assertTrue(fight(1_000_000, 10_000_000).wants(19 * 20, false, LOW, 120_000_000));
        // Winning: 120 M at 10 M/s is 12 s; 450 M at 1 M/s is 450 s.
        assertFalse(fight(10_000_000, 1_000_000).wants(19 * 20, false, LOW, 120_000_000));
    }

    @Test
    void oneBlowDoesNotDecideTheFight() {
        var decision = new BorosMeteoricDecision();
        decision.taken(0, 400_000_000);
        assertFalse(decision.wants(5 * 20, false, LOW, 120_000_000), "only five seconds measured");
    }

    @Test
    void aNewOpponentStartsTheMeasureOver() {
        var decision = fight(1_000_000, 10_000_000);
        decision.reset();
        assertFalse(decision.wants(19 * 20, false, LOW, 120_000_000));
    }
}
