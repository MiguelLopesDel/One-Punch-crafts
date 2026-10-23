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

    @Test
    void againstSaitamaTheCannonWaitsForMeteoricBurstToHaveFailed() {
        double min = 300_000_000, full = 1_000_000_000;
        int burst = BorosUltimateDecision.BURST_BEFORE_CANNON;
        assertFalse(BorosUltimateDecision.allOut(0, false, 0, full, min), "armored: not at first sight");
        assertFalse(BorosUltimateDecision.allOut(1, false, 0, full, min), "released: Meteoric Burst comes first");
        assertFalse(BorosUltimateDecision.allOut(2, false, burst - 1, full, min), "the burst is given its chance");
        assertTrue(BorosUltimateDecision.allOut(2, false, burst, full, min));
        assertFalse(BorosUltimateDecision.allOut(2, true, burst, full, min), "once");
        assertFalse(BorosUltimateDecision.allOut(2, false, burst, min - 1, min), "not without the energy");
    }
}
