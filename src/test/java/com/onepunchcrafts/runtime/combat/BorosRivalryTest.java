package com.onepunchcrafts.runtime.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BorosRivalryTest {
    @Test
    void tougherAndHarderHittingCreaturesRankHigher() {
        double zombie = BorosRivalry.power(20, 2, 3, false);
        double warden = BorosRivalry.power(500, 0, 30, false);
        double garou = BorosRivalry.power(120_000_000, 0, 1, false);
        assertTrue(warden > zombie);
        assertTrue(garou > warden);
        assertTrue(BorosRivalry.power(100, 20, 0, false) > BorosRivalry.power(100, 0, 0, false), "armor makes it tougher");
    }

    @Test
    void saitamaOutranksEverythingAndIsNeverLeft() {
        double saitama = BorosRivalry.power(20, 0, 1, true);
        assertTrue(BorosRivalry.prefer(saitama, BorosRivalry.power(1e9, 30, 1e7, false)));
        assertFalse(BorosRivalry.prefer(BorosRivalry.power(1e9, 30, 1e7, false), saitama));
    }

    @Test
    void heLeavesHisOpponentOnlyForAClearlyStrongerOne() {
        assertFalse(BorosRivalry.prefer(110, 100), "about the same: he keeps fighting the one he has");
        assertTrue(BorosRivalry.prefer(130, 100));
        assertFalse(BorosRivalry.prefer(50, 100), "weaker ones are ignored");
    }

    @Test
    void heSensesAcross192BlocksAndAThousandUpOrDown() {
        assertTrue(BorosRivalry.sensed(192, 0, 0));
        assertFalse(BorosRivalry.sensed(150, 0, 150), "212 blocks across");
        assertTrue(BorosRivalry.sensed(10, 1000, 10));
        assertTrue(BorosRivalry.sensed(10, -1000, 10));
        assertFalse(BorosRivalry.sensed(0, 1001, 0));
        assertTrue(BorosRivalry.held(250, 900, 0), "a sensed opponent is not dropped right away");
    }
}
