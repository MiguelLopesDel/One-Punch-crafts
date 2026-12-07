package com.onepunchcrafts.runtime.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GarouVitalityRulesTest {
    @Test
    void vanillaHealingRestoresTheSameShareOfLifeAsAPlayers() {
        double max = GarouMonsterizationRules.health(0);
        // one point of natural regeneration is 5% of a player's 20
        assertEquals(max * 0.05, GarouMonsterizationRules.vanillaHeal(1, max), 1e-6);
        // never less than vanilla, whatever the maximum
        assertEquals(1, GarouMonsterizationRules.vanillaHeal(1, 10), 1e-9);
    }

    @Test
    void changingFormKeepsTheShareOfLife() {
        double human = GarouMonsterizationRules.health(0), cosmic = GarouMonsterizationRules.COSMIC_HEALTH;
        assertEquals(cosmic * 0.5, GarouMonsterizationRules.rescaledHealth(human * 0.5, human, cosmic), 1e-3);
        assertEquals(human * 0.08, GarouMonsterizationRules.rescaledHealth(cosmic * 0.08, cosmic, human), 1e-3);
        assertEquals(human, GarouMonsterizationRules.rescaledHealth(Double.NaN, cosmic, human));
    }

    @Test
    void eachStageIsTougherAndStrongerThanTheLast() {
        for (int stage = 1; stage <= 4; stage++) {
            assertTrue(GarouMonsterizationRules.health(stage) > GarouMonsterizationRules.health(stage - 1));
            assertTrue(GarouMonsterizationRules.strength(stage) > GarouMonsterizationRules.strength(stage - 1));
            assertTrue(GarouMonsterizationRules.resistance(stage) >= GarouMonsterizationRules.resistance(stage - 1));
        }
        assertTrue(GarouMonsterizationRules.COSMIC_HEALTH > GarouMonsterizationRules.health(4));
        assertTrue(GarouMonsterizationRules.COSMIC_STRENGTH > GarouMonsterizationRules.strength(4));
    }

    @Test
    void everyStageIsTougherThanTheLastAndCosmicFarBeyond() {
        // How Garou measures against Boros is the balance sheet's job (tools/balance-sheet), not a fixed rule here.
        for (int stage = 1; stage <= 4; stage++)
            assertTrue(GarouMonsterizationRules.health(stage) > GarouMonsterizationRules.health(stage - 1), "stage " + stage);
        assertTrue(GarouMonsterizationRules.COSMIC_HEALTH >= GarouMonsterizationRules.health(4) * 5);
    }

    @Test
    void everyTransformationRefillsItsWholeLifeInAViableTime() {
        assertEquals(0, GarouMonsterizationRules.regeneration(0, false, false), "the human heals by hunger alone");
        for (int stage = 1; stage <= 4; stage++) {
            double seconds = 1 / GarouMonsterizationRules.regeneration(stage, false, false);
            assertTrue(seconds >= 30 && seconds <= 180, "stage " + stage + " refills in " + seconds + " s");
            assertEquals(GarouMonsterizationRules.regeneration(stage, false, false) / 2,
                    GarouMonsterizationRules.regeneration(stage, false, true), 1e-12, "half as fast in combat");
        }
        assertEquals(30, 1 / GarouMonsterizationRules.regeneration(4, true, false), 1e-9);
    }

    @Test
    void cosmicDoesNotRegenerateUnderBlowsSoFiftySeriousPunchesStillFellIt() {
        assertEquals(0, GarouMonsterizationRules.regeneration(4, true, true));
    }
}
