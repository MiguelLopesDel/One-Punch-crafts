package com.onepunchcrafts.runtime.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BorosBarrageSenseTest {
    private static final double HEALTH = 36_000_000;

    @Test
    void aStreamOfBlowsIsABarrageAndHeEscapesOncePerCooldown() {
        var sense = new BorosBarrageSense();
        for (int tick = 0; tick < 12; tick += 3) sense.hit(tick, 6_500_000);
        assertTrue(sense.hammered(9, HEALTH));
        assertTrue(sense.escape(9, HEALTH));
        assertFalse(sense.escape(10, HEALTH));
        assertTrue(sense.escape(9 + BorosBarrageSense.ESCAPE_COOLDOWN, HEALTH) == sense.hammered(9 + BorosBarrageSense.ESCAPE_COOLDOWN, HEALTH));
    }

    @Test
    void spacedBlowsAreNotABarrage() {
        var sense = new BorosBarrageSense();
        for (int tick = 0; tick < 200; tick += 40) sense.hit(tick, 1_000_000);
        assertFalse(sense.hammered(160, HEALTH));
    }

    @Test
    void oneHeavyBlowWorthAThirdOfHisLifeAlsoCounts() {
        var sense = new BorosBarrageSense();
        sense.hit(0, HEALTH * .4);
        assertTrue(sense.hammered(5, HEALTH));
    }

    @Test
    void theBarrageIsOverAfterAQuietSecond() {
        var sense = new BorosBarrageSense();
        sense.hit(100, 1);
        assertFalse(sense.quiet(110));
        assertTrue(sense.quiet(100 + BorosBarrageSense.QUIET));
    }

    @Test
    void afterBreakingOffHeKeepsAwayWhileTheBarrageLastsAndNotLonger() {
        var sense = new BorosBarrageSense();
        for (int tick = 0; tick <= 9; tick += 3) sense.hit(tick, 6_500_000);
        assertTrue(sense.escape(9, HEALTH));
        sense.hit(30, 6_500_000);
        assertTrue(sense.keepingAway(35), "still being hit: stay out of reach");
        assertFalse(sense.keepingAway(30 + BorosBarrageSense.QUIET), "the blows stopped: back to the fight");
        assertFalse(sense.keepingAway(9 + BorosBarrageSense.KEEP_AWAY + 1));
    }
}
