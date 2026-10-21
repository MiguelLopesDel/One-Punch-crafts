package com.onepunchcrafts.common.skills.boros;

import com.onepunchcrafts.common.damage.DamageSourceMod;
import com.onepunchcrafts.common.nuclear.BlastTerrainBatch;
import com.onepunchcrafts.common.nuclear.NuclearCarver;
import com.onepunchcrafts.common.nuclear.LoadedRay;
import com.onepunchcrafts.ServerConfig;
import net.minecraft.world.level.ClipContext;
import com.onepunchcrafts.common.damage.DamagesRegistry;
import com.onepunchcrafts.common.skills.Skill;
import com.onepunchcrafts.common.skills.SkillExecutionResult;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.AnimationPacket;
import com.onepunchcrafts.network.packet.BorosCsrcVfxPacket;
import com.onepunchcrafts.network.packet.ScreenEffectPacket;
import com.onepunchcrafts.util.HelpUtility;
import com.onepunchcrafts.util.TickScheduler;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class BorosCollapsingStarCannon implements Skill {
    private final BorosPack pack;
    private java.util.function.BooleanSupplier castAllowed = () -> true;

    /** NPC and player casts share the beam, crater worker, damage pulses and client shader. */
    public static void castNpc(ServerLevel level, LivingEntity caster, float powerScale,
                               java.util.function.BooleanSupplier valid) {
        BorosCollapsingStarCannon cast = new BorosCollapsingStarCannon(null);
        cast.castAllowed = valid;
        cast.fireUltimate(level, caster, powerScale);
    }
    private static final int BEAM_SAMPLES = 260;
    private static final double BEAM_STEP = 1.0;
    // Timeline shared with the client post shader: charge -> release. The
    // charge matches the anime cut: buildup, the heartbeat double-thump, the
    // ducked-music pause, then the shout lands right before the release
    // (csrc_charge.ogg is 4.2s and ends exactly where the shout begins).
    private static final int CHARGE_TICKS = 90;
    private static final int FIRE_TICKS = 44;
    // Destruction is processed by resumable stages with a per-tick time budget
    // (resumable stages). The budget is adaptive: we measure the
    // real interval between our destruction ticks — if the server is keeping
    // 20 TPS we ramp the budget up to eat blocks as fast as possible, and the
    // moment ticks start stretching we back off. Batched relighting can still
    // exceed a time slice, so changed chunks also have a shared hard limit.
    private static final long RELEASE_NANO_BUDGET = 6_000_000L;
    private static final long START_TICK_BUDGET = 6_000_000L;
    private static final long MIN_TICK_BUDGET = 2_000_000L;
    private static final long MAX_TICK_BUDGET = 8_000_000L;
    private static final long HEALTHY_TICK_NANOS = 53_000_000L;
    private static final long LAGGING_TICK_NANOS = 58_000_000L;
    private static final double DIRECT_DAMAGE_MULTIPLIER = com.onepunchcrafts.runtime.combat.BorosDamageRules.CSRC_DIRECT;
    private static final double BACKBLAST_DAMAGE_MULTIPLIER = com.onepunchcrafts.runtime.combat.BorosDamageRules.CSRC_BACKBLAST;
    private static final double SHOCKWAVE_DAMAGE_MULTIPLIER = com.onepunchcrafts.runtime.combat.BorosDamageRules.CSRC_SHOCKWAVE;
    private static final float MIN_DIRECT_DAMAGE = com.onepunchcrafts.runtime.combat.BorosDamageRules.CSRC_MIN_DIRECT;
    private static final float MIN_BACKBLAST_DAMAGE = com.onepunchcrafts.runtime.combat.BorosDamageRules.CSRC_MIN_BACKBLAST;
    private static final float MIN_SHOCKWAVE_DAMAGE = com.onepunchcrafts.runtime.combat.BorosDamageRules.CSRC_MIN_SHOCKWAVE;
    // Sustained area damage: pulses cover the whole destruction footprint for
    // AS LONG AS blocks are still being destroyed (nothing walks out of the
    // blast), and keep biting with falloff well past the visible craters —
    // it is area damage after all. MIN is a floor, MAX a safety cap.
    private static final int AREA_DAMAGE_MIN_PULSES = com.onepunchcrafts.runtime.combat.BorosDamageRules.CSRC_MIN_PULSES;
    private static final int AREA_DAMAGE_MAX_PULSES = com.onepunchcrafts.runtime.combat.BorosDamageRules.CSRC_MAX_PULSES;
    private static final long AREA_DAMAGE_INTERVAL_MS = com.onepunchcrafts.runtime.combat.BorosDamageRules.CSRC_PULSE_INTERVAL_MS;
    private static final double CORRIDOR_DAMAGE_RADIUS = 20.0;
    private static final double CORRIDOR_DAMAGE_OUTER = 48.0;
    private static final double AREA_DAMAGE_MIN_FALLOFF = 0.10;

    public BorosCollapsingStarCannon(BorosPack pack) {
        this.pack = pack;
    }

    @Override
    public SkillExecutionResult execute(Player player) {
        if (pack.getConfig().isExhausted() && !player.isCreative()) {
            player.sendSystemMessage(Component.translatable("skill.boros.csrc.no_energy"));
            return SkillExecutionResult.CONTINUE;
        }

        if (!pack.isMeteoricBurstActive() || pack.getCurrentForm() != 2) {
            player.sendSystemMessage(Component.translatable("skill.boros.csrc.requires_burst"));
            return SkillExecutionResult.CONTINUE;
        }

        // "All my remaining energy": spend whatever Boros has, and let the beam's
        // power scale with it — a half-full cast is a leaner beam, not a fixed one.
        float powerScale = 1.0f;
        if (!player.isCreative()) {
            float spent = pack.consumeAllEnergy(BorosConfig.CSRC_MIN_ENERGY);
            if (spent < 0f) {
                player.sendSystemMessage(Component.translatable("skill.boros.csrc.insufficient_energy"));
                return SkillExecutionResult.CONTINUE;
            }
            powerScale = Mth.clamp(spent / BorosConfig.MAX_ENERGY, 0.4f, 1.0f);
        }

        if (player.level() instanceof ServerLevel serverLevel) {
            fireUltimate(serverLevel, player, powerScale);
        }

        if (!player.isCreative()) {
            pack.setMeteoricBurstActive(false);
            pack.setCurrentForm((short) 1);
        }

        return SkillExecutionResult.CONTINUE;
    }

    private void fireUltimate(ServerLevel level, LivingEntity player, float powerScale) {
        // Lock aim and position at the start of the charge, like Boros planting
        // himself for the release; the client shader follows the same timeline.
        Vec3 look = player.getLookAngle().normalize();
        Vec3 start = player instanceof com.onepunchcrafts.common.entity.BorosEntity
                ? player.position().add(0,player.getBbHeight()*.75,0).add(look.scale(.8))
                : player.getEyePosition().add(look.scale(1.5));
        Vec3 end = start.add(look.scale((BEAM_SAMPLES - 1) * BEAM_STEP));
        Vec3 impact = LoadedRay.reach(level, new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));

        if (player instanceof Player controlled)
            controlled.sendSystemMessage(Component.translatable("skill.boros.csrc.fire"));
        if (player instanceof ServerPlayer serverPlayer) {
            NetworkRegister.sendToPlayer(serverPlayer, new ScreenEffectPacket(18.0f, CHARGE_TICKS + FIRE_TICKS + 40, 0.58f));
        }

        playCharge(level, player, look);
        sendCinematicVfx(level, player, start, look, impact);

        TickScheduler.scheduleFromHere(Duration.ofMillis(CHARGE_TICKS * 50L),
                () -> releaseBeam(level, player, start, look, impact, powerScale));
    }

    private void releaseBeam(ServerLevel level, LivingEntity player, Vec3 start, Vec3 look, Vec3 beamEnd, float powerScale) {
        if (player.isRemoved() || !player.isAlive() || player.level() != level) return;
        // A charged action belongs to the Pack instance that started it. A
        // character switch invalidates it before it can release as the new one.
        if (!castAllowed.getAsBoolean()) return;
        if (player instanceof Player controlled && HelpUtility.getSkillData(controlled).getSkillPack() != pack) return;

        // Beam width and damage scale with energy. The crater radius is always
        // twice the configured nuclear radius; the beam ends at its locked hit.
        double baseRadius = 6.5 * powerScale;
        double beamLength = Math.max(0.01, start.distanceTo(beamEnd));
        int impactRadius = ServerConfig.NUCLEAR_CRATER_RADIUS.get() * 2;
        double baseAttack = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float damage = (float) (Math.max(MIN_DIRECT_DAMAGE, baseAttack * DIRECT_DAMAGE_MULTIPLIER) * powerScale);
        float backblastDamage = (float) (Math.max(MIN_BACKBLAST_DAMAGE, baseAttack * BACKBLAST_DAMAGE_MULTIPLIER) * powerScale);
        float shockwaveDamage = (float) (Math.max(MIN_SHOCKWAVE_DAMAGE, baseAttack * SHOCKWAVE_DAMAGE_MULTIPLIER) * powerScale);

        // Kept well below the shout/soundtrack so the voice leads the mix.
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.5f, 0.55f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.3f, 0.4f);

        Vec3 core = player.position().add(0, player.getBbHeight() * (player instanceof com.onepunchcrafts.common.entity.BorosEntity ? .75 : .62), 0).add(look.scale(0.35));
        Vec3 impact = beamEnd;
        DamageSource csrcSource = csrcDamageSource(level, player);

        // Sparse debris particles along the path; the shader owns the beam.
        for (int i = 0; i * BEAM_STEP <= beamLength; i += 3) {
            double progress = i * BEAM_STEP / beamLength;
            drawBeam(level, start.add(look.scale(i * BEAM_STEP)), baseRadius + progress * 11.5, i);
        }

        damageEntitiesAlongBeam(level, player, csrcSource, start, look, beamLength, baseRadius, damage);

        // The release flash stays at the hands; the only broad crater belongs
        // to the beam's actual hit point. Its worker-built sections replace the
        // old per-column muzzle and impact stages.
        emitServerCinematicVfx(level, player, start, look, impact);
        boolean editTerrain = player instanceof Player || net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(level, player);
        java.util.function.BooleanSupplier craterDone = editTerrain ? NuclearCarver.startImpact(
                level, BlockPos.containing(impact), impactRadius) : () -> true;
        AtomicBoolean trenchRunning = new AtomicBoolean(editTerrain);
        if (editTerrain) scheduleDestructionPipeline(level, List.of(),
                List.of(new BeamTrenchStage(start, look, baseRadius, beamLength)), trenchRunning);
        finishImpact(level, player, impact, look);
        damageCasterBackblast(level, player, csrcSource, core, 6.0, backblastDamage);
        damageShockwave(level, player, csrcSource, impact, Math.max(1, impactRadius), shockwaveDamage);
        schedulePeriodicAreaDamage(level, player, csrcSource, impact, Math.max(1, impactRadius),
                start, look, beamLength, shockwaveDamage, () -> trenchRunning.get() || !craterDone.getAsBoolean());
        Vec3 recoil = look.scale(-2.6).add(0, 0.35, 0);
        player.setDeltaMovement(player.getDeltaMovement().add(recoil));
        player.hurtMarked = true;
    }

    private void sendCinematicVfx(ServerLevel level, LivingEntity player, Vec3 start, Vec3 look, Vec3 impact) {
        double range = start.distanceTo(impact);
        BorosCsrcVfxPacket vfxPacket = new BorosCsrcVfxPacket(player.getId(), start, look, range,
                CHARGE_TICKS, FIRE_TICKS, impact, ServerConfig.NUCLEAR_CRATER_RADIUS.get() * 2.0);

        for (ServerPlayer serverPlayer : level.getServer().getPlayerList().getPlayers()) {
            if (serverPlayer.level() == level && serverPlayer.distanceToSqr(player) <= 512.0D * 512.0D) {
                NetworkRegister.sendToPlayer(serverPlayer, vfxPacket);
                if (player instanceof Player)
                    NetworkRegister.sendToPlayer(serverPlayer, new AnimationPacket(player.getStringUUID(), "csrc_charge_release"));
            }
        }

        if (player instanceof Player)
            TickScheduler.scheduleFromHere(Duration.ofMillis((CHARGE_TICKS + FIRE_TICKS) * 50L + 600L),
                    () -> NetworkRegister.sendToAllClients(new AnimationPacket(player.getStringUUID(), "stop")));
    }

    private void emitServerCinematicVfx(ServerLevel level, LivingEntity player, Vec3 start, Vec3 look, Vec3 impact) {
        Vec3 core = player.position().add(0, player.getBbHeight() * (player instanceof com.onepunchcrafts.common.entity.BorosEntity ? .75 : .62), 0).add(look.scale(0.35));
        level.sendParticles(ParticleTypes.FLASH, core.x, core.y, core.z, 5, 0.25, 0.25, 0.25, 0.0);
        level.sendParticles(ParticleTypes.END_ROD, core.x, core.y, core.z, 220, 1.6, 1.2, 1.6, 0.38);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, core.x, core.y, core.z, 180, 1.4, 1.0, 1.4, 0.7);
        level.sendParticles(ParticleTypes.DRAGON_BREATH, core.x, core.y, core.z, 160, 1.8, 1.2, 1.8, 0.16);

        emitParticleRing(level, core, look, 2.6, 72, ParticleTypes.END_ROD, 0.04);
        emitParticleRing(level, core.add(look.scale(0.6)), look, 5.2, 104, ParticleTypes.ELECTRIC_SPARK, 0.26);
        emitParticleRing(level, core.add(look.scale(1.2)), look, 8.5, 132, ParticleTypes.SOUL_FIRE_FLAME, 0.12);

        double range = start.distanceTo(impact);
        int samples = Math.max(24, Math.min(90, (int) (range / 3.0)));
        for (int i = 0; i <= samples; i++) {
            double progress = (double) i / samples;
            Vec3 pos = start.add(look.scale(range * progress));
            double radius = 0.9 + progress * 5.5;

            level.sendParticles(ParticleTypes.END_ROD,
                    pos.x, pos.y, pos.z,
                    10, radius * 0.10, radius * 0.10, radius * 0.10, 0.18);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    pos.x, pos.y, pos.z,
                    8, radius * 0.14, radius * 0.14, radius * 0.14, 0.12);

            if (i % 4 == 0) {
                emitParticleRing(level, pos, look, radius * 0.8, 36, ParticleTypes.ELECTRIC_SPARK, 0.18);
            }
        }
    }

    private void emitParticleRing(ServerLevel level, Vec3 center, Vec3 normal, double radius, int points,
                                  net.minecraft.core.particles.SimpleParticleType particle, double speed) {
        Vec3 side = normal.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 0.001) side = normal.cross(new Vec3(1, 0, 0));
        side = side.normalize();
        Vec3 up = side.cross(normal).normalize();

        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            Vec3 offset = side.scale(Math.cos(angle) * radius).add(up.scale(Math.sin(angle) * radius));
            level.sendParticles(particle,
                    center.x + offset.x, center.y + offset.y, center.z + offset.z,
                    1, 0.02, 0.02, 0.02, speed);
        }
    }

    private void playCharge(ServerLevel level, LivingEntity player, Vec3 look) {
        // Ambient support only: the charge soundtrack (heartbeat) carries the
        // scene, so the vanilla layers stay quiet under it.
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 1.0f, 0.35f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.7f, 0.45f);
        scheduleAfterTicks(CHARGE_TICKS / 2, () -> level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 1.1f, 0.65f));

        // Sustained implosion vortex: energy motes stream inward for the whole
        // charge, tightening and accelerating as the star condenses.
        AtomicInteger pulses = new AtomicInteger();
        TickScheduler.scheduleWithCondition(Duration.ofMillis(100), () -> {
            if (!castAllowed.getAsBoolean() || player.isRemoved() || player.level() != level) return true;
            int pulse = pulses.incrementAndGet();
            double progress = Math.min(1.0, pulse * 2.0 / CHARGE_TICKS);
            Vec3 center = player.getEyePosition().add(player.getLookAngle().scale(1.2));

            int points = 10 + (int) (26 * progress);
            double radius = 7.5 - 5.8 * progress;
            for (int i = 0; i < points; i++) {
                double angle = (Math.PI * 2.0 * i) / points + pulse * 0.35;
                double yOffset = Math.sin(angle * 3.0 + pulse * 0.5) * 1.4;
                Vec3 spawn = center.add(Math.cos(angle) * radius, yOffset, Math.sin(angle) * radius);
                Vec3 inward = center.subtract(spawn).normalize();
                level.sendParticles(i % 3 == 0 ? ParticleTypes.END_ROD : ParticleTypes.DRAGON_BREATH,
                        spawn.x, spawn.y, spawn.z,
                        0, inward.x, inward.y, inward.z, 0.55 + progress * 0.5);
            }

            if (pulse % 5 == 0) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        center.x, center.y, center.z,
                        8, 0.4 + progress, 0.4 + progress, 0.4 + progress, 0.05);
            }

            return pulse * 2 >= CHARGE_TICKS || !player.isAlive();
        });
    }

    private void drawBeam(ServerLevel level, Vec3 pos, double radius, int sampleIndex) {
        level.sendParticles(ParticleTypes.DRAGON_BREATH,
                pos.x, pos.y, pos.z,
                12, radius * 0.16, radius * 0.16, radius * 0.16, 0.12);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                pos.x, pos.y, pos.z,
                8, radius * 0.12, radius * 0.12, radius * 0.12, 0.1);

        if (sampleIndex % 2 == 0) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    pos.x, pos.y, pos.z,
                    8, radius * 0.22, radius * 0.22, radius * 0.22, 0.18);
        }

        if (sampleIndex % 8 == 0) {
            level.sendParticles(ParticleTypes.EXPLOSION,
                    pos.x, pos.y, pos.z,
                    1, radius * 0.05, radius * 0.05, radius * 0.05, 0.0);
        }
    }

    /** The CSRC damage type bypasses armor/shields/effects/resistance (see OneDamageProvider). */
    private DamageSource csrcDamageSource(ServerLevel level, LivingEntity player) {
        Holder.Reference<DamageType> holder = level.registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(DamagesRegistry.CSRC);
        return new DamageSourceMod(holder, player, player);
    }

    /**
     * Gimmick invulnerabilities (mobs whose hurt() only accepts hits on a weak
     * spot / from a certain angle, e.g. Mowzie's Ferrous Wroughtnaut) do not
     * survive a collapsing star: if the CSRC source is rejected, fall back to
     * the out-of-world source and finally to a direct health cut. Command
     * invulnerability and creative/spectator players stay respected.
     */
    private void pierceDefenses(ServerLevel level, LivingEntity entity, DamageSource source, float damage) {
        entity.invulnerableTime = 0;
        if (entity.hurt(source, damage)) return;
        if (entity.isInvulnerable() || !entity.isAlive()) return;
        if (entity instanceof Player target && (target.isCreative() || target.isSpectator())) return;

        entity.invulnerableTime = 0;
        if (entity.hurt(level.damageSources().fellOutOfWorld(), damage)) return;

        entity.setHealth(entity.getHealth() - Math.max(1.0f, damage));
        if (entity.getHealth() <= 0.0f) {
            entity.die(source);
        }
    }

    private void damageEntitiesAlongBeam(ServerLevel level, LivingEntity player, DamageSource source, Vec3 start, Vec3 look,
                                         double beamLength, double baseRadius, float damage) {
        Vec3 end = start.add(look.scale(beamLength));
        AABB corridor = new AABB(start, end).inflate(baseRadius + 12.5);
        for (Entity entity : level.getEntities(player, corridor)) {
            if (!(entity instanceof LivingEntity living)) continue;

            Vec3 center = entity.position().add(0, entity.getBbHeight() * 0.5, 0);
            double along = Math.max(0.0, Math.min(beamLength, center.subtract(start).dot(look)));
            double radiusHere = baseRadius + (along / beamLength) * 11.5 + entity.getBbWidth() * 0.5;
            if (center.distanceTo(start.add(look.scale(along))) > radiusHere) continue;

            pierceDefenses(level, living, source, damage);
            Vec3 knockback = look.scale(9.0);
            living.setDeltaMovement(knockback.x, 2.2, knockback.z);
            living.hurtMarked = true;
        }
    }

    /**
     * While the craters are still being carved, damage pulses sweep the whole
     * footprint (beam corridor + impact disc) so mobs cannot
     * simply walk out between the release and the end of the destruction; the
     * pulses reach past the visible craters with distance falloff.
     */
    private void schedulePeriodicAreaDamage(ServerLevel level, LivingEntity player, DamageSource source,
                                            Vec3 impactCenter, double impactRadius,
                                            Vec3 start, Vec3 look, double beamLength, float pulseDamage,
                                            java.util.function.BooleanSupplier destructionRunning) {
        AtomicInteger pulses = new AtomicInteger();
        TickScheduler.scheduleWithCondition(Duration.ofMillis(AREA_DAMAGE_INTERVAL_MS), () -> {
            int pulse = pulses.incrementAndGet();
            // Later pulses soften so stragglers at the fringe are mauled, not
            // necessarily one-shot, while anything inside keeps being erased.
            float scale = pulse <= com.onepunchcrafts.runtime.combat.BorosDamageRules.CSRC_FULL_PULSES
                    ? 1.0f : com.onepunchcrafts.runtime.combat.BorosDamageRules.CSRC_SOFT_PULSE;
            damageDisc(level, player, source, impactCenter, impactRadius, impactRadius * 1.25, pulseDamage * scale);
            damageCorridor(level, player, source, start, look, beamLength, pulseDamage * scale);
            // Keep pulsing for the whole life of the destruction pipeline.
            boolean done = !destructionRunning.getAsBoolean() && pulse >= AREA_DAMAGE_MIN_PULSES;
            return done || pulse >= AREA_DAMAGE_MAX_PULSES;
        });
    }

    private void damageDisc(ServerLevel level, LivingEntity player, DamageSource source, Vec3 center,
                            double fullRadius, double outerRadius, float damage) {
        AABB area = new AABB(center.x - outerRadius, center.y - 72.0, center.z - outerRadius,
                center.x + outerRadius, center.y + 96.0, center.z + outerRadius);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != player && e.isAlive())) {
            double dx = entity.getX() - center.x;
            double dz = entity.getZ() - center.z;
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > outerRadius) continue;

            double strength = dist <= fullRadius
                    ? 1.0
                    : Math.max(AREA_DAMAGE_MIN_FALLOFF,
                        1.0 - (dist - fullRadius) / Math.max(1.0, outerRadius - fullRadius));
            hurtWithPulse(level, entity, source, (float) (damage * strength), center, strength);
        }
    }

    private void damageCorridor(ServerLevel level, LivingEntity player, DamageSource source,
                                Vec3 start, Vec3 look, double beamLength, float damage) {
        Vec3 end = start.add(look.scale(beamLength));
        AABB corridor = new AABB(start, end).inflate(CORRIDOR_DAMAGE_OUTER);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, corridor, e -> e != player && e.isAlive())) {
            Vec3 center = entity.position().add(0, entity.getBbHeight() * 0.5, 0);
            double along = Math.max(0.0, Math.min(beamLength, center.subtract(start).dot(look)));
            double dist = center.distanceTo(start.add(look.scale(along)));
            if (dist > CORRIDOR_DAMAGE_OUTER) continue;

            double strength = dist <= CORRIDOR_DAMAGE_RADIUS
                    ? 1.0
                    : Math.max(AREA_DAMAGE_MIN_FALLOFF,
                        1.0 - (dist - CORRIDOR_DAMAGE_RADIUS) / (CORRIDOR_DAMAGE_OUTER - CORRIDOR_DAMAGE_RADIUS));
            hurtWithPulse(level, entity, source, (float) (damage * strength), start.add(look.scale(along)), strength);
        }
    }

    private void hurtWithPulse(ServerLevel level, LivingEntity entity, DamageSource source, float damage, Vec3 from, double strength) {
        pierceDefenses(level, entity, source, damage);
        Vec3 away = entity.position().subtract(from);
        away = away.lengthSqr() < 0.001 ? new Vec3(0, 1, 0) : away.normalize();
        entity.setDeltaMovement(entity.getDeltaMovement()
                .add(away.x * 1.1 * strength, 0.45 * strength, away.z * 1.1 * strength));
        entity.hurtMarked = true;
    }

    private boolean shouldDisintegrate(ServerLevel level, BlockPos pos, BlockState state, Vec3 center, double radius, float power) {
        if (state.isAir() || state.is(Blocks.BEDROCK) || state.getDestroySpeed(level, pos) < 0) return false;

        double dx = pos.getX() + 0.5 - center.x;
        double dy = pos.getY() + 0.5 - center.y;
        double dz = pos.getZ() + 0.5 - center.z;
        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > radius * radius) return false;

        double falloff = 1.0 - Math.sqrt(distSq) / radius;
        if (falloff > 0.42 && power >= 400.0f) return true;

        float resistance = Math.min(state.getBlock().getExplosionResistance(), 1200.0f);
        return power * falloff > resistance * 0.08f;
    }

    private void damageCasterBackblast(ServerLevel level, LivingEntity player, DamageSource source, Vec3 center, double radius, float damage) {
        AABB area = new AABB(center.subtract(radius, radius * 0.55, radius), center.add(radius, radius * 0.55, radius));
        List<LivingEntity> entities = level.getEntitiesOfClass(LivingEntity.class, area, e -> e != player && e.isAlive());
        for (LivingEntity entity : entities) {
            double distance = entity.position().add(0, entity.getBbHeight() * 0.5, 0).distanceTo(center);
            if (distance > radius) continue;

            double falloff = 1.0 - distance / radius;
            pierceDefenses(level, entity, source, (float) (damage * Math.max(0.45, falloff)));
            Vec3 away = entity.position().subtract(player.position());
            if (away.lengthSqr() < 0.001) away = player.getLookAngle().scale(-1);
            Vec3 knockback = away.normalize().scale(10.0 * Math.max(0.45, falloff));
            entity.setDeltaMovement(entity.getDeltaMovement().add(knockback.x, 4.0 * Math.max(0.45, falloff), knockback.z));
            entity.hurtMarked = true;
        }
    }

    private static final TicketType<Long> DESTRUCTION_TICKET = TicketType.create(
            "onepunchcrafts_csrc", Long::compareTo, 100);
    private static long nextTicketId;

    /** Requests only missing chunks encountered by the resumable stages. */
    private static final class ChunkRequests {
        private final ServerLevel level;
        private final long id = ++nextTicketId;
        private final java.util.Set<ChunkPos> pending = new java.util.LinkedHashSet<>();
        private final java.util.Map<ChunkPos, Long> held = new java.util.LinkedHashMap<>();

        ChunkRequests(ServerLevel level, AtomicBoolean running) {
            this.level = level;
            TickScheduler.scheduleWithCondition(Duration.ofMillis(50), () -> {
                long now = level.getGameTime();
                if (!running.get()) { close(); return true; }
                var iterator = held.entrySet().iterator();
                while (iterator.hasNext()) {
                    var entry = iterator.next();
                    if (now - entry.getValue() >= 8
                            && level.getChunkSource().getChunkNow(entry.getKey().x, entry.getKey().z) != null) {
                        level.getChunkSource().removeRegionTicket(DESTRUCTION_TICKET, entry.getKey(), 0, id);
                        iterator.remove();
                    } else level.getChunkSource().addRegionTicket(DESTRUCTION_TICKET, entry.getKey(), 0, id);
                }
                int requests = 8;
                var waiting = pending.iterator();
                while (waiting.hasNext() && held.size() < 32 && requests-- > 0) {
                    ChunkPos pos = waiting.next();
                    waiting.remove();
                    level.getChunkSource().addRegionTicket(DESTRUCTION_TICKET, pos, 0, id);
                    held.put(pos, now);
                }
                return false;
            });
        }

        void request(int x, int z) {
            ChunkPos pos = new ChunkPos(x >> 4, z >> 4);
            if (!held.containsKey(pos)) pending.add(pos);
        }

        void close() {
            for (ChunkPos pos : held.keySet())
                level.getChunkSource().removeRegionTicket(DESTRUCTION_TICKET, pos, 0, id);
            held.clear();
            pending.clear();
        }
    }

    private void scheduleDestructionPipeline(ServerLevel level, List<DestructionStage> muzzleStages,
                                             List<DestructionStage> impactStages, AtomicBoolean running) {
        ChunkRequests requests = new ChunkRequests(level, running);
        Queue<DestructionStage> muzzleZone = new ArrayDeque<>(muzzleStages);
        Queue<DestructionStage> impactZone = new ArrayDeque<>(impactStages);

        // One violent bite the instant the beam fires, then budgeted ticks.
        try {
            advanceZone(level, muzzleZone, System.nanoTime(), RELEASE_NANO_BUDGET / 2, requests);
            advanceZone(level, impactZone, System.nanoTime(), RELEASE_NANO_BUDGET / 2, requests);
        } catch (RuntimeException | Error failure) {
            running.set(false);
            requests.close();
            throw failure;
        }
        if (muzzleZone.isEmpty() && impactZone.isEmpty()) {
            running.set(false);
            return;
        }

        AtomicInteger tick = new AtomicInteger();
        // [0] = current budget in nanos, [1] = nanoTime of the previous run.
        long[] pacing = {START_TICK_BUDGET, 0L};
        TickScheduler.scheduleWithCondition(Duration.ofMillis(50), () -> {
            try {
                long now = System.nanoTime();
                long budget = pacing[0];
                if (pacing[1] != 0L) {
                    long interval = now - pacing[1];
                    if (interval < HEALTHY_TICK_NANOS) {
                        // Server is holding 20 TPS with room to spare: push harder.
                        budget = Math.min((long) (budget * 1.25), MAX_TICK_BUDGET);
                    } else if (interval > LAGGING_TICK_NANOS) {
                        // Ticks are stretching: we are the likely culprit, back off.
                        budget = Math.max((long) (budget * 0.55), MIN_TICK_BUDGET);
                    }
                    pacing[0] = budget;
                }
                pacing[1] = now;

                // Both ends of the beam erupt at once; whatever one zone leaves
                // unused, the other consumes.
                long half = budget / 2;
                Queue<DestructionStage> first = tick.get() % 2 == 0 ? muzzleZone : impactZone;
                Queue<DestructionStage> second = tick.get() % 2 == 0 ? impactZone : muzzleZone;
                long firstStart = System.nanoTime();
                advanceZone(level, first, firstStart, half, requests);
                long secondStart = System.nanoTime();
                advanceZone(level, second, secondStart, budget - (secondStart - firstStart), requests);

                if (tick.getAndIncrement() % 2 == 0 && lastDestroyed != null) {
                    level.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                            lastDestroyed.getX() + 0.5, lastDestroyed.getY() + 0.5, lastDestroyed.getZ() + 0.5,
                            2, 2.6, 2.6, 2.6, 0.08);
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            lastDestroyed.getX() + 0.5, lastDestroyed.getY() + 0.5, lastDestroyed.getZ() + 0.5,
                            36, 4.0, 4.0, 4.0, 0.35);
                }

                boolean finished = muzzleZone.isEmpty() && impactZone.isEmpty();
                if (finished) running.set(false);
                return finished;
            } catch (RuntimeException | Error failure) {
                running.set(false);
                requests.close();
                throw failure;
            }
        });
    }

    private static final java.util.Map<net.minecraft.server.MinecraftServer, long[]> SERVER_BUDGETS =
            new java.util.WeakHashMap<>();

    private void advanceZone(ServerLevel level, Queue<DestructionStage> zone, long start, long nanoBudget, ChunkRequests requests) {
        long[] shared = SERVER_BUDGETS.computeIfAbsent(level.getServer(), key -> new long[]{-1, 0, 0});
        long tick = level.getServer().getTickCount();
        if (shared[0] != tick) { shared[0] = tick; shared[1] = 0; shared[2] = 0; }
        nanoBudget = Math.min(nanoBudget, MAX_TICK_BUDGET - shared[1]);
        if (nanoBudget <= 0 || shared[2] >= 8 || zone.isEmpty()) return;
        long began = System.nanoTime();
        try (BlastTerrainBatch batch = new BlastTerrainBatch(level, (int) (8 - shared[2]))) {
            activeBatch = batch;
            activeRequests = requests;
            while (!zone.isEmpty() && System.nanoTime() - start < nanoBudget) {
                if (zone.peek().advance(level, start, nanoBudget)) zone.poll();
                else break;
            }
            shared[2] += batch.changedChunks();
        } finally {
            activeBatch = null;
            activeRequests = null;
            shared[1] += System.nanoTime() - began;
        }
    }

    private void destroyBlock(ServerLevel level, BlockPos pos, BlockState state) {
        if (destroyCounter++ % 300 == 0) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    8, 0.35, 0.35, 0.35, 0.18);
            lastDestroyed = pos.immutable();
        }
        activeBatch.remove(pos);
    }

    private BlastTerrainBatch activeBatch;
    private ChunkRequests activeRequests;
    private int destroyCounter;
    private BlockPos lastDestroyed;

    /** A resumable slice of the blast; returns true once exhausted. */
    private interface DestructionStage {
        boolean advance(ServerLevel level, long budgetStart, long nanoBudget);
    }

    /** Carves the widening tunnel the beam drills through the world. */
    private class BeamTrenchStage implements DestructionStage {
        private final Vec3 start;
        private final Vec3 look;
        private final double baseRadius;
        private final int samples;
        private int sample;
        private int voxelX, voxelY, voxelZ;
        private int voxelMinX, voxelMinY, voxelMinZ, voxelMaxX, voxelMaxY, voxelMaxZ;
        private int activeSample = -1;
        private Vec3 sampleCenter;
        private double sampleRadius;
        private boolean sampleMissing;
        // Samples waiting for their intersecting chunks to load.
        private final List<Integer> deferredSamples = new ArrayList<>();
        private Queue<Integer> retryQueue;
        private long chunkWaitDeadline;

        BeamTrenchStage(Vec3 start, Vec3 look, double baseRadius, double length) {
            this.samples = Math.max(1, Math.min(BEAM_SAMPLES, (int) Math.ceil(length / BEAM_STEP) + 1));
            this.start = start;
            this.look = look;
            this.baseRadius = baseRadius;
            this.chunkWaitDeadline = 0L;
        }

        @Override
        public boolean advance(ServerLevel level, long budgetStart, long nanoBudget) {
            if (chunkWaitDeadline == 0L) {
                chunkWaitDeadline = System.currentTimeMillis() + 45_000L;
            }
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            while (System.nanoTime() - budgetStart < nanoBudget) {
                if (activeSample < 0) {
                    if (sample < samples) {
                        activeSample = sample;
                        sample += 2;
                    } else if (retryQueue != null && !retryQueue.isEmpty()) {
                        activeSample = retryQueue.poll();
                    } else if (!deferredSamples.isEmpty() && System.currentTimeMillis() <= chunkWaitDeadline) {
                        retryQueue = new ArrayDeque<>(deferredSamples);
                        deferredSamples.clear();
                        return false;
                    } else return true;
                    sampleRadius = baseRadius + (double) activeSample / Math.max(1, samples - 1) * 11.5;
                    sampleCenter = start.add(look.scale(activeSample * BEAM_STEP));
                    voxelMinX = (int) Math.floor(sampleCenter.x - sampleRadius);
                    voxelMinY = Math.max(level.getMinBuildHeight(), (int) Math.floor(sampleCenter.y - sampleRadius));
                    voxelMinZ = (int) Math.floor(sampleCenter.z - sampleRadius);
                    voxelMaxX = (int) Math.ceil(sampleCenter.x + sampleRadius);
                    voxelMaxY = Math.min(level.getMaxBuildHeight() - 1, (int) Math.ceil(sampleCenter.y + sampleRadius));
                    voxelMaxZ = (int) Math.ceil(sampleCenter.z + sampleRadius);
                    voxelX = voxelMinX;
                    voxelY = voxelMinY;
                    voxelZ = voxelMinZ;
                    sampleMissing = false;
                }
                if (voxelMinY <= voxelMaxY) {
                    while (voxelX <= voxelMaxX) {
                        if (System.nanoTime() - budgetStart >= nanoBudget
                                || !activeBatch.canVisit(voxelX, voxelZ)) return false;
                        if (level.getChunkSource().getChunkNow(voxelX >> 4, voxelZ >> 4) == null) {
                            activeRequests.request(voxelX, voxelZ);
                            sampleMissing = true;
                        } else {
                            pos.set(voxelX, voxelY, voxelZ);
                            BlockState state = activeBatch.state(pos);
                            if (shouldDisintegrate(level, pos, state, sampleCenter, sampleRadius, 900.0f))
                                destroyBlock(level, pos, state);
                        }
                        if (++voxelZ > voxelMaxZ) {
                            voxelZ = voxelMinZ;
                            if (++voxelY > voxelMaxY) {
                                voxelY = voxelMinY;
                                voxelX++;
                            }
                        }
                    }
                }
                if (sampleMissing) deferredSamples.add(activeSample);
                activeSample = -1;
            }
            // Budget exhausted mid-walk.
            return false;
        }
    }

    private void finishImpact(ServerLevel level, LivingEntity player, Vec3 impact, Vec3 look) {
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENDER_DRAGON_DEATH, SoundSource.PLAYERS, 1.0f, 0.35f);
        level.playSound(null, impact.x, impact.y, impact.z,
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.7f, 0.45f);

        level.explode(player, impact.x, impact.y, impact.z,
                28.0f, true, Level.ExplosionInteraction.NONE);

        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                impact.x, impact.y, impact.z,
                28, 3.0, 3.0, 3.0, 0.85);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                impact.x, impact.y, impact.z,
                240, 10.0, 7.0, 10.0, 0.8);

        for (int i = 0; i < 360; i++) {
            Vec3 burst = impact.add(look.scale(-i * 0.18));
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    burst.x + (Math.random() - 0.5) * 26,
                    burst.y + (Math.random() - 0.5) * 22,
                    burst.z + (Math.random() - 0.5) * 26,
                    1, 0.1, 0.1, 0.1, 0.12);
        }

        scheduleImpactVfx(level, impact, look);
    }

    private void scheduleImpactVfx(ServerLevel level, Vec3 impact, Vec3 look) {
        scheduleAfterTicks(3, () -> {
            spawnShockwaveRing(level, impact, 16.0, 96);
            level.playSound(null, impact.x, impact.y, impact.z,
                    SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.2f, 0.55f);
        });
        scheduleAfterTicks(6, () -> spawnShockwaveRing(level, impact, 30.0, 144));
        scheduleAfterTicks(10, () -> spawnShockwaveRing(level, impact, 46.0, 192));
        scheduleAfterTicks(14, () -> spawnCollapseColumn(level, impact, look));
    }

    private void scheduleAfterTicks(int ticks, Runnable task) {
        TickScheduler.scheduleFromHere(Duration.ofMillis(Math.max(1, ticks) * 50L), task);
    }

    private void spawnShockwaveRing(ServerLevel level, Vec3 center, double radius, int points) {
        for (int i = 0; i < points; i++) {
            double angle = (Math.PI * 2.0 * i) / points;
            double x = center.x + Math.cos(angle) * radius;
            double z = center.z + Math.sin(angle) * radius;
            level.sendParticles(ParticleTypes.END_ROD,
                    x, center.y + 0.35, z,
                    1, 0.05, 0.05, 0.05, 0.08);

            if (i % 4 == 0) {
                level.sendParticles(ParticleTypes.LARGE_SMOKE,
                        x, center.y + 0.15, z,
                        2, 0.35, 0.18, 0.35, 0.03);
            }
        }
    }

    private void spawnCollapseColumn(ServerLevel level, Vec3 impact, Vec3 look) {
        for (int i = 0; i < 180; i++) {
            double angle = i * 0.38;
            double radius = 2.0 + (i % 24) * 0.72;
            double y = (i % 50) * 0.32;
            Vec3 base = impact.add(look.scale(-(i % 30) * 0.28));

            level.sendParticles(i % 3 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.DRAGON_BREATH,
                    base.x + Math.cos(angle) * radius,
                    base.y + y,
                    base.z + Math.sin(angle) * radius,
                    2, 0.4, 0.55, 0.4, 0.04);

            if (i % 5 == 0) {
                level.sendParticles(ParticleTypes.EXPLOSION,
                        base.x + Math.cos(angle) * radius * 0.55,
                        base.y + y * 0.45,
                        base.z + Math.sin(angle) * radius * 0.55,
                        1, 0.15, 0.15, 0.15, 0.0);
            }
        }
    }

    private void damageShockwave(ServerLevel level, LivingEntity player, DamageSource source, Vec3 impact, double radius, float damage) {
        AABB area = new AABB(impact.subtract(radius, radius * 0.55, radius), impact.add(radius, radius * 0.55, radius));
        List<LivingEntity> entities = level.getEntitiesOfClass(LivingEntity.class, area, e -> e != player && e.isAlive());
        for (LivingEntity entity : entities) {
            double distance = entity.position().distanceTo(impact);
            if (distance > radius) continue;

            double falloff = 1.0 - distance / radius;
            pierceDefenses(level, entity, source, (float) (damage * Math.max(0.25, falloff)));
            Vec3 away = entity.position().subtract(impact);
            if (away.lengthSqr() < 0.001) away = player.getLookAngle();
            Vec3 knockback = away.normalize().scale(8.0 * Math.max(0.25, falloff));
            entity.setDeltaMovement(entity.getDeltaMovement().add(knockback.x, 2.5 * Math.max(0.25, falloff), knockback.z));
            entity.hurtMarked = true;
        }
    }

    @Override
    public void renderName(int width, int height, Font font, GuiGraphics guiGraphics, int defaultReduce, int defaultAdd) {
        guiGraphics.drawString(font, Component.translatable("skill.boros.csrc"),
                width / 2 - defaultReduce, height / 2 + defaultAdd, 0xFF00FF, false);
    }
}
