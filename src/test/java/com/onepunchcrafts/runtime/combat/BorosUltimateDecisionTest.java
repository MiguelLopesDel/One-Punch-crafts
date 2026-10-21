package com.onepunchcrafts.runtime.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BorosUltimateDecisionTest {
    private static final double HEALTH = BorosMitigationInterceptor.MAX_HEALTH;
    private static final double MINIMUM = 300_000_000;

    @Test
    void lowHealthWithEnergyToRebuildIsNoReasonToFire() {
        var decision = new BorosUltimateDecision();
        decision.regrew(0, BorosRegeneration.cost(HEALTH));
        assertFalse(decision.fire(20, 800_000_000, MINIMUM, HEALTH), "plenty of energy left to keep regrowing");
    }

    @Test
    void losingWithOneRebuildLeftBeforeTheMinimumFires() {
        var decision = new BorosUltimateDecision();
        decision.regrew(0, BorosRegeneration.cost(HEALTH));
        assertTrue(decision.fire(20, MINIMUM + 10_000_000, MINIMUM, HEALTH));
    }

    @Test
    void notLosingMeansNoCannonEvenNearTheMinimum() {
        var decision = new BorosUltimateDecision();
        assertFalse(decision.fire(20, MINIMUM + 10_000_000, MINIMUM, HEALTH), "nothing regrown: he is winning");
    }

    @Test
    void belowTheMinimumTheChanceIsGone() {
        var decision = new BorosUltimateDecision();
        decision.regrew(0, BorosRegeneration.cost(HEALTH));
        assertFalse(decision.fire(20, MINIMUM - 1, MINIMUM, HEALTH));
    }

    @Test
    void oldRegrowthIsForgotten() {
        var decision = new BorosUltimateDecision();
        decision.regrew(0, BorosRegeneration.cost(HEALTH));
        assertFalse(decision.losing(20 * (BorosUltimateDecision.MEMORY_SECONDS + 1), HEALTH));
    }
}
