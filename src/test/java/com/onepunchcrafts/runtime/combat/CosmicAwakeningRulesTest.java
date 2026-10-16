package com.onepunchcrafts.runtime.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CosmicAwakeningRulesTest {
    @Test
    void tenMinutesOfFightingSaitamaAwakensTheForm() {
        assertFalse(CosmicAwakeningRules.fightWon(1000, 1000 + 12_000 - 1));
        assertTrue(CosmicAwakeningRules.fightWon(1000, 1000 + 12_000));
        assertEquals(9, CosmicAwakeningRules.minutes(0, 12_000 - 1));
        assertEquals(10, CosmicAwakeningRules.minutes(0, 40_000));
    }

    @Test
    void aFightEndsWhenNoBlowIsTradedForHalfAMinute() {
        assertTrue(CosmicAwakeningRules.fightContinues(500, 500 + 600));
        assertFalse(CosmicAwakeningRules.fightContinues(500, 500 + 601));
    }

    @Test
    void theChanceIsRolledOnlyWhenLifeFallsBelowEightPercent() {
        assertTrue(CosmicAwakeningRules.fellBelowLow(0.30, 0.05));
        assertTrue(CosmicAwakeningRules.fellBelowLow(0.08, 0.079));
        // already below: no new roll every tick while it stays there
        assertFalse(CosmicAwakeningRules.fellBelowLow(0.05, 0.04));
        // dead is not "below 8%"
        assertFalse(CosmicAwakeningRules.fellBelowLow(0.30, 0));
        assertFalse(CosmicAwakeningRules.fellBelowLow(0.50, 0.20));
    }

    @Test
    void theCosmosAnswersOneTimeInTen() {
        int answered = 0;
        for (int i = 0; i < 1000; i++) if (CosmicAwakeningRules.answers(i / 1000.0)) answered++;
        assertEquals(100, answered);
    }
}
