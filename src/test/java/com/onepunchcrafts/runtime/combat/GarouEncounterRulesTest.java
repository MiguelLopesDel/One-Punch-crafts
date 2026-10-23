package com.onepunchcrafts.runtime.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GarouEncounterRulesTest {
    private static final long NEVER = Long.MIN_VALUE / 2;

    @Test
    void theFightLastsAMinuteAfterTheLastBlowEitherWay() {
        assertFalse(GarouEncounterRules.over(1000 + 1200, 1000, 10));
        assertTrue(GarouEncounterRules.over(1000 + 1201, 1000, 10));
    }

    @Test
    void theFightEndsWhenTheOpponentLeavesA100BlockDiameter() {
        assertFalse(GarouEncounterRules.over(0, 0, 50));
        assertTrue(GarouEncounterRules.over(0, 0, 50.5));
        assertTrue(GarouEncounterRules.over(0, 0, Double.NaN));
    }

    @Test
    void aBlowCountsOnceTheOpponentStruckWithinTheLastMinute() {
        assertTrue(GarouEncounterRules.counts(2000, 0, 2000 - 1200, NEVER), "struck a minute ago");
        assertFalse(GarouEncounterRules.counts(2000, 0, 2000 - 1201, NEVER), "struck longer ago");
        assertFalse(GarouEncounterRules.counts(2000, 0, NEVER, NEVER), "never struck");
    }

    @Test
    void theFirstTwoSecondsAndBlowsInQuickSuccessionDoNotCount() {
        assertFalse(GarouEncounterRules.counts(39, 0, 10, NEVER));
        assertTrue(GarouEncounterRules.counts(40, 0, 10, NEVER));
        assertFalse(GarouEncounterRules.counts(50, 0, 10, 40));
        assertTrue(GarouEncounterRules.counts(52, 0, 10, 40));
    }
}
