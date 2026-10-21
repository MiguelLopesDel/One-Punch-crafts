package com.onepunchcrafts.common.mixin;

import net.minecraft.world.damagesource.CombatTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Vanilla's own combat state: a blow from a living entity starts it, and it ends 15 seconds after the last blow
 * (CombatTracker.RESET_COMBAT_STATUS_TIME) or when the entity dies.
 */
@Mixin(CombatTracker.class)
public interface CombatTrackerAccessor {
    @Accessor("inCombat")
    boolean onePunchCrafts$inCombat();
}
