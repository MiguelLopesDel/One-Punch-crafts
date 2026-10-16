package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.content.GarouContent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GodSlayerRulesTest {
    @Test
    void aBlowHoldsItsTargetUntilTheNextOne() {
        // otherwise the target walks free in every gap of the storm
        assertTrue(GodSlayerRules.HOLD_TICKS > GarouContent.GOD_SLAYER_SPACING);
    }

    @Test
    void shufflingInPlaceIsNotAnEscapeButADashIs() {
        assertFalse(GodSlayerRules.escaped(0.3 * 0.3));
        // a Garou dash covers well over a block in a tick
        assertTrue(GodSlayerRules.escaped(1.2 * 1.2));
    }

    @Test
    void onlySomeoneInTheAirOrJustLaunchedIsPinned() {
        assertTrue(GodSlayerRules.pinnable(true, Long.MIN_VALUE, 100));
        assertTrue(GodSlayerRules.pinnable(false, 100 + 5, 100));
        assertFalse(GodSlayerRules.pinnable(false, 99, 100));
        assertFalse(GodSlayerRules.pinnable(false, Long.MIN_VALUE, 100));
    }

    @Test
    void anUppercutLeavesTimeToStartTheStormAndLandItsFirstBlow() {
        int firstBlow = GarouContent.GOD_SLAYER_STANCE;
        assertTrue(GodSlayerRules.LAUNCH_TICKS > firstBlow + 10, "time to select and start the technique");
    }

    @Test
    void escapingIsPunishedAtMostOnceEveryFewTicks() {
        assertTrue(GodSlayerRules.punishReady(Long.MIN_VALUE / 2, 0));
        assertFalse(GodSlayerRules.punishReady(100, 100 + GodSlayerRules.PUNISH_GAP - 1));
        assertTrue(GodSlayerRules.punishReady(100, 100 + GodSlayerRules.PUNISH_GAP));
    }

    @Test
    void saitamasBarrageAlwaysBreaksTheStormAndEqualStormsBreakEachOther() {
        assertEquals(GodSlayerRules.Clash.OTHER_WINS, GodSlayerRules.clash(4.0, Double.POSITIVE_INFINITY));
        assertEquals(GodSlayerRules.Clash.STORM_WINS, GodSlayerRules.clash(3.0, 1.8));
        assertEquals(GodSlayerRules.Clash.BOTH_BREAK, GodSlayerRules.clash(1.8, 1.8));
    }
}
