package com.onepunchcrafts.runtime.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BorosRegenerationTest {
    private static final float HEALTH = (float) BorosMitigationInterceptor.MAX_HEALTH;

    @Test
    void aBlowHeSurvivesCostsNoEnergy() {
        var blow = BorosRegeneration.absorb(1_000_000, HEALTH, 0);
        assertEquals(1_000_000, blow.damage());
        assertFalse(blow.tornApart() || blow.dies());
    }

    @Test
    void aLethalBlowTearsHimApartWhileTheEnergyPays() {
        var blow = BorosRegeneration.absorb(5_000_000, 2_000_000, 100_000_000);
        assertTrue(blow.tornApart());
        assertEquals(2_000_000 - BorosRegeneration.TORN_HEALTH, blow.damage());
        assertEquals(BorosRegeneration.cost(5_000_000 - (2_000_000 - BorosRegeneration.TORN_HEALTH)), blow.energyCost(), 1);
    }

    @Test
    void withoutEnergyALethalBlowKills() {
        var blow = BorosRegeneration.absorb(5_000_000, 2_000_000, 1_000);
        assertTrue(blow.dies());
        assertEquals(5_000_000, blow.damage());
    }

    @Test
    void oneNormalPunchBreaksTheArmor() {
        double punch = Math.min(10_000_000 * BorosDamageRules.taken(0), BorosMitigationInterceptor.MAX_DAMAGE_PER_HIT);
        assertTrue(punch > BorosMitigationInterceptor.MAX_HEALTH * BorosNpcRules.ARMOR_LOSS_SHARE);
    }

    @Test
    void consecutiveNormalPunchesAloneDoNotKillAFullMeteoricBoros() {
        // 47 waves of Normal Punches on a Meteoric Boros with a full tank: torn apart, but he re-forms with
        // enough left for the Collapsing Star Roaring Cannon, as in the manga.
        double perHit = Math.min(10_000_000 * BorosDamageRules.taken(2), BorosMitigationInterceptor.MAX_DAMAGE_PER_HIT);
        double energyAfter = BorosNpcRules.ENERGY - BorosRegeneration.cost(47 * perHit);
        assertTrue(energyAfter >= com.onepunchcrafts.common.skills.boros.BorosConfig.CSRC_MIN_ENERGY, "energy left: " + energyAfter);
    }
}
