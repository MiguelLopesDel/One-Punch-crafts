package com.onepunchcrafts.runtime.encounter;

import com.onepunchcrafts.runtime.encounter.WroughtnautTactics.Move;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WroughtnautTacticsTest {
    @Test
    void itsFrontRefusesAndItsBackTakesTheBlow() {
        // Facing +Z (yaw 0): in front is +Z, behind is -Z.
        assertFalse(WroughtnautTactics.behind(0, 0, 0, 0, 3), "straight in front");
        assertFalse(WroughtnautTactics.behind(0, 0, 0, 3, 0), "to its side, still inside the front arc");
        assertTrue(WroughtnautTactics.behind(0, 0, 0, 0, -3), "straight behind");
    }

    @Test
    void whereHeStandsMatchesWhatItsRulesAccept() {
        for (float yaw = -720; yaw <= 720; yaw += 7.5f) {
            var flank = WroughtnautTactics.decide(true, 10, 20, yaw);
            assertEquals(Move.FLANK, flank.move());
            assertTrue(WroughtnautTactics.behind(10, 20, yaw, flank.x(), flank.z()), "flank spot at yaw " + yaw);
            var bait = WroughtnautTactics.decide(false, 10, 20, yaw);
            assertEquals(Move.BAIT, bait.move());
            assertFalse(WroughtnautTactics.behind(10, 20, yaw, bait.x(), bait.z()), "bait spot at yaw " + yaw);
            assertTrue(Math.hypot(bait.x() - 10, bait.z() - 20) < 3.5, "inside its reach");
        }
    }
}
