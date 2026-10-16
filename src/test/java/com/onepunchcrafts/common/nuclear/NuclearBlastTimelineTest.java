package com.onepunchcrafts.common.nuclear;

import org.junit.jupiter.api.Test;

import static com.onepunchcrafts.common.nuclear.NuclearBlastTimeline.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NuclearBlastTimelineTest {
    private static final int SCALE = 80;

    @Test
    void theFlashComesTwiceThenFades() {
        assertTrue(flash(0, 0, SCALE) > 0.9f);
        assertTrue(flash(0.15f, 0, SCALE) < 0.1f, "the dip after the first pulse");
        assertTrue(flash(0.6f, 0, SCALE) > flash(0.15f, 0, SCALE), "the second, longer pulse");
        assertTrue(flash(0.6f, 0, SCALE) < 0.5f, "weaker than the first");
        assertEquals(0, flash(4.1f, 0, SCALE));
        assertTrue(flash(0, 250, SCALE) < flash(0, 100, SCALE), "a farther flash is dimmer");
        assertEquals(0, flash(0, FLASH_RANGE, SCALE), "past its range the flash does not flood the view");
    }

    @Test
    void theFireballCoolsFromWhiteToDarkRedByOneAndAHalfSeconds() {
        assertEquals(1, heat(0.1f));
        assertTrue(heat(0.8f) > 0.4f, "still orange-hot");
        assertTrue(heat(1.5f) < 0.4f, "orange going red: " + heat(1.5f));
    }

    @Test
    void theCloudRisesGrowsAndLingers() {
        float previousHeight = 0, previousRadius = 0;
        for (float age = 0.05f; age < 12; age += 0.05f) {
            assertTrue(capHeight(age, SCALE) >= previousHeight);
            assertTrue(capRadius(age, SCALE) >= previousRadius);
            previousHeight = capHeight(age, SCALE);
            previousRadius = capRadius(age, SCALE);
        }
        assertTrue(capHeight(12, SCALE) > SCALE * 2, "the cap stands high over the land");
        assertEquals(1, opacity(12));
        assertEquals(0, opacity(LIFETIME));
    }

    @Test
    void soundArrivesWithTheShockFrontAndThenAtTheSpeedOfSound() {
        // inside the shock's reach the sound arrives exactly when the front does
        for (float d = 10; d < SCALE * SHOCK_REACH * 0.95f; d += 10)
            assertEquals(d, shockRadius(arrival(d, SCALE), SCALE), 0.01f);
        // past it, continuously, at 17 blocks a tick
        float reach = SCALE * SHOCK_REACH * 0.95f;
        assertEquals(arrival(reach, SCALE), arrival(reach + 0.001f, SCALE), 0.001f);
        assertEquals(1000 / SOUND_SPEED, arrival(reach + 1000, SCALE) - arrival(reach, SCALE), 0.001f);
        assertTrue(arrival(1000, SCALE) > 2, "far away, the boom comes long after the flash");
    }

    @Test
    void theWhiteoutHoldsAndThenClears() {
        assertEquals(0, whiteout(0, 0));
        assertEquals(1, whiteout(10, 100));
        assertTrue(whiteout(70, 100) < 1 && whiteout(70, 100) > 0);
        assertEquals(0, whiteout(100, 100));
    }
}
