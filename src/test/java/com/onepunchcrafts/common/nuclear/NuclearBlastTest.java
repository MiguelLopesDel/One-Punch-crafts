package com.onepunchcrafts.common.nuclear;

import com.onepunchcrafts.common.effect.RadiationEffect;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NuclearBlastTest {
    private static final int SCALE = 80;

    @Test
    void theFireballTakesTheWholeStrikeAndTheShockFadesToNothing() {
        assertEquals(1, NuclearBlast.falloff(0, SCALE));
        assertEquals(1, NuclearBlast.falloff(NuclearBlast.fireballRadius(SCALE), SCALE));
        assertEquals(0, NuclearBlast.falloff(NuclearBlast.shockRadius(SCALE), SCALE));
        double previous = 1;
        for (double d = NuclearBlast.fireballRadius(SCALE); d <= NuclearBlast.shockRadius(SCALE); d += 4) {
            double share = NuclearBlast.falloff(d, SCALE);
            assertTrue(share <= previous, "the strike must weaken with distance, at " + d);
            previous = share;
        }
    }

    @Test
    void staringAtTheFlashBlindsLongerThanLookingAway() {
        int staring = NuclearBlast.blindTicks(200, 1, false, SCALE);
        int sideways = NuclearBlast.blindTicks(200, 0, false, SCALE);
        int away = NuclearBlast.blindTicks(400, -1, false, SCALE);
        assertTrue(staring > sideways, staring + " vs " + sideways);
        assertEquals(0, away, "someone far off with the flash behind them is not blinded");
        assertTrue(staring <= NuclearBlast.MAX_BLIND_TICKS);
    }

    @Test
    void terrainAndDistanceShieldTheEyes() {
        assertTrue(NuclearBlast.blindTicks(200, 1, true, SCALE) < NuclearBlast.blindTicks(200, 1, false, SCALE));
        assertTrue(NuclearBlast.blindTicks(250, 1, false, SCALE) < NuclearBlast.blindTicks(60, 1, false, SCALE));
    }

    @Test
    void theFlashOnlyBlindsWithinItsRange() {
        assertTrue(NuclearBlast.blindTicks(100, 1, false, SCALE) > 0);
        assertEquals(0, NuclearBlast.blindTicks(NuclearBlast.BLIND_RANGE, 1, false, SCALE));
        assertEquals(0, NuclearBlast.blindTicks(1000, 1, false, SCALE));
    }

    @Test
    void theOpeningRidesOutToTheRimWithTheShockWave() {
        assertEquals(0, NuclearCarver.waveRadius(80, 0), 1e-9);
        assertTrue(NuclearCarver.waveRadius(80, NuclearCarver.WAVE_TICKS / 3) > 40, "fast at first");
        assertEquals(80, NuclearCarver.waveRadius(80, NuclearCarver.WAVE_TICKS), 1e-9);
        assertEquals(80, NuclearCarver.waveRadius(80, 10_000), 1e-9);
    }

    @Test
    void radiationStartsWeakAndWorsens() {
        float first = RadiationEffect.share(RadiationEffect.DURATION, 0);
        float last = RadiationEffect.share(20, 0);
        assertTrue(first < 0.01f, "the first seconds are mild: " + first);
        assertTrue(last > first * 5, "it ends far worse than it starts: " + first + " -> " + last);
        // over the whole course it takes more than a full health bar, so left alone it kills
        float total = 0;
        for (int remaining = RadiationEffect.DURATION; remaining > 0; remaining -= 20) total += RadiationEffect.share(remaining, 0);
        assertTrue(total > 1, "total share " + total);
    }

    @Test
    void theCraterIsABowlDeepestAtGroundZero() {
        int centre = NuclearCarver.floorAt(0, 64, 0, 80, 0, 0);
        int half = NuclearCarver.floorAt(0, 64, 0, 80, 40, 0);
        int edge = NuclearCarver.floorAt(0, 64, 0, 80, 79, 0);
        assertTrue(centre < half && half < edge, centre + " < " + half + " < " + edge);
        assertTrue(edge >= 62, "the rim meets the ground: " + edge);
        assertEquals(Integer.MIN_VALUE, NuclearCarver.floorAt(0, 64, 0, 80, 81, 0));
        assertEquals(Integer.MIN_VALUE, NuclearCarver.floorAt(0, 64, 0, 80, 60, 60));
    }
}
