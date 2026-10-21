package com.onepunchcrafts.runtime.balance;

import com.onepunchcrafts.runtime.combat.BorosMitigationInterceptor;
import com.onepunchcrafts.runtime.combat.BorosNpcRules;
import com.onepunchcrafts.runtime.combat.GarouMonsterizationRules;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AttributeBoundsTest {
    @Test
    void theHealthCapCoversEveryCharacter() {
        double cap = AttributeBounds.maxHealth();
        assertTrue(cap >= BorosMitigationInterceptor.MAX_HEALTH, "Boros");
        assertTrue(cap >= BorosNpcRules.HEALTH, "Boros NPC");
        assertTrue(cap >= GarouMonsterizationRules.COSMIC_HEALTH, "Cosmic Garou");
        for (int stage = 0; stage <= 4; stage++) assertTrue(cap >= GarouMonsterizationRules.health(stage), "Garou stage " + stage);
    }

    @Test
    void healthStaysWhereMinecraftsFloatHealthIsMeaningful() {
        // health is a float: past ~1e10, ordinary blows would round to nothing against it
        assertTrue(AttributeBounds.maxHealth() <= 1e10);
    }
}
