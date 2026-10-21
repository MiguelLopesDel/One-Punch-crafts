package com.onepunchcrafts.runtime.encounter;

import com.onepunchcrafts.runtime.encounter.ChaosGuardianTactics.Crystal;
import com.onepunchcrafts.runtime.encounter.ChaosGuardianTactics.Move;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChaosGuardianTacticsTest {
    private static ChaosGuardianTactics.Plan decide(boolean arena, List<Crystal> crystals, boolean provoking, int committed) {
        return ChaosGuardianTactics.decide(arena, crystals, provoking, committed, 0, 0, 0);
    }

    @Test
    void outsideItsArenaOrWithTheCrystalsGoneHeFightsIt() {
        assertEquals(Move.FIGHT, decide(false, List.of(), true, -1).move());
        assertEquals(Move.FIGHT, decide(true, List.of(), true, -1).move());
    }

    @Test
    void anUnstableCrystalIsBrokenFirstTheNearestOne() {
        var plan = decide(true, List.of(new Crystal(7, 50, 0, 0, true), new Crystal(8, 10, 0, 0, true),
                new Crystal(9, 5, 0, 0, false)), true, 9);
        assertEquals(Move.BREAK_CRYSTAL, plan.move());
        assertEquals(8, plan.crystal());
    }

    @Test
    void heGuardsTheCrystalNearestHimself() {
        var plan = decide(true, List.of(new Crystal(1, 90, 0, 0, false), new Crystal(2, 10, 0, 0, false)), true, -1);
        assertEquals(Move.GUARD_CRYSTAL, plan.move());
        assertEquals(2, plan.crystal());
    }

    @Test
    void heSticksWithTheCrystalHeIsGuardingWhileItStands() {
        // He has drifted nearer to another crystal, but switching back and forth would only make him look lost.
        var crystals = List.of(new Crystal(1, 90, 0, 0, false), new Crystal(2, 10, 0, 0, false));
        assertEquals(1, decide(true, crystals, true, 1).crystal());
        assertEquals(2, decide(true, List.of(new Crystal(2, 10, 0, 0, false)), true, 1).crystal(), "the guarded one is gone");
    }

    @Test
    void withNobodyToDrawItsAttacksThereIsNothingToGain() {
        assertEquals(Move.DISENGAGE, decide(true, List.of(new Crystal(0, 10, 0, 0, false)), false, -1).move());
    }
}
