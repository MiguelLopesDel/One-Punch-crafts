package com.onepunchcrafts.compat.draconic;

import com.brandon3055.draconicevolution.entity.GuardianCrystalEntity;
import com.brandon3055.draconicevolution.entity.guardian.DraconicGuardianEntity;
import com.brandon3055.draconicevolution.entity.guardian.GuardianFightManager;
import com.onepunchcrafts.compat.encounter.EncounterMemory;
import com.onepunchcrafts.compat.encounter.EncounterOrders;
import com.onepunchcrafts.compat.encounter.EncounterPlaybook;
import com.onepunchcrafts.runtime.encounter.ChaosGuardianTactics;
import com.onepunchcrafts.runtime.encounter.EncounterStallGuard;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Chaos Guardian, fought by its own rules (see ChaosGuardianTactics). The fight has three beats:
 * - he meets it and simply attacks it for a while (its crystals refuse every blow);
 * - he notices the crystals and turns on them, drawing the guardian's attacks onto them;
 * - with the crystals gone, he fights it with explosive blows.
 */
final class ChaosGuardianPlaybook implements EncounterPlaybook {
    /** How long he hits it before he understands that it does not work (10 s). */
    private static final int TRIAL_TICKS = 200;
    /**
     * How close to his crystal he waits, on the far side from the guardian: its attacks on him pass through the
     * crystal or burst next to it.
     */
    private static final double GUARD_DISTANCE = 4;
    /** A crystal he could not break this long after it destabilized is skipped for a while (unreachable). */
    private static final int BREAK_TRY_TICKS = 60, SKIP_TICKS = 400;

    static final String INTRO = "encounter.onepunchcrafts.chaos_guardian.intro";
    static final String CRYSTALS = "encounter.onepunchcrafts.chaos_guardian.crystals";

    @Override public boolean handles(LivingEntity boss) {
        return boss instanceof DraconicGuardianEntity;
    }

    /** Its health takes only players' blows and explosions. */
    @Override public boolean explosiveBlows(LivingEntity boss) {
        return true;
    }

    /** Its phases fly it part by part around the arena: it cannot ride anyone, he clings to it instead. */
    @Override public boolean carriable(LivingEntity boss) {
        return false;
    }

    @Override public EncounterOrders orders(Mob npc, LivingEntity boss, EncounterMemory memory) {
        var guardian = (DraconicGuardianEntity) boss;
        // Dying, it takes no more blows and is finished: on to the next opponent.
        if (guardian.getPhaseManager().getCurrentPhase().getType()
                == com.brandon3055.draconicevolution.entity.guardian.control.PhaseType.DYING) return EncounterOrders.LEAVE;
        long now = npc.level().getGameTime();
        String line = memory.sayOnce(INTRO) ? INTRO : null;
        EncounterOrders fight = new EncounterOrders(guardian, null, false, true, true, null);

        GuardianFightManager manager = guardian.getFightManager();
        List<GuardianCrystalEntity> standing = new ArrayList<>();
        if (manager != null) for (GuardianCrystalEntity crystal : manager.getCrystals())
            if (crystal.isAlive() && !crystal.isRemoved()) standing.add(crystal);
        if (manager == null || standing.isEmpty()) return fight.saying(line);
        // At first he just attacks it; only after a while does he see that its crystals refuse every blow.
        if (now - memory.startedAt < TRIAL_TICKS) return fight.saying(line);
        if (line == null && memory.sayOnce(CRYSTALS)) line = CRYSTALS;

        Map<Integer, Long> skipped = memory.note("skipped", HashMap::new);
        skipped.values().removeIf(until -> until <= now);
        EncounterStallGuard stall = memory.note("stall", EncounterStallGuard::new);
        // Nothing has broken for a while: try another crystal. He never gives the guardian up for lesser
        // prey while it lives and its crystals stand.
        if (stall.check(now, standing.size()) != EncounterStallGuard.Verdict.KEEP_GOING) {
            Integer guarded = (Integer) memory.notes.remove("guard");
            if (guarded != null) skipped.put(guarded, now + SKIP_TICKS);
            memory.notes.remove("stall");
        }

        List<ChaosGuardianTactics.Crystal> candidates = new ArrayList<>();
        for (GuardianCrystalEntity crystal : standing) if (!skipped.containsKey(crystal.getId()))
            candidates.add(new ChaosGuardianTactics.Crystal(crystal.getId(), crystal.getX(), crystal.getY(), crystal.getZ(),
                    crystal.getUnstableTime() > 0));
        // Every crystal skipped for now: better any of them than none.
        if (candidates.isEmpty()) for (GuardianCrystalEntity crystal : standing)
            candidates.add(new ChaosGuardianTactics.Crystal(crystal.getId(), crystal.getX(), crystal.getY(), crystal.getZ(),
                    crystal.getUnstableTime() > 0));
        int committed = (Integer) memory.notes.getOrDefault("guard", -1);
        // His decoy (EncounterDecoy) makes the guardian fight him, so someone always draws its attacks.
        var plan = ChaosGuardianTactics.decide(true, candidates, true, committed, npc.getX(), npc.getY(), npc.getZ());
        GuardianCrystalEntity crystal = null;
        for (GuardianCrystalEntity candidate : standing) if (candidate.getId() == plan.crystal()) crystal = candidate;

        return switch (plan.move()) {
            case FIGHT -> fight.saying(line);
            case DISENGAGE -> EncounterOrders.LEAVE.saying(line);
            case BREAK_CRYSTAL -> {
                // A crystal he cannot get at in time is skipped for a while instead of hammered forever.
                if (!Integer.valueOf(plan.crystal()).equals(memory.notes.get("breaking"))) {
                    memory.notes.put("breaking", plan.crystal());
                    memory.notes.put("breakingSince", now);
                } else if (now - (Long) memory.notes.get("breakingSince") > BREAK_TRY_TICKS) {
                    skipped.put(plan.crystal(), now + SKIP_TICKS);
                    memory.notes.remove("breaking");
                }
                yield new EncounterOrders(crystal, null, false, true, false, line);
            }
            case GUARD_CRYSTAL -> {
                memory.notes.put("guard", plan.crystal());
                memory.notes.remove("breaking");
                // The crystal between him and the guardian: what it fires at him passes through the crystal.
                Vec3 away = crystal.position().subtract(guardian.position()).multiply(1, 0, 1);
                away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
                // Waiting does not anger it: now and then he hits it from afar. The crystals refuse the blow, but
                // the guardian takes offence and attacks, towards him and his crystal.
                yield new EncounterOrders(null, crystal.position().add(away.scale(GUARD_DISTANCE)), false, true, false, line, guardian);
            }
        };
    }
}
