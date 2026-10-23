package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.GarouMonsterizationPacket;
import com.onepunchcrafts.network.packet.GarouVfxPacket;
import com.onepunchcrafts.network.packet.PowerStateSnapshotPacket;
import com.onepunchcrafts.runtime.combat.GarouMonsterizationRules;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Server-owned bodily evolution; divine Cosmic Fear never earns or consumes this progression. */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GarouMonsterization {
    private static final String KEY = "onepunchcrafts:garou_evolution";
    private static final Map<ServerPlayer, Combat> COMBAT = new WeakHashMap<>();
    /** One opponent's fight (GarouEncounterRules): when it began, the last blow traded, struck and counted. */
    private static final class Encounter {
        long first, last, threat = Long.MIN_VALUE / 2, response = Long.MIN_VALUE / 2;
        Encounter(long now) { first = last = now; }
    }
    private static final class Combat {
        final Map<UUID, Encounter> encounters = new LinkedHashMap<>();
        long flurryAt = Long.MIN_VALUE / 2, guardedJabAt = Long.MIN_VALUE / 2;
        UUID flurryTarget;
        int nextHand, projectedStage = -1;
        boolean wasCosmic;
    }
    private GarouMonsterization() {}

    private static boolean garou(ServerPlayer player) {
        return HelpUtility.getSkillData(player).getPowerState().powerSetId().equals(GarouContent.POWER_SET);
    }
    private static boolean cosmic(ServerPlayer player) {
        var tags = HelpUtility.getSkillData(player).getPowerState().tags();
        return tags.contains(GarouContent.TAG_COSMIC) || tags.contains(GarouContent.TAG_ASCENDING);
    }
    private static CompoundTag data(ServerPlayer player) {
        if (!player.getPersistentData().contains(KEY)) player.getPersistentData().put(KEY, new CompoundTag());
        return player.getPersistentData().getCompound(KEY);
    }
    public static int progress(ServerPlayer player) {
        return Math.max(0, Math.min(GarouMonsterizationRules.MAX_PROGRESS, data(player).getInt("progress")));
    }
    /** The highest stage the earned progress has reached. */
    public static int reached(ServerPlayer player) { return GarouMonsterizationRules.stage(progress(player)); }
    /**
     * The stage Garou is in: the one he chose among those he has reached (the wheel entry), or the highest when he
     * has not chosen one. Choosing a lower stage keeps the progress he earned.
     */
    public static int stage(ServerPlayer player) {
        int reached = reached(player);
        CompoundTag data = data(player);
        return data.contains("chosen") ? Math.min(reached, Math.max(0, data.getInt("chosen"))) : reached;
    }
    /** Back to following the highest reached stage. */
    private static void followReached(ServerPlayer player) { data(player).remove("chosen"); }
    public static boolean winged(ServerPlayer player) { return garou(player) && !cosmic(player) && stage(player) >= 3; }

    private static boolean validOpponent(ServerPlayer player, LivingEntity target) {
        return target != player && !target.isSpectator() && !player.isAlliedTo(target)
                && (!(target instanceof ServerPlayer other) || !other.isCreative() && player.canHarmPlayer(other));
    }
    private static boolean opponent(ServerPlayer player, LivingEntity target) {
        return target.isAlive() && validOpponent(player, target);
    }
    private static Encounter encounter(ServerPlayer player, LivingEntity target) {
        Combat combat = COMBAT.computeIfAbsent(player, ignored -> new Combat());
        long now = player.serverLevel().getGameTime();
        Encounter result = combat.encounters.get(target.getUUID());
        if (result == null) {
            if (combat.encounters.size() >= 16) combat.encounters.remove(combat.encounters.keySet().iterator().next());
            result = new Encounter(now);
            combat.encounters.put(target.getUUID(), result);
        }
        result.last = now;
        return result;
    }

    /** Ends the fights whose opponent is gone, has left the 100-block diameter or traded no blow for a minute. */
    private static void forgetEnded(ServerPlayer player, Combat combat, long now) {
        combat.encounters.entrySet().removeIf(entry -> {
            var entity = player.serverLevel().getEntity(entry.getKey());
            double distance = entity instanceof LivingEntity living && living.isAlive()
                    ? Math.sqrt(player.distanceToSqr(living)) : Double.NaN;
            return com.onepunchcrafts.runtime.combat.GarouEncounterRules.over(now, entry.getValue().last, distance);
        });
    }

    /** A survived, meaningful hit or deliberate defense establishes pressure from this opponent. */
    public static void pressure(ServerPlayer player, LivingEntity attacker, float amount) {
        if (!garou(player) || cosmic(player) || !player.isAlive() || player.isCreative()
                || !opponent(player, attacker) || !Float.isFinite(amount)
                || amount < player.getMaxHealth() * 0.04f && !strongOpponent(attacker)) return;
        Encounter e = encounter(player, attacker);
        e.threat = player.serverLevel().getGameTime();
    }

    /**
     * With millions of health, a common creature's blow is never 4% of Garou's life, so a strong one
     * presses him whatever it deals: another character of the mod, or a creature built like a boss.
     */
    private static boolean strongOpponent(LivingEntity attacker) {
        if (attacker instanceof ServerPlayer other)
            return !HelpUtility.getSkillData(other).getPowerState().powerSetId().equals(com.onepunchcrafts.runtime.state.PowerState.NONE)
                    || HelpUtility.isSaitamaServerSide(other);
        return attacker.getMaxHealth() >= 100;
    }

    /** A blow of Garou's advances evolution once this opponent has struck him within the last minute. */
    public static void response(ServerPlayer player, LivingEntity target) { response(player, target, 3); }

    /** As above, worth {@code gain} progress: a blow beyond Garou's strength weathered on time is worth more. */
    public static void response(ServerPlayer player, LivingEntity target, int gain) {
        if (!garou(player) || cosmic(player) || !player.isAlive() || player.isCreative()
                || !validOpponent(player, target) || HelpUtility.isSaitamaServerSide(target)) return;
        Encounter e = encounter(player, target);
        long now = player.serverLevel().getGameTime();
        if (!com.onepunchcrafts.runtime.combat.GarouEncounterRules.counts(now, e.first, e.threat, e.response)) return;
        e.response = now;
        int oldStage = reached(player);
        data(player).putInt("progress", Math.min(GarouMonsterizationRules.MAX_PROGRESS, progress(player) + gain));
        if (reached(player) != oldStage) {
            // No health refill and no interruption of the player's current attack or defense.
            GarouVfxPacket.broadcast(player.serverLevel(), new GarouVfxPacket(player.getId(), player.position(),
                    player.getLookAngle(), 1, GarouVfxPacket.MONSTERIZE, 20));
            player.displayClientMessage(Component.translatable("technique.garou.monsterization.evolved",
                    Component.translatable("hud.onepunchcrafts.garou.monster.stage." + reached(player))), true);
        }
        sync(player);
    }

    /** Unlock up to a physical stage without reducing earned progress or granting cosmic power. */
    public static void unlock(ServerPlayer player, int requestedStage) {
        if (requestedStage < 1 || requestedStage > 4) throw new IllegalArgumentException("Invalid monster stage");
        if (!garou(player)) return;
        data(player).putInt("progress", Math.max(progress(player), GarouMonsterizationRules.threshold(requestedStage)));
        followReached(player);
        COMBAT.computeIfAbsent(player, ignored -> new Combat()).projectedStage = -1;
        tick(player);
    }

    /** Puts Garou at exactly this physical stage (0 is human), lowering earned progress if needed. */
    public static void set(ServerPlayer player, int stage) {
        if (stage < 0 || stage > 4) throw new IllegalArgumentException("Invalid monster stage");
        if (!garou(player)) return;
        data(player).putInt("progress", GarouMonsterizationRules.threshold(stage));
        followReached(player);
        COMBAT.computeIfAbsent(player, ignored -> new Combat()).projectedStage = -1;
        tick(player);
    }

    /**
     * The wheel entry steps through the stages: in creative through all of them (setting the progress to each), in
     * survival through those already reached (human included), back round to the highest, keeping the progress.
     */
    public static void activate(ServerPlayer player) {
        if (!garou(player)) return;
        if (cosmic(player)) {
            player.displayClientMessage(Component.translatable("technique.garou.monsterization.separate"), true);
            return;
        }
        if (player.isCreative()) {
            int next = (stage(player) + 1) % 5;
            data(player).putInt("progress", GarouMonsterizationRules.threshold(next));
            followReached(player);
            tick(player);
        } else if (reached(player) > 0) {
            int next = (stage(player) + 1) % (reached(player) + 1);
            if (next == reached(player)) followReached(player);
            else data(player).putInt("chosen", next);
            tick(player);
        }
        player.displayClientMessage(Component.translatable("technique.garou.monsterization.progress",
                Component.translatable("hud.onepunchcrafts.garou.monster.stage." + stage(player)),
                progress(player), GarouMonsterizationRules.MAX_PROGRESS), true);
    }

    public static void tick(ServerPlayer player) {
        if (!garou(player)) { clear(player); return; }
        Combat combat = COMBAT.computeIfAbsent(player, ignored -> new Combat());
        long now = player.serverLevel().getGameTime();
        if (now % 20 == 0) forgetEnded(player, combat, now);
        int stage = stage(player);
        boolean cosmic = cosmic(player);
        nightVision(player, cosmic || stage >= 1);
        // Migrate an old timed buff without letting its expiration remove our independent form tags.
        var state = HelpUtility.getSkillData(player).getPowerState();
        state.effects().remove(GarouContent.EFFECT_MONSTERIZATION, ignored -> {});
        if (combat.projectedStage != stage || combat.wasCosmic != cosmic) {
            setTags(player, stage, cosmic);
            combat.projectedStage = stage;
            combat.wasCosmic = cosmic;
            sync(player, true);
        }
        if (cosmic || stage < 4 || !player.isAlive() || player.isSpectator() || player.isPassenger() || GodSlayerHold.isHeld(player)) {
            combat.flurryTarget = null;
        } else if (combat.flurryTarget != null && now >= combat.flurryAt + 2 + combat.nextHand * 3) {
            var entity = player.serverLevel().getEntity(combat.flurryTarget);
            if (entity instanceof LivingEntity target && opponent(player, target)
                    && player.distanceToSqr(target) <= 12.25 && GarouCombatSystem.loadedArea(player.serverLevel(),
                    player.blockPosition(), target.blockPosition()) && player.hasLineOfSight(target)
                    && target.getBoundingBox().getCenter().subtract(player.getEyePosition()).normalize()
                        .dot(player.getLookAngle()) >= 0.25) {
                new MinecraftExecutionSink(player).strike(GarouContent.MONSTER_ARM_STRIKE, target.getStringUUID());
            }
            if (++combat.nextHand >= 2) combat.flurryTarget = null;
        }
        if (now % 80 == 0) sync(player);
    }

    /** The lower left hand performs the primary jab while the upper pair keeps its guard. */
    public static void guardedJab(ServerPlayer player, long contactAt) {
        Combat combat = COMBAT.computeIfAbsent(player, ignored -> new Combat());
        combat.guardedJabAt = contactAt;
        sync(player);
    }

    public static void cancelGuardedJab(ServerPlayer player) {
        Combat combat = COMBAT.get(player);
        if (combat == null) return;
        combat.guardedJabAt = Long.MIN_VALUE / 2;
        sync(player);
    }

    /** Two additional hands follow a basic punch; one sequence replaces rather than stacks another. */
    public static void followUp(ServerPlayer player, LivingEntity target) {
        if (!garou(player) || cosmic(player) || stage(player) < 4 || !opponent(player, target)) return;
        Combat combat = COMBAT.computeIfAbsent(player, ignored -> new Combat());
        if (combat.flurryTarget != null) return;
        combat.flurryAt = player.serverLevel().getGameTime() + 1;
        combat.flurryTarget = target.getUUID();
        combat.nextHand = 0;
        sync(player);
    }

    /** The hand currently executing a follow-up, used by its anatomical impact cue. */
    public static int strikingHand(ServerPlayer player) {
        Combat combat = COMBAT.get(player);
        return combat == null ? 0 : combat.nextHand;
    }

    private static void setTags(ServerPlayer player, int stage, boolean cosmic) {
        var tags = HelpUtility.getSkillData(player).getPowerState().tags();
        for (var tag : GarouContent.MONSTER_STAGE_TAGS) while (tags.contains(tag)) tags.remove(tag);
        while (tags.contains(GarouContent.TAG_MONSTER)) tags.remove(GarouContent.TAG_MONSTER);
        if (!cosmic && stage > 0) {
            tags.add(GarouContent.TAG_MONSTER);
            tags.add(GarouContent.MONSTER_STAGE_TAGS.get(stage - 1));
        }
    }
    private static GarouMonsterizationPacket packet(ServerPlayer player) {
        Combat combat = COMBAT.get(player);
        return new GarouMonsterizationPacket(player.getId(), player.getUUID(),
                garou(player) && !cosmic(player) ? stage(player) : 0, progress(player),
                combat == null ? Long.MIN_VALUE / 2 : combat.flurryAt,
                combat == null ? Long.MIN_VALUE / 2 : combat.guardedJabAt,
                GarouCombatSystem.guarding(player));
    }
    public static void refreshCombatPose(ServerPlayer player) {
        if (garou(player) && !cosmic(player) && stage(player) == 4) sync(player);
    }
    private static void sync(ServerPlayer player) { sync(player, false); }
    private static void sync(ServerPlayer player, boolean includeState) {
        NetworkRegister.sendToTrackingAndSelf(player, packet(player));
        if (includeState) NetworkRegister.sendToPlayer(player, new PowerStateSnapshotPacket(PowerStateCodec.encode(
                HelpUtility.getSkillData(player).getPowerState())));
    }
    /**
     * A monster's senses: from the first stage on, Garou sees in the dark. Ours is the only infinite night
     * vision at amplifier 0 (Saitama's is 255), so a potion or another power's is never taken away.
     */
    private static void nightVision(ServerPlayer player, boolean sees) {
        MobEffectInstance current = player.getEffect(MobEffects.NIGHT_VISION);
        boolean ours = current != null && current.isInfiniteDuration() && current.getAmplifier() == 0;
        if (sees && current == null)
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0, false, false, false));
        else if (!sees && ours) player.removeEffect(MobEffects.NIGHT_VISION);
    }

    public static void clear(ServerPlayer player) {
        nightVision(player, false);
        if (COMBAT.remove(player) != null) {
            setTags(player, 0, false);
            NetworkRegister.sendToTrackingAndSelf(player,
                    new GarouMonsterizationPacket(player.getId(), player.getUUID(), 0, 0, Long.MIN_VALUE / 2));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void survived(LivingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSource().getEntity() instanceof LivingEntity attacker
                && event.getAmount() > 0 && player.getHealth() > event.getAmount()) pressure(player, attacker, event.getAmount());
    }
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void resist(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !garou(player) || cosmic(player)) return;
        DamageSource source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypeTags.BYPASSES_EFFECTS)
                || source.getEntity() != null && HelpUtility.isSaitamaServerSide(source.getEntity())) return;
        var strike = source.getEntity() instanceof LivingEntity attacker ? MinecraftDamageAdapter.activeStrike(attacker, player) : null;
        if (strike != null && strike.tier().ordinal() >= com.onepunchcrafts.api.combat.DamageTier.DRAGON.ordinal()) return;
        int stage = stage(player);
        if (!(event.getAmount() > 0) || !Float.isFinite(event.getAmount())
                || event.getAmount() > player.getMaxHealth() * 3) return;
        // Typed damage only: no guesses from an arbitrary mod's display name or generic magic source.
        boolean heat = source.is(DamageTypeTags.IS_FIRE);
        var key = source.typeHolder().unwrapKey().map(k -> k.location().getPath()).orElse("");
        boolean acid = key.equals("acid") || key.equals("acid_damage");
        boolean psychic = key.equals("psychic") || key.equals("psychic_damage");
        if (heat || stage >= 2 && (acid || psychic)) {
            float reduction = (float) GarouMonsterizationRules.heatResistance(stage);
            event.setAmount(event.getAmount() * (1 - reduction));
        }
    }
    @SubscribeEvent public static void clonePlayer(PlayerEvent.Clone event) {
        if (event.getOriginal().getPersistentData().contains(KEY))
            event.getEntity().getPersistentData().put(KEY, event.getOriginal().getPersistentData().getCompound(KEY).copy());
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer observer && event.getTarget() instanceof ServerPlayer target && garou(target))
            NetworkRegister.sendToPlayer(observer, packet(target));
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) COMBAT.remove(player);
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) { COMBAT.remove(player); if (garou(player)) tick(player); }
    }
    @SubscribeEvent public static void death(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) COMBAT.remove(player);
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event) { COMBAT.clear(); }
}
