package com.onepunchcrafts.client.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdaptiveQualityTest {
    private static void feed(AdaptiveQuality quality, double ms, int frames) {
        for (int i = 0; i < frames; i++) quality.sample(ms);
    }

    @Test
    void withinBudgetItStaysAtFullDetail() {
        AdaptiveQuality quality = new AdaptiveQuality(5);
        feed(quality, 4.5, 300);
        assertEquals(1, quality.quality());
    }

    @Test
    void overBudgetItLowersDetailGraduallyAndNeverBelowTheFloor() {
        AdaptiveQuality quality = new AdaptiveQuality(5);
        feed(quality, 12, AdaptiveQuality.SETTLE_FRAMES);
        float first = quality.quality();
        assertTrue(first < 1 && first >= 0.7f, "one step at a time, got " + first);
        feed(quality, 40, 600);
        assertEquals(AdaptiveQuality.MIN, quality.quality(), 1e-6);
    }

    @Test
    void itDoesNotPulseFrameToFrame() {
        AdaptiveQuality quality = new AdaptiveQuality(5);
        feed(quality, 12, AdaptiveQuality.SETTLE_FRAMES);
        float lowered = quality.quality();
        // the next frames, still over budget, wait for the change to show before judging again
        feed(quality, 12, AdaptiveQuality.SETTLE_FRAMES - 1);
        assertEquals(lowered, quality.quality());
    }

    @Test
    void withRoomToSpareItClimbsBackToFullDetail() {
        AdaptiveQuality quality = new AdaptiveQuality(5);
        feed(quality, 40, 600);
        feed(quality, 1, 2000);
        assertEquals(1, quality.quality(), 1e-6);
    }

    @Test
    void aSingleSpikeDoesNotDropTheDetail() {
        AdaptiveQuality quality = new AdaptiveQuality(5);
        feed(quality, 4, 30);
        quality.sample(30);
        feed(quality, 4, AdaptiveQuality.SETTLE_FRAMES);
        assertEquals(1, quality.quality());
    }

    @Test
    void badMeasurementsAreIgnoredAndResetRestoresFullDetail() {
        AdaptiveQuality quality = new AdaptiveQuality(5);
        quality.sample(Double.NaN);
        quality.sample(-1);
        assertTrue(Double.isNaN(quality.averageMs()));
        feed(quality, 40, 600);
        quality.reset();
        assertEquals(1, quality.quality());
    }
}
