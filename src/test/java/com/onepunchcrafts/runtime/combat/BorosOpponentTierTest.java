package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.runtime.combat.BorosNpcRules.Action;
import org.junit.jupiter.api.Test;

import static com.onepunchcrafts.runtime.combat.BorosOpponentTier.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BorosOpponentTierTest {
    @Test
    void garouStagesMapToTiers() {
        assertEquals(PREY, of(false, 0, false, 200_000));
        assertEquals(PREY, of(false, 1, false, 8_000_000));
        assertEquals(CONTENDER, of(false, 2, false, 25_000_000));
        assertEquals(CONTENDER, of(false, 3, false, 60_000_000));
        assertEquals(RIVAL, of(false, 4, false, 120_000_000));
        assertEquals(RIVAL, of(false, 0, true, 1_000_000_000));
    }

    @Test
    void othersAreMeasuredAgainstThoseStages() {
        assertEquals(PREY, of(false, -1, false, 20));
        assertEquals(PREY, of(false, -1, false, 10_000_000));
        assertEquals(CONTENDER, of(false, -1, false, 30_000_000));
        assertEquals(RIVAL, of(false, -1, false, 500_000_000));
        assertEquals(RIVAL, of(false, -1, false, Double.POSITIVE_INFINITY));
        assertEquals(RIVAL, of(true, -1, false, 20), "Saitama, a Boros or a playbook boss");
    }

    @Test
    void onlyTheArmoredFormHoldsItsBlowsAndNeverAgainstARival() {
        assertEquals(6, BorosNpcRules.windupHold(Action.JAB, 0, PREY));
        assertEquals(4, BorosNpcRules.windupHold(Action.CROSS, 0, CONTENDER));
        assertEquals(0, BorosNpcRules.windupHold(Action.JAB, 0, RIVAL));
        assertEquals(0, BorosNpcRules.windupHold(Action.JAB, 1, PREY));
        assertEquals(0, BorosNpcRules.windupHold(Action.DASH, 0, PREY));
    }

    @Test
    void aHeldWindUpLandsOnceAndLaterByTheHold() {
        int hold = 6, hits = 0, landedAt = -1;
        for (int raw = 0; raw < Action.CROSS.duration + hold; raw++) {
            int age = (int) BorosNpcRules.authoredAge(Action.CROSS, raw, hold);
            if (Action.CROSS.hits(age) && landedAt < 0) landedAt = raw;
            if (Action.CROSS.hits(age)) hits++;
        }
        assertEquals(1, hits);
        assertEquals(Action.CROSS.contact + hold, landedAt);
        assertTrue(BorosNpcRules.authoredAge(Action.CROSS, 1.5f, hold) == 1.5f, "the wind-up itself runs as written");
    }

    @Test
    void theRushHoldsBeforeItsFirstBlowAndKeepsAllOfThem() {
        int hold = 4, hits = 0;
        for (int raw = 0; raw < Action.RUSH.duration + hold; raw++)
            if (Action.RUSH.hits((int) BorosNpcRules.authoredAge(Action.RUSH, raw, hold))) hits++;
        int unheld = 0;
        for (int age = 0; age < Action.RUSH.duration; age++) if (Action.RUSH.hits(age)) unheld++;
        assertEquals(unheld, hits);
    }
}
