package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.runtime.combat.CosmicAwakeningRules;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Locks Cosmic Fear in survival until Garou awakens it ({@link CosmicAwakeningRules}): ten minutes of
 * fighting Saitama, or a 10% chance each time his life falls below 8% while fully monsterized. On
 * awakening the ascension starts by itself; from then on the form is his to take up and put down,
 * until he dies, which takes it and the awakening away. Creative players have it freely, as always.
 */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GarouCosmicAwakening {
    private static final String KEY = "onepunchcrafts:garou_cosmic_awakening";
    /** The ascension the awakening set going restores him fully at its end (later ones keep his share of life). */
    private static final String RESTORE = "onepunchcrafts:garou_cosmic_restore";

    private static final class Fight {
        UUID saitama;
        long start, lastContact;
        int shownMinutes;
    }

    private static final Map<ServerPlayer, Fight> FIGHTS = new WeakHashMap<>();
    private static final Map<ServerPlayer, Double> HEALTH = new WeakHashMap<>();

    private GarouCosmicAwakening() {}

    private static boolean garou(ServerPlayer player) {
        return HelpUtility.getSkillData(player).getPowerState().powerSetId().equals(GarouContent.POWER_SET);
    }

    /** Whether Cosmic Fear may be taken up: always in creative, once awakened in survival. */
    public static boolean available(ServerPlayer player) {
        return player.isCreative() || player.getPersistentData().getBoolean(KEY);
    }

    /** What the locked technique tells the player: how to awaken it, and how far the fight has come. */
    public static Component lockedMessage(ServerPlayer player) {
        Fight fight = FIGHTS.get(player);
        int minutes = fight == null ? 0 : CosmicAwakeningRules.minutes(fight.start, player.serverLevel().getGameTime());
        return Component.translatable("technique.garou.cosmic_fear_mode.locked", minutes);
    }

    public static void tick(ServerPlayer player) {
        if (!garou(player) || player.isCreative() || available(player)) {
            FIGHTS.remove(player);
            HEALTH.remove(player);
            return;
        }
        long now = player.serverLevel().getGameTime();
        Fight fight = FIGHTS.get(player);
        if (fight != null) {
            ServerPlayer saitama = player.server.getPlayerList().getPlayer(fight.saitama);
            boolean going = saitama != null && saitama.isAlive() && saitama.level() == player.level()
                    && saitama.distanceTo(player) <= CosmicAwakeningRules.FIGHT_RANGE
                    && HelpUtility.isSaitamaServerSide(saitama)
                    && CosmicAwakeningRules.fightContinues(fight.lastContact, now);
            if (!going) {
                FIGHTS.remove(player);
            } else if (CosmicAwakeningRules.fightWon(fight.start, now)) {
                awaken(player, "technique.garou.cosmic_fear_mode.awakened.saitama");
                return;
            } else {
                int minutes = CosmicAwakeningRules.minutes(fight.start, now);
                if (minutes > fight.shownMinutes) {
                    fight.shownMinutes = minutes;
                    player.displayClientMessage(Component.translatable("technique.garou.cosmic_fear_mode.fight", minutes), true);
                }
            }
        }
        // at the edge of death, fully monsterized: one chance each time life falls below the line
        double ratio = player.getMaxHealth() <= 0 ? 1 : player.getHealth() / player.getMaxHealth();
        double previous = HEALTH.getOrDefault(player, ratio);
        HEALTH.put(player, ratio);
        if (CosmicAwakeningRules.fellBelowLow(previous, ratio) && player.isAlive()
                && GarouMonsterization.stage(player) >= CosmicAwakeningRules.FULL_MONSTER_STAGE
                && player.getLastHurtByMob() != null && player.getLastHurtByMob() != player
                && player.tickCount - player.getLastHurtByMobTimestamp() <= CosmicAwakeningRules.RECENT_BLOW_TICKS
                && CosmicAwakeningRules.answers(player.getRandom().nextDouble()))
            awaken(player, "technique.garou.cosmic_fear_mode.awakened.limit");
    }

    /** Unlocks the form and sets the ascension going at once (it shields him from all harm meanwhile). */
    private static void awaken(ServerPlayer player, String reason) {
        player.getPersistentData().putBoolean(KEY, true);
        player.getPersistentData().putBoolean(RESTORE, true);
        FIGHTS.remove(player);
        HEALTH.remove(player);
        player.displayClientMessage(Component.translatable(reason), false);
        var tags = HelpUtility.getSkillData(player).getPowerState().tags();
        if (!tags.contains(GarouContent.TAG_COSMIC) && !tags.contains(GarouContent.TAG_ASCENDING))
            MinecraftPowerDispatcher.activate(player, GarouContent.COSMIC_FEAR_MODE);
    }

    /** At the end of an ascension: whether it was the awakening's, which restores him fully (asked once). */
    public static boolean consumeRestore(ServerPlayer player) {
        if (!player.getPersistentData().getBoolean(RESTORE)) return false;
        player.getPersistentData().remove(RESTORE);
        return true;
    }

    // ---------------------------------------------------------------- a fight with Saitama: any blow traded

    /** Sees every blow between Garou and Saitama, even those Saitama's immunity cancels. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void blow(LivingAttackEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (event.getEntity() instanceof ServerPlayer target && attacker instanceof ServerPlayer source) {
            if (HelpUtility.isSaitamaServerSide(source)) contact(target, source);
            else if (HelpUtility.isSaitamaServerSide(target)) contact(source, target);
        }
    }

    private static void contact(ServerPlayer garou, ServerPlayer saitama) {
        if (garou == saitama || !garou(garou) || garou.isCreative() || available(garou)) return;
        long now = garou.serverLevel().getGameTime();
        Fight fight = FIGHTS.get(garou);
        if (fight == null || !fight.saitama.equals(saitama.getUUID())
                || !CosmicAwakeningRules.fightContinues(fight.lastContact, now)) {
            fight = new Fight();
            fight.saitama = saitama.getUUID();
            fight.start = now;
            FIGHTS.put(garou, fight);
        }
        fight.lastContact = now;
    }

    // ---------------------------------------------------------------- death takes it away

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void death(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || !garou(player)) return;
        FIGHTS.remove(player);
        HEALTH.remove(player);
        if (player.isCreative()) return;
        player.getPersistentData().remove(KEY);
        player.getPersistentData().remove(RESTORE);
        // leaves the form before the power state is carried over to the respawned player
        var state = HelpUtility.getSkillData(player).getPowerState();
        var sink = new MinecraftExecutionSink(player);
        state.effects().remove(GarouContent.EFFECT_COSMIC_FEAR, sink::effect);
        state.effects().remove(GarouContent.EFFECT_COSMIC_ASCENSION, sink::effect);
        state.tags().remove(GarouContent.TAG_COSMIC);
        state.tags().remove(GarouContent.TAG_ASCENDING);
        state.tags().remove(GarouContent.TAG_MODE_SAITAMA);
    }

    /** Coming back from the End keeps the awakening; a death already removed it. */
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        CompoundTag old = event.getOriginal().getPersistentData();
        if (!event.isWasDeath() && old.getBoolean(KEY)) event.getEntity().getPersistentData().putBoolean(KEY, true);
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent event) {
        FIGHTS.clear();
        HEALTH.clear();
    }
}
