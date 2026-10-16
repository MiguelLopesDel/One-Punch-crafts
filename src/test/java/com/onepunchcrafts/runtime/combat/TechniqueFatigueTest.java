package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.api.Id;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TechniqueFatigueTest {
    private static final Id GRAVITY = Id.parse("onepunchcrafts:ability/garou_gravity_knuckle");
    private static final Id NUCLEAR = Id.parse("onepunchcrafts:ability/garou_nuclear_fission");
    private static final TechniqueFatigue.Profile PROFILE = new TechniqueFatigue.Profile(3, 9);

    @Test
    void aShortBurstIsFineAndTheLastUseOfItTires() {
        TechniqueFatigue fatigue = new TechniqueFatigue();
        assertFalse(fatigue.use(GRAVITY, PROFILE, 0));
        assertFalse(fatigue.use(GRAVITY, PROFILE, 0));
        assertTrue(fatigue.use(GRAVITY, PROFILE, 0), "the third at once tires it");
        assertFalse(fatigue.ready(GRAVITY, PROFILE, 1));
        // half a second apart, the meter drains a little between uses: the fourth tires it
        TechniqueFatigue spaced = new TechniqueFatigue();
        for (int i = 0; i < 3; i++) assertFalse(spaced.use(GRAVITY, PROFILE, i * 10L));
        assertTrue(spaced.use(GRAVITY, PROFILE, 30));
    }

    @Test
    void aTiredTechniqueComesBackOnlyOnceFullyRecovered() {
        TechniqueFatigue fatigue = new TechniqueFatigue();
        for (int i = 0; i < 3; i++) fatigue.use(GRAVITY, PROFILE, 0);
        assertEquals(9, fatigue.secondsLeft(GRAVITY, PROFILE, 0), 1e-9);
        assertFalse(fatigue.ready(GRAVITY, PROFILE, 9 * 20 - 1));
        assertTrue(fatigue.ready(GRAVITY, PROFILE, 9 * 20));
        assertEquals(0, fatigue.level(GRAVITY, PROFILE, 9 * 20), 1e-9);
    }

    @Test
    void aPaceSlowerThanTheDrainNeverTires() {
        TechniqueFatigue fatigue = new TechniqueFatigue();
        // one use every 3 s drains exactly what each use adds (9 s / 3 uses)
        for (int i = 0; i < 50; i++) assertFalse(fatigue.use(GRAVITY, PROFILE, i * 60L + 1));
    }

    @Test
    void tiringOneTechniqueLeavesTheOthersAtHand() {
        TechniqueFatigue fatigue = new TechniqueFatigue();
        for (int i = 0; i < 3; i++) fatigue.use(GRAVITY, PROFILE, 0);
        assertFalse(fatigue.ready(GRAVITY, PROFILE, 1));
        assertTrue(fatigue.ready(NUCLEAR, PROFILE, 1));
    }
}
