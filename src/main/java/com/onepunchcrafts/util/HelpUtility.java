package com.onepunchcrafts.util;

import com.onepunchcrafts.common.RegisterSounds;
import com.onepunchcrafts.common.capability.OnePunchPlayer;
import com.onepunchcrafts.common.skills.Skill;
import com.onepunchcrafts.common.skills.saitama.SaitamaPack;
import com.onepunchcrafts.common.skills.SkillPack;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.AnimationPacket;
import com.onepunchcrafts.network.packet.PlayerSyncPacket;
import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.content.SaitamaContent;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.entity.living.*;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

import static com.onepunchcrafts.OnePunchCrafts.*;
import static net.minecraft.world.level.GameRules.RULE_MOB_EXPLOSION_DROP_DECAY;

public class HelpUtility {

    /**
     * Verifica se o jogador tem a capacidade do mod e se ele é saitama.
     *
     * @param player
     * @return caso o jogador tenha a capacidade e seja um saitama é retorna a propria capacidade caso contrario
     * um optional empty;
     */
    public static Optional<SaitamaPack> verifyIsSaitamaAndGetCapability(Player player) {
        LazyOptional<OnePunchPlayer> capability = player.getCapability(ONE_PLAYER_CAPABILITY);
        return capability.resolve()
                .map(OnePunchPlayer::getSkillPack)
                .filter(SaitamaPack.class::isInstance)
                .map(SaitamaPack.class::cast);
    }

    public static Optional<SaitamaPack> verifyIsSaitamaAndSkill(Player player, Class<? extends Skill> skill) {
        LazyOptional<OnePunchPlayer> capability = player.getCapability(ONE_PLAYER_CAPABILITY);
        return capability.resolve()
                .map(OnePunchPlayer::getSkillPack)
                .filter(pack -> pack instanceof SaitamaPack && skill.isInstance(pack.getCurrentSkill()))
                .map(SaitamaPack.class::cast);
    }

