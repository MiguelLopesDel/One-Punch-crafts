package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.api.Id;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ComboChainTest {
    private static final Id WATER = Id.parse("onepunchcrafts:ability/garou_flowing_water");
    private static final Id WIND = Id.parse("onepunchcrafts:ability/garou_whirlwind");
    private static final Id GRAVITY = Id.parse("onepunchcrafts:ability/garou_gravity_knuckle");
    private static final Id FINISHER = Id.parse("onepunchcrafts:ability/garou_nuclear_fission_gravity_knuckle");

    @Test
    void differentTechniquesInTheWindowCountOnceEach() {
        ComboChain chain = new ComboChain();
        chain.record(WATER, 0);
        chain.record(WATER, 10);
        chain.record(WIND, 20);
        chain.record(GRAVITY, 30);
        assertEquals(3, chain.variety(FINISHER, 40));
    }

    @Test
    void theFinisherItselfAndOldTechniquesDoNotCount() {
        ComboChain chain = new ComboChain();
        chain.record(WATER, 0);
        chain.record(FINISHER, 100);
        assertEquals(0, chain.variety(FINISHER, ComboChain.WINDOW_TICKS + 1));
        assertEquals(1, chain.variety(FINISHER, ComboChain.WINDOW_TICKS));
    }

    @Test
    void theBonusGrowsToDoubleAndStops() {
        assertEquals(1, ComboChain.bonus(0));
        assertEquals(1.5, ComboChain.bonus(2));
        assertEquals(2, ComboChain.bonus(4));
        assertEquals(2, ComboChain.bonus(9));
    }
}
