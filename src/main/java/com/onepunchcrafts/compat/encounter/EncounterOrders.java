package com.onepunchcrafts.compat.encounter;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * What a playbook tells an NPC to do against its boss right now.
 *
 * @param strike     what to hit now (the boss, or something of it, such as a crystal); null to hold
 * @param standAt    where to wait when there is nothing to hit yet; null to fight normally
 * @param disengage  nothing to gain here: leave this boss alone for a while
 * @param provoke    the boss only fights players: give it an EncounterDecoy so it fights the NPC
 * @param grapple    worth grabbing on to (a big flier he would otherwise only chase)
 * @param speech     translation key of a line the NPC says now; null for none
 * @param poke       while waiting, hit this from afar now and then to draw its attacks; null for none
 */
public record EncounterOrders(@Nullable Entity strike, @Nullable Vec3 standAt, boolean disengage, boolean provoke,
                              boolean grapple, @Nullable String speech, @Nullable Entity poke) {
    /** Fight it like anything else. */
    public static final EncounterOrders FIGHT = new EncounterOrders(null, null, false, false, false, null, null);
    public static final EncounterOrders LEAVE = new EncounterOrders(null, null, true, false, false, null, null);

    public EncounterOrders(@Nullable Entity strike, @Nullable Vec3 standAt, boolean disengage, boolean provoke,
                           boolean grapple, @Nullable String speech) {
        this(strike, standAt, disengage, provoke, grapple, speech, null);
    }

    /** Whether the NPC should break off from its boss to deal with something else first. */
    public boolean sideTask(Entity boss) {
        return strike != null && strike != boss || standAt != null;
    }

    public EncounterOrders saying(@Nullable String line) {
        return line == null ? this : new EncounterOrders(strike, standAt, disengage, provoke, grapple, line, poke);
    }
}
