package com.onepunchcrafts.compat.mowzie;

import com.bobmowzie.mowziesmobs.server.entity.wroughtnaut.EntityWroughtnaut;
import com.onepunchcrafts.compat.encounter.EncounterMemory;
import com.onepunchcrafts.compat.encounter.EncounterOrders;
import com.onepunchcrafts.compat.encounter.EncounterPlaybook;
import com.onepunchcrafts.runtime.encounter.EncounterStallGuard;
import com.onepunchcrafts.runtime.encounter.WroughtnautTactics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * The Ferrous Wroughtnaut, fought by its own rules (see WroughtnautTactics). The fight has three beats:
 * - he wakes it and simply fights it for a while (its armor refuses every blow);
 * - he understands where its weak spot is;
 * - he baits its attacks from the front and, when its axe sticks in the ground, strikes its back.
 */
final class WroughtnautPlaybook implements EncounterPlaybook {
    /** How long he fights it before he understands that its front is all steel (10 s). */
    private static final int TRIAL_TICKS = 200;

    static final String INTRO = "encounter.onepunchcrafts.wroughtnaut.intro";
    static final String INSIGHT = "encounter.onepunchcrafts.wroughtnaut.insight";
    static final String GIVE_UP = "encounter.onepunchcrafts.wroughtnaut.give_up";

    @Override public boolean handles(LivingEntity boss) {
        return boss instanceof EntityWroughtnaut;
    }

    /** Carried off, it could never plant its axe: the only moment its back is open. */
    @Override public boolean carriable(LivingEntity boss) {
        return false;
    }

    @Override public EncounterOrders orders(Mob npc, LivingEntity boss, EncounterMemory memory) {
        var knight = (EntityWroughtnaut) boss;
        long now = npc.level().getGameTime();
        String line = memory.sayOnce(INTRO) ? INTRO : null;
        // Asleep, or still learning: a plain fight. His blows wake it and make it turn on him.
        if (!knight.isActive() || now - memory.startedAt < TRIAL_TICKS)
            return new EncounterOrders(knight, null, false, false, false, line);
        if (line == null && memory.sayOnce(INSIGHT)) line = INSIGHT;

        EncounterStallGuard stall = memory.note("stall", EncounterStallGuard::new);
        if (stall.check(now, (int) Math.ceil(knight.getHealth())) == EncounterStallGuard.Verdict.GIVE_UP) {
            memory.notes.remove("stall");
            return memory.sayOnce(GIVE_UP) ? EncounterOrders.LEAVE.saying(GIVE_UP) : EncounterOrders.LEAVE;
        }
        var plan = WroughtnautTactics.decide(knight.vulnerable, knight.getX(), knight.getZ(), knight.yBodyRot);
        Vec3 spot = new Vec3(plan.x(), knight.getY(), plan.z());
        return switch (plan.move()) {
            // Its axe is stuck: from right behind it, strike.
            case FLANK -> new EncounterOrders(knight, spot, false, false, false, line);
            // Close in front, where it attacks, until it brings the axe down.
            case BAIT -> new EncounterOrders(null, spot, false, false, false, line);
        };
    }
}
