package com.onepunchcrafts.compat.encounter;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.fml.ModList;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The compatibility layer: playbooks for other mods' bosses, registered only when that mod is loaded, so
 * none of them is ever a hard dependency.
 */
public final class EncounterPlaybooks {
    private EncounterPlaybooks() {}

    private static final List<EncounterPlaybook> PLAYBOOKS = new CopyOnWriteArrayList<>();

    public static void register(EncounterPlaybook playbook) {
        PLAYBOOKS.add(playbook);
    }

    /**
     * Registers the playbooks of every supported mod that is present and not registered yet. Classes of absent
     * mods are never loaded. Also called lazily, so a playbook added while the game runs (hotswap) still joins.
     */
    public static synchronized void registerInstalled() {
        if (unavailable) return;
        try {
            if (ModList.get().isLoaded("draconicevolution") && !present("com.onepunchcrafts.compat.draconic"))
                com.onepunchcrafts.compat.draconic.DraconicCompat.register();
            if (ModList.get().isLoaded("mowziesmobs") && !present("com.onepunchcrafts.compat.mowzie"))
                com.onepunchcrafts.compat.mowzie.MowzieCompat.register();
        } catch (LinkageError notLoadable) {
            // A playbook in a package the running game did not have at startup (added by hotswap): the mod's
            // class loader cannot see it until the game restarts. Keep the playbooks already registered.
            unavailable = true;
            com.mojang.logging.LogUtils.getLogger().warn("Encounter playbook not loadable until restart: {}", notLoadable.toString());
        }
    }

    /** Set when a playbook cannot be loaded in this run, so registration is not retried on every lookup. */
    private static boolean unavailable;

    private static boolean present(String compatPackage) {
        for (EncounterPlaybook playbook : PLAYBOOKS) if (playbook.getClass().getPackageName().equals(compatPackage)) return true;
        return false;
    }

    public static EncounterPlaybook find(LivingEntity boss) {
        registerInstalled();
        for (EncounterPlaybook playbook : PLAYBOOKS) if (playbook.handles(boss)) return playbook;
        return null;
    }

    public static EncounterOrders orders(Mob npc, LivingEntity boss, EncounterMemory memory) {
        EncounterPlaybook playbook = boss == null ? null : find(boss);
        return playbook == null ? EncounterOrders.FIGHT : playbook.orders(npc, boss, memory);
    }

    /** Whether an NPC may pick this creature up and carry it (see EncounterPlaybook.carriable). */
    public static boolean carriable(LivingEntity creature) {
        EncounterPlaybook playbook = find(creature);
        return playbook != null ? playbook.carriable(creature) : !creature.isMultipartEntity();
    }

    public static boolean explosiveBlows(LivingEntity boss) {
        EncounterPlaybook playbook = find(boss);
        return playbook != null && playbook.explosiveBlows(boss);
    }

    /**
     * Lands a blow as a real explosion, for bosses whose rules accept only players and explosions. The
     * explosion is caused by the NPC, with no direct entity: the damage type is exactly minecraft:explosion.
     */
    public static boolean explode(Mob npc, LivingEntity boss, float amount) {
        var level = (ServerLevel) npc.level();
        var at = boss.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 2f, .9f);
        boss.invulnerableTime = 0;
        var source = level.damageSources().explosion(npc, null);
        // A multipart boss judges the blow by the part it lands on (a dragon's head takes the full blow):
        // it lands on the part nearest to the NPC.
        if (boss.isMultipartEntity() && boss.getParts() != null) {
            net.minecraft.world.entity.Entity nearest = null;
            double best = Double.MAX_VALUE;
            for (var part : boss.getParts()) {
                double distance = part.distanceToSqr(npc);
                if (distance < best) { best = distance; nearest = part; }
            }
            if (nearest != null) return nearest.hurt(source, amount);
        }
        return boss.hurt(source, amount);
    }
}
