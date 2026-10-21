package com.onepunchcrafts.runtime.encounter;

import com.onepunchcrafts.runtime.encounter.EncounterStallGuard.Verdict;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EncounterStallGuardTest {
    @Test
    void progressKeepsHimGoing() {
        var guard = new EncounterStallGuard();
        assertEquals(Verdict.KEEP_GOING, guard.check(0, 10));
        assertEquals(Verdict.KEEP_GOING, guard.check(500, 9));
        assertEquals(Verdict.KEEP_GOING, guard.check(1000, 8));
    }

    @Test
    void aStallMakesHimTrySomethingElseThenGiveUp() {
        var guard = new EncounterStallGuard();
        guard.check(0, 10);
        assertEquals(Verdict.KEEP_GOING, guard.check(EncounterStallGuard.STALL_TICKS - 1, 10));
        assertEquals(Verdict.TRY_ELSE, guard.check(EncounterStallGuard.STALL_TICKS, 10));
        assertEquals(Verdict.TRY_ELSE, guard.check(2L * EncounterStallGuard.STALL_TICKS, 10));
        assertEquals(Verdict.GIVE_UP, guard.check(3L * EncounterStallGuard.STALL_TICKS, 10));
    }

    @Test
    void progressAfterATryResetsTheCount() {
        var guard = new EncounterStallGuard();
        guard.check(0, 10);
        assertEquals(Verdict.TRY_ELSE, guard.check(EncounterStallGuard.STALL_TICKS, 10));
        guard.check(EncounterStallGuard.STALL_TICKS + 10, 9);
        assertEquals(Verdict.TRY_ELSE, guard.check(2L * EncounterStallGuard.STALL_TICKS + 10, 9));
    }
}
