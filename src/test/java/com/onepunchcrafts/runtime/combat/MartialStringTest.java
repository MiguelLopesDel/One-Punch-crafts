package com.onepunchcrafts.runtime.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MartialStringTest {
    @Test
    void quickBlowsGoJabJabFinisherAndStartOver() {
        MartialString string = new MartialString();
        assertEquals(0, string.punch(100));
        assertEquals(1, string.punch(108));
        int third = string.punch(116);
        assertEquals(2, third);
        assertTrue(MartialString.isFinisher(third));
        assertEquals(0, string.punch(124), "after the finisher the string starts over");
    }

    @Test
    void aPauseStartsTheStringOver() {
        MartialString string = new MartialString();
        string.punch(100);
        string.punch(105);
        assertEquals(0, string.punch(105 + MartialString.WINDOW_TICKS + 1));
    }

    @Test
    void theWindowIsInclusiveAndOnlyTheLastBlowFinishes() {
        MartialString string = new MartialString();
        string.punch(0);
        assertEquals(1, string.punch(MartialString.WINDOW_TICKS));
        assertFalse(MartialString.isFinisher(0));
        assertFalse(MartialString.isFinisher(1));
    }

    @Test
    void theHeldDirectionChoosesTheFinisher() {
        assertEquals(MartialString.Finisher.CROSS, MartialString.Finisher.held(false, false));
        assertEquals(MartialString.Finisher.SIDE_KICK, MartialString.Finisher.held(true, false));
        assertEquals(MartialString.Finisher.UPPERCUT, MartialString.Finisher.held(false, true));
        assertEquals(MartialString.Finisher.UPPERCUT, MartialString.Finisher.held(true, true), "up wins over back");
    }

    @Test
    void aClockThatWentBackwardsStartsOver() {
        MartialString string = new MartialString();
        string.punch(500);
        assertEquals(0, string.punch(10), "a new world or a reset clock must not continue an old string");
    }
}
