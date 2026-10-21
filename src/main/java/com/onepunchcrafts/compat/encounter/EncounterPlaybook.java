package com.onepunchcrafts.compat.encounter;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/**
 * Knowledge of how to fight one kind of boss from another mod, by that mod's rules. The mod's NPCs ask
 * for orders and carry them out; a playbook never bends the boss's rules, it teaches the NPC to meet them.
 */
public interface EncounterPlaybook {
    /** Whether this playbook knows how to fight this creature. */
    boolean handles(LivingEntity boss);

    /** What `npc` should do against `boss` right now; `memory` is this NPC's memory of this fight. */
    EncounterOrders orders(Mob npc, LivingEntity boss, EncounterMemory memory);

    /** Whether the boss's rules only let explosions (besides players) hurt it: the NPC's blows then detonate. */
    default boolean explosiveBlows(LivingEntity boss) {
        return false;
    }

    /**
     * Whether the NPC may pick the boss up and carry it (it rides the NPC). Bosses that move themselves part by
     * part, like dragons, fight their own movement as a passenger: the NPC clings to them instead.
     */
    default boolean carriable(LivingEntity boss) {
        return !boss.isMultipartEntity();
    }
}