    public static void setAttributesToDefault(ServerPlayer player) {
        player.getAttribute(ForgeMod.ENTITY_GRAVITY.get()).setBaseValue(0.08);
        player.getAttribute(ForgeMod.SWIM_SPEED.get()).setBaseValue(1.0D);
        player.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.1F);
        player.getAttribute(Attributes.ATTACK_KNOCKBACK).setBaseValue(0);
        player.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        player.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(4.0D);
    }

    /** Removes every Minecraft-side attribute/effect projection owned by a Pack. */
    public static void resetCharacterProjection(ServerPlayer player) {
        setAttributesToDefault(player);
        player.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(1.0D);
        player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(20.0D);
        if (player.getAttribute(ForgeMod.STEP_HEIGHT_ADDITION.get()) != null) {
            player.getAttribute(ForgeMod.STEP_HEIGHT_ADDITION.get()).setBaseValue(0.0D);
        }
        removeGodLevelEffectSet(player);
        player.setHealth(Math.min(player.getHealth(), player.getMaxHealth()));
    }

    public static void teleportPlayerToTarget(ServerPlayer sender) {
        Vec3 startVec = sender.getEyePosition();
        int distance = 300;
        Vec3 lookVec = sender.getLookAngle().scale(distance);
        Vec3 endVec = startVec.add(lookVec);
        Level level = sender.level();
        HitResult hitResult = level.clip(new ClipContext(startVec, endVec, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, sender));
        if (hitResult.getType() == HitResult.Type.MISS) {
            endVec = hitResult.getLocation();
        }
        AABB boundingBox = new AABB(startVec, endVec).inflate(1.0);
        List<Entity> entities = level.getEntitiesOfClass(Entity.class, boundingBox, entity -> entity != sender && entity.isAlive());
        Entity closestEntity = null;
        double closestDistance = distance * distance;
        for (Entity entity : entities) {
            if (DRACONIC_MOD.isPresent() && DraconicCompat.noIsLivingEntityAndChaosCrystalEntity(entity))
                continue;
            AABB entityBox = entity.getBoundingBox().inflate(0.3);
            EntityHitResult entityHitResult = ProjectileUtil.getEntityHitResult(sender, startVec, endVec, entityBox, entity1 -> !entity1.isSpectator() && entity1.isPickable(), closestDistance);
            if (entityHitResult != null) {
                double distanceToEntity = startVec.distanceToSqr(entityHitResult.getLocation());
                if (distanceToEntity < closestDistance) {
                    closestEntity = entity;
                    closestDistance = distanceToEntity;
                }
            }
        }
        if (closestEntity != null)
            sender.teleportTo(closestEntity.getX(), closestEntity.getY(), closestEntity.getZ());
    }

    public static void applyGodLevelEffectSet(ServerPlayer player){
        applySaitamaEffectsSet(player);
    }

    public static void removeGodLevelEffectSet(ServerPlayer player){
        removeSaitamaEffectsSet(player);
    }

    public static void applySaitamaEffectsSet(ServerPlayer player) {
        if (player.getEffect(MobEffects.NIGHT_VISION) == null) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, -1, 255));
        }
        if (player.getEffect(MobEffects.DIG_SPEED) == null) {
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, -1, 255));
        }
        if (player.getEffect(MobEffects.DOLPHINS_GRACE) == null) {
            player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, -1, 255));
        }
    }

    public static void removeSaitamaEffectsSet(ServerPlayer player) {
        player.removeEffect(MobEffects.NIGHT_VISION);
        player.removeEffect(MobEffects.DIG_SPEED);
        player.removeEffect(MobEffects.DOLPHINS_GRACE);
    }

    public static @NotNull OnePunchPlayer getSkillData(Player player) {
        return player.getCapability(ONE_PLAYER_CAPABILITY).orElse(new OnePunchPlayer(WITHOUT_PACK));
    }

    public static @NotNull <T extends SkillPack> T getSkillData(Player player, Class<T> clazz) {
        return (T) HelpUtility.getSkillData(player).getSkillPack();
    }

    public static void syncDataWithServer(OnePunchPlayer data) {
        NetworkRegister.sendToServer(new PlayerSyncPacket(data.getSkillPack()));
    }

    public static void syncWithPlayer(ServerPlayer player, OnePunchPlayer cap) {
        NetworkRegister.sendToPlayer(player, new PlayerSyncPacket(cap.getSkillPack()));
    }

    public static @NotNull OnePunchPlayer getSkillDataOr(Player player, SkillPack skillPack) {
        return player.getCapability(ONE_PLAYER_CAPABILITY).orElse(new OnePunchPlayer(skillPack));
    }

    public static Optional<OnePunchPlayer> getSaitamaPack(Player player) {
        return player.getCapability(ONE_PLAYER_CAPABILITY).filter(cap -> cap.getSkillPack() instanceof SaitamaPack);
    }

    public static BiOptional<OnePunchPlayer, SaitamaPack> getCapAndSaitamaSkillData(Player player) {
        return player.getCapability(ONE_PLAYER_CAPABILITY).filter(cap -> cap.getSkillPack() instanceof SaitamaPack)
                .map(cap -> BiOptional.of(cap, (SaitamaPack) cap.getSkillPack())).orElse(BiOptional.empty());
    }

    @OnlyIn(Dist.CLIENT)
    public static Optional<ModifierLayer<IAnimation>> getOneCraftAnimationLayer(AbstractClientPlayer playerByUUID) {
        return Optional.ofNullable((ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(playerByUUID).get(new ResourceLocation(MODID, "onecraftsanimation")));
    }

    public static boolean extremeSpeedActivated(Player player) {
        return player.getCapability(ONE_PLAYER_CAPABILITY).resolve().map(data -> {
            boolean saitama=data.getPowerState().powerSetId().equals(SaitamaContent.POWER_SET)
                    || data.getSkillPack() instanceof SaitamaPack;
            return saitama && (data.getPowerState().tags().contains(SaitamaContent.TAG_EXTREME_SPEED)
                    || data.getSkillPack() instanceof SaitamaPack legacy && legacy.isExtremeSpeedActive());
        }).orElse(false);
    }

    public static boolean canWalk(Player player, FluidState fluid) {
        return !fluid.isEmpty() && extremeSpeedActivated(player);
    }

    public static void passServerFluxToAllPlayers(LivingEvent ev) {
        if (ev.getEntity() instanceof ServerPlayer player)
            HelpUtility.getSkillData(player).manageFlux(ev);

        if (ev instanceof LivingDeathEvent event && event.getSource().getEntity() instanceof ServerPlayer player) {
            HelpUtility.getSkillData(player).manageFlux(ev);
        } else if (ev instanceof LivingDamageEvent event && event.getSource().getEntity() instanceof ServerPlayer player) {
            HelpUtility.getSkillData(player).manageFlux(ev);
        } else if (ev instanceof LivingHurtEvent event && event.getSource().getEntity() instanceof ServerPlayer player) {
            HelpUtility.getSkillData(player).manageFlux(ev);
        }
    }

    public static boolean isServer(Entity entity) {
        return entity != null && !entity.level().isClientSide();
    }

    public static void clientEffects(ServerPlayer player) {
        player.serverLevel().playSound(null, player.getOnPos(), RegisterSounds.SERIOUS_PUNCH.get(), SoundSource.PLAYERS, 1, 1);
        NetworkRegister.sendToAllClients(new AnimationPacket(player.getStringUUID(), "punch_animation"));
    }

    public static boolean isSaitamaServerSide(Entity entity) {
        return entity instanceof ServerPlayer player && player.getCapability(ONE_PLAYER_CAPABILITY).resolve()
                .map(data -> data.getSkillPack() instanceof SaitamaPack
                        || data.getPowerState().powerSetId().equals(SaitamaContent.POWER_SET)
                        || data.getPowerState().tags().contains(com.onepunchcrafts.runtime.combat.DamagePipeline.SAITAMA_TARGET))
                .orElse(false);
    }

	public static boolean hasSaitamaPowerSet(Player player) {
        return getSkillData(player).getPowerState().powerSetId().equals(SaitamaContent.POWER_SET);
    }

	public static boolean hasPowerTag(Player player, Id tag) {
        return getSkillData(player).getPowerState().tags().contains(tag);
    }

//    public static Optional<SaitamaPack> isSaitamaServerSide(Entity entity) {
//        return entity instanceof ServerPlayer player ? verifyIsSaitamaAndGetCapability(player) : Optional.empty();
//    }

    public static Explosion explodeWithoutKnockBackFor(@NotNull Entity entity, double x1, double v, double z1, float v1) {
        Level level = entity.level();
        Explosion.BlockInteraction explosion$blockinteraction1 = net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(level, null) ?
                level.getGameRules().getBoolean(RULE_MOB_EXPLOSION_DROP_DECAY) ? Explosion.BlockInteraction.DESTROY_WITH_DECAY : Explosion.BlockInteraction.DESTROY
                : Explosion.BlockInteraction.KEEP;
        Explosion.BlockInteraction explosion$blockinteraction = explosion$blockinteraction1;
        ExplosionWithoutKnockBack explosion = new ExplosionWithoutKnockBack(level, null, null, null, x1, v, z1, v1, false, explosion$blockinteraction);
        if (net.minecraftforge.event.ForgeEventFactory.onExplosionStart(level, explosion))
            return explosion;
        explosion.addEntityWithoutKnockBack(entity);
        explosion.explode();
        explosion.finalizeExplosion(true);
        return explosion;
    }

    @Nullable
    public static Entity getAttackerEntity(LivingEvent event) {
        if (event instanceof LivingDamageEvent event1)
            return event1.getSource().getEntity();
        if (event instanceof LivingAttackEvent event1)
            return event1.getSource().getEntity();
        if (event instanceof LivingDeathEvent event1)
            return event1.getSource().getEntity();
        if (event instanceof LivingHurtEvent event1)
            return event1.getSource().getEntity();
        return null;
    }

    private static Vec3 getFrontPosition(ServerPlayer player, double distance, double yOffset) {
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle();
        Vec3 targetPos = eyePos.add(lookVec.scale(distance));
        if (yOffset != 0) {
            targetPos = new Vec3(targetPos.x, targetPos.y + yOffset, targetPos.z);
        }
        return targetPos;
    }

    static Vec3 getFrontPosition(ServerPlayer player, double distance) {
        return getFrontPosition(player, distance, 0);
    }

    public static BlockPos getFrontBlockPosition(ServerPlayer player, double distance) {
        Vec3 frontPosition = getFrontPosition(player, distance);
        return new BlockPos((int) frontPosition.x, (int) frontPosition.y, (int) frontPosition.z);
    }
}
