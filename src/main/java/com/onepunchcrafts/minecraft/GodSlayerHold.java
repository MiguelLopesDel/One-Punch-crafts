package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.content.SaitamaContent;
import com.onepunchcrafts.network.packet.GarouVfxPacket;
import com.onepunchcrafts.runtime.combat.GodSlayerRules;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * The God Slayer storm's hold on whoever it strikes ({@link GodSlayerRules}). A hold keeps its target
 * where the storm first caught it; any way of getting away (a dash, a teleport, a jump, another mod's
 * movement) is caught after the fact: the target is put back and the storm punishes it with an extra
 * blow. Someone caught in the air or just launched is driven into the ground and pinned there, through
 * the finish. When two barrages meet, the weaker one is broken.
 */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GodSlayerHold {
    private static final String MOB_HOLD_STATE = "onepunchcrafts:god_slayer_hold";

    private static final class Hold {
        final ServerLevel level;
        final LivingEntity target;
        final UUID catcher;
        Vec3 anchor;
        long until;
        long lastPunish = Long.MIN_VALUE / 2;
        boolean buried;

        Hold(ServerLevel level, LivingEntity target, UUID catcher) {
            this.level = level;
            this.target = target;
            this.catcher = catcher;
            this.anchor = target.position();

        }
    }

    private static final Map<UUID, Hold> HOLDS = new HashMap<>();
    private static final Map<UUID, Long> LAUNCHED = new HashMap<>();

    private GodSlayerHold() {}

    /** A launching blow landed (uppercut, side kick, cross): for a moment the target can be pinned. */
    public static void launched(LivingEntity target) {
        if (HelpUtility.isSaitamaServerSide(target)) return;
        LAUNCHED.put(target.getUUID(), target.level().getGameTime() + GodSlayerRules.LAUNCH_TICKS);
    }

    public static boolean isHeld(LivingEntity entity) {
        Hold hold = HOLDS.get(entity.getUUID());
        return !HelpUtility.isSaitamaServerSide(entity) && hold != null && hold.target == entity && entity.level().getGameTime() <= hold.until;
    }

    /** A storm blow landed: holds the target where it is, or drives it into the ground if it was in the air. */
    public static void strike(ServerPlayer catcher, LivingEntity target) {
        if (HelpUtility.isSaitamaServerSide(target)) {
            Hold previous = HOLDS.remove(target.getUUID());
            if (previous != null) restoreMob(previous.target);
            return;
        }
        ServerLevel level = catcher.serverLevel();
        long now = level.getGameTime();
        Hold hold = HOLDS.get(target.getUUID());
        if (hold == null || hold.target != target || !hold.catcher.equals(catcher.getUUID()) || now > hold.until) {
            if (hold != null) restoreMob(hold.target);
            hold = new Hold(level, target, catcher.getUUID());
            freezeMob(target);
            HOLDS.put(target.getUUID(), hold);
            boolean airborne = !target.onGround() && !target.isInWater();
            if (GodSlayerRules.pinnable(airborne, LAUNCHED.getOrDefault(target.getUUID(), Long.MIN_VALUE), now))
                bury(hold);
        }
        hold.until = Math.max(hold.until, now + GodSlayerRules.HOLD_TICKS);
        target.setDeltaMovement(0, hold.buried ? 0 : Math.min(0, target.getDeltaMovement().y), 0);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, GodSlayerRules.HOLD_TICKS, 6, false, false, false));
        target.hasImpulse = true;
        target.hurtMarked = true;
    }

    /**
     * The finish landed on the target. A buried target stays buried a while longer and is not thrown
     * (returns true); anyone else is released, to be thrown off by the blow.
     */
    public static boolean finish(LivingEntity target) {
        if (HelpUtility.isSaitamaServerSide(target)) {
            Hold previous = HOLDS.remove(target.getUUID());
            if (previous != null) restoreMob(previous.target);
            return false;
        }
        Hold hold = HOLDS.get(target.getUUID());
        if (hold == null || hold.target != target) return false;
        if (!hold.buried) {
            HOLDS.remove(target.getUUID());
            restoreMob(target);
            return false;
        }
        hold.until = target.level().getGameTime() + GodSlayerRules.BURIED_AFTER_FINISH;
        hold.level.playSound(null, hold.anchor.x, hold.anchor.y, hold.anchor.z, SoundEvents.GENERIC_EXPLODE,
                SoundSource.PLAYERS, 0.6f, 1.4f);
        groundBurst(hold, 60);
        if (target instanceof ServerPlayer player)
            player.displayClientMessage(Component.translatable("technique.garou.god_slayer.buried"), true);
        return true;
    }

    /** Drops every hold a Garou's storm made (his storm was broken). */
    public static void release(UUID catcher) {
        HOLDS.values().removeIf(hold -> {
            if (!hold.catcher.equals(catcher) || hold.buried) return false;
            restoreMob(hold.target);
            return true;
        });
    }

    /** Pounds the target down onto the ground below it and pins it there; nothing to pin it to, no pin. */
    private static void bury(Hold hold) {
        LivingEntity target = hold.target;
        BlockPos.MutableBlockPos cursor = BlockPos.containing(target.position()).mutable();
        for (int i = 0; i < 12; i++, cursor.move(0, -1, 0)) {
            var chunk = hold.level.getChunkSource().getChunkNow(cursor.getX() >> 4, cursor.getZ() >> 4);
            if (chunk == null) return;
            VoxelShape shape = chunk.getBlockState(cursor).getCollisionShape(hold.level, cursor);
            if (shape.isEmpty()) continue;
            double top = cursor.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
            if (top > target.getY() + 0.01) continue;
            hold.anchor = new Vec3(target.getX(), top, target.getZ());
            hold.buried = true;
            target.fallDistance = 0;
            target.teleportTo(hold.anchor.x, hold.anchor.y, hold.anchor.z);
            hold.level.playSound(null, hold.anchor.x, hold.anchor.y, hold.anchor.z, SoundEvents.ANVIL_LAND,
                    SoundSource.PLAYERS, 0.7f, 0.6f);
            groundBurst(hold, 30);
            if (target instanceof ServerPlayer player)
                player.displayClientMessage(Component.translatable("technique.garou.god_slayer.pinned"), true);
            return;
        }
    }

    private static void groundBurst(Hold hold, int count) {
        BlockState ground = hold.level.getBlockState(BlockPos.containing(hold.anchor.subtract(0, 0.5, 0)));
        if (ground.isAir()) return;
        hold.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground),
                hold.anchor.x, hold.anchor.y + 0.05, hold.anchor.z, count, 0.5, 0.05, 0.5, 0.15);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!LAUNCHED.isEmpty() && event.getServer().getTickCount() % 20 == 0) {
            long now = event.getServer().overworld().getGameTime();
            LAUNCHED.values().removeIf(until -> until < now - 200);
        }
        if (HOLDS.isEmpty()) return;
        // punished after the walk: a punishing blow can meet a barrage and drop holds (a clash)
        java.util.List<Hold> escaped = new java.util.ArrayList<>();
        Iterator<Hold> iterator = HOLDS.values().iterator();
        while (iterator.hasNext()) {
            Hold hold = iterator.next();
            LivingEntity target = hold.target;
            long now = hold.level.getGameTime();
            if (HelpUtility.isSaitamaServerSide(target) || !target.isAlive() || target.isRemoved()
                    || target.level() != hold.level || now > hold.until) {
                restoreMob(target);
                iterator.remove();
                continue;
            }
            double drift = target.position().distanceToSqr(hold.anchor);
            // Stop autonomous brains (including Warden's) and navigation every held tick.
            // Slowness alone does not stop brain actions, attacks or scripted movement.
            if (target instanceof Mob mob) {
                mob.getNavigation().stop();
                mob.setNoAi(true);
                mob.setNoGravity(true);
            }
            if (drift > 0.0025) snap(hold);
            if (!hold.buried && GodSlayerRules.escaped(drift)) escaped.add(hold);
            target.setDeltaMovement(Vec3.ZERO);
            target.hurtMarked = true;
        }
        for (Hold hold : escaped) punish(hold, hold.level.getGameTime());
    }

    private static void snap(Hold hold) {
        hold.target.teleportTo(hold.anchor.x, hold.anchor.y, hold.anchor.z);
        hold.target.setDeltaMovement(Vec3.ZERO);
        hold.target.fallDistance = 0;
    }

    /** Getting away earns an extra blow from the storm, if its Garou is still storming. */
    private static void punish(Hold hold, long now) {
        if (!GodSlayerRules.punishReady(hold.lastPunish, now)) return;
        hold.lastPunish = now;
        if (hold.target instanceof ServerPlayer player)
            player.displayClientMessage(Component.translatable("technique.garou.god_slayer.no_escape"), true);
        ServerPlayer catcher = hold.level.getServer().getPlayerList().getPlayer(hold.catcher);
        if (catcher == null || catcher.level() != hold.level || !catcher.isAlive() || !storming(catcher)) return;
        new MinecraftExecutionSink(catcher).strike(GarouContent.GOD_SLAYER_STORM_STRIKE, hold.target.getStringUUID());
    }

    // ---------------------------------------------------------------- barrage against barrage

    static boolean storming(ServerPlayer player) {
        return HelpUtility.getSkillData(player).getPowerState().abilities().isRunning(GarouContent.TIMELINE_GOD_SLAYER);
    }

    /** A running barrage's strength, or NaN when none runs: Saitama's is unbeatable, a God Slayer's is its form. */
    private static double barrage(ServerPlayer player) {
        var state = HelpUtility.getSkillData(player).getPowerState();
        if (state.abilities().isRunning(SaitamaContent.TIMELINE_CONSECUTIVE_NORMAL_PUNCH)) return Double.POSITIVE_INFINITY;
        if (state.abilities().isRunning(GarouContent.TIMELINE_GOD_SLAYER))
            return MinecraftExecutionSink.garouFormMultiplier(state.tags());
        return Double.NaN;
    }

    /**
     * Before a barrage blow lands on someone also throwing a barrage: the weaker barrage is broken.
     * Returns whether the blow itself is cancelled (its own barrage lost).
     */
    public static boolean clash(ServerPlayer attacker, LivingEntity target, Id strikeId) {
        if (!(target instanceof ServerPlayer defender)) return false;
        boolean barrageBlow = strikeId.equals(GarouContent.GOD_SLAYER_STORM_STRIKE)
                || strikeId.equals(SaitamaContent.NORMAL_BARRAGE_STRIKE);
        if (!barrageBlow) return false;
        double mine = barrage(attacker), theirs = barrage(defender);
        if (Double.isNaN(mine) || Double.isNaN(theirs)) return false;
        // only a God Slayer can be broken: Saitama's barrage never loses
        var outcome = GodSlayerRules.clash(mine, theirs);
        boolean attackerLost = outcome != GodSlayerRules.Clash.STORM_WINS;
        boolean defenderLost = outcome != GodSlayerRules.Clash.OTHER_WINS;
        if (attackerLost && storming(attacker)) breakStorm(attacker, defender);
        if (defenderLost && storming(defender)) breakStorm(defender, attacker);
        Vec3 middle = attacker.getEyePosition().add(defender.getEyePosition()).scale(0.5);
        Vec3 across = defender.position().subtract(attacker.position());
        GarouVfxPacket.broadcast(attacker.serverLevel(), new GarouVfxPacket(attacker.getId(), middle,
                across.lengthSqr() < 1e-6 ? attacker.getLookAngle() : across.normalize(), 1,
                GarouVfxPacket.GOD_SLAYER_HIT, 2));
        attacker.serverLevel().playSound(null, middle.x, middle.y, middle.z, SoundEvents.ANVIL_LAND,
                SoundSource.PLAYERS, 0.8f, 1.5f);
        return attackerLost;
    }

    private static void breakStorm(ServerPlayer garou, ServerPlayer winner) {
        HelpUtility.getSkillData(garou).getPowerState().abilities().cancel(GarouContent.TIMELINE_GOD_SLAYER);
        release(garou.getUUID());
        GarouAnimation.stop(garou);
        GarouVfxPacket.broadcast(garou.serverLevel(), new GarouVfxPacket(garou.getId(), garou.position(),
                garou.getLookAngle(), 0, GarouVfxPacket.GOD_SLAYER_BROKEN, 1));
        Vec3 away = winner.position().subtract(garou.position());
        if (away.lengthSqr() < 1e-6) away = garou.getLookAngle();
        garou.knockback(2.5, away.x, away.z);
        garou.setDeltaMovement(garou.getDeltaMovement().add(0, 0.3, 0));
        garou.hurtMarked = true;
        garou.displayClientMessage(Component.translatable("technique.garou.god_slayer.broken"), true);
    }

    // ---------------------------------------------------------------- leaving by other means

    @SubscribeEvent
    public static void travel(EntityTravelToDimensionEvent event) {
        if (!(event.getEntity() instanceof LivingEntity living) || !isHeld(living)) return;
        event.setCanceled(true);
        Hold hold = HOLDS.get(living.getUUID());
        punish(hold, hold.level.getGameTime());
    }

    /** An operator's teleport wins over the storm. */
    @SubscribeEvent
    public static void command(EntityTeleportEvent.TeleportCommand event) {
        Hold hold = HOLDS.remove(event.getEntity().getUUID());
        if (hold != null) restoreMob(hold.target);
    }

    @SubscribeEvent
    public static void spread(EntityTeleportEvent.SpreadPlayersCommand event) {
        Hold hold = HOLDS.remove(event.getEntity().getUUID());
        if (hold != null) restoreMob(hold.target);
    }

    /** Keep setup in the owning class; the nested holder remains a plain data container. */
    private static void freezeMob(LivingEntity target) {
        if (!(target instanceof Mob mob)) return;
        restoreMob(mob);
        CompoundTag original = new CompoundTag();
        original.putBoolean("no_ai", mob.isNoAi());
        original.putBoolean("no_gravity", mob.isNoGravity());
        mob.getPersistentData().put(MOB_HOLD_STATE, original);
        mob.getNavigation().stop();
        mob.setNoAi(true);
        mob.setNoGravity(true);
    }

    /** Restore original flags, including deliberately disabled AI, on every release path. */
    private static void restoreMob(LivingEntity target) {
        if (!(target instanceof Mob mob) || !mob.getPersistentData().contains(MOB_HOLD_STATE)) return;
        CompoundTag original = mob.getPersistentData().getCompound(MOB_HOLD_STATE);
        mob.setNoAi(original.getBoolean("no_ai"));
        mob.setNoGravity(original.getBoolean("no_gravity"));
        mob.getPersistentData().remove(MOB_HOLD_STATE);
    }

    /** A save made mid-hold must never leave a permanently frozen mob after loading. */
    @SubscribeEvent
    public static void joined(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity living && !isHeld(living))
            restoreMob(living);
    }

    @SubscribeEvent
    public static void left(net.minecraftforge.event.entity.EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof LivingEntity living)) return;
        Hold hold = HOLDS.remove(living.getUUID());
        if (hold != null) restoreMob(hold.target);
        LAUNCHED.remove(living.getUUID());
    }

    @SubscribeEvent
    public static void unloaded(net.minecraftforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) return;
        HOLDS.values().removeIf(hold -> {
            if (hold.level != event.getLevel()) return false;
            restoreMob(hold.target);
            return true;
        });
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent event) {
        for (Hold hold : HOLDS.values()) restoreMob(hold.target);
        HOLDS.clear();
        LAUNCHED.clear();
    }
}
