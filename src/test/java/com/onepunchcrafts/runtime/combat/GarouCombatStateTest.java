package com.onepunchcrafts.runtime.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GarouCombatStateTest {
    @Test
    void dashLastsSixTicksAndCanRestartAfterExpiry() {
        GarouCombatState state = new GarouCombatState();

        assertTrue(state.startDash(10, 1, 0, 0, false));
        assertTrue(state.dashing(10));
        assertTrue(state.dashing(15));
        assertFalse(state.startDash(15, 0, 1, 0, false));
        assertFalse(state.dashing(16));
        assertTrue(state.startDash(16, 0, 1, 0, true));
        assertEquals(22, state.dashUntil());
    }

    @Test
    void dashDirectionIsFiniteAndNormalized() {
        GarouCombatState state = new GarouCombatState();
        assertTrue(state.startDash(2, 3, 4, 0, false));

        GarouCombatState.Direction direction = state.dashDirection();
        assertEquals(0.6f, direction.forward(), 0.0001f);
        assertEquals(0.8f, direction.strafe(), 0.0001f);
        assertEquals(0.0f, direction.vertical(), 0.0001f);

        state.clear();
        assertTrue(state.startDash(3, Float.NaN, Float.POSITIVE_INFINITY, 2, false));
        direction = state.dashDirection();
        assertEquals(0.0f, direction.forward());
        assertEquals(0.0f, direction.strafe());
        assertEquals(1.0f, direction.vertical());
    }

    @Test
    void perfectParryOpensOnGuardRisingEdgeAndDoesNotRestartWhileHeld() {
        GarouCombatState state = new GarouCombatState();
        state.setGuard(true, 20);
        assertTrue(state.guardHeld());
        assertEquals(20, state.guardStartedAt());
        assertTrue(state.canParry(20));
        assertTrue(state.canParry(22));
        assertFalse(state.canParry(23));

        state.setGuard(true, 30);
        assertEquals(20, state.guardStartedAt());
        assertFalse(state.canParry(30));

        state.setGuard(false, 31);
        state.setGuard(true, 32);
        assertEquals(32, state.guardStartedAt());
        assertTrue(state.canParry(34));
        assertFalse(state.canParry(35));
    }

    @Test
    void expiredHoverCannotRestartUntilJumpIsReleased() {
        GarouCombatState state = new GarouCombatState();
        assertTrue(state.beginHover(40));
        assertTrue(state.hovering(40));
        assertTrue(state.hovering(51));
        assertFalse(state.hovering(52));

        assertFalse(state.beginHover(52));
        state.releaseHover();
        assertTrue(state.beginHover(53));
        assertTrue(state.hovering(53));
        assertFalse(state.hovering(65));
    }

    @Test
    void dashCancelsHeldGuardAndClearResetsTransientState() {
        GarouCombatState state = new GarouCombatState();
        state.setGuard(true, 1);
        assertTrue(state.startDash(1, 1, 0, 0, false));

        state.clear();

        assertFalse(state.dashing(1));
        assertFalse(state.guardHeld());
        assertFalse(state.canParry(1));
        assertFalse(state.hovering(1));
        assertEquals(0.0f, state.dashDirection().forward());
    }
}
