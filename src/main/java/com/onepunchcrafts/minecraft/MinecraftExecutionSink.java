package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.common.skills.saitama.NormalBarragePressure;
import com.onepunchcrafts.common.skills.saitama.SeriousPunch;
import com.onepunchcrafts.network.packet.SaitamaVfxPacket;
import com.onepunchcrafts.network.packet.SeriousPunchVfxPacket;
import com.onepunchcrafts.network.packet.SaitamaTechniqueVfxPacket;
import com.onepunchcrafts.network.packet.GarouVfxPacket;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.AnimationPacket;
import com.onepunchcrafts.network.packet.PowerStateSnapshotPacket;
import com.onepunchcrafts.util.HelpUtility;
import com.onepunchcrafts.runtime.OnePunchRuntime;
import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.api.presentation.VfxProfile;
import com.onepunchcrafts.api.ability.Timeline;
import com.onepunchcrafts.api.combat.DamageContext;
import com.onepunchcrafts.api.combat.DamageTier;
import com.onepunchcrafts.api.effect.EffectSpec;
import com.onepunchcrafts.content.ConsecutiveNormalPunches;
import com.onepunchcrafts.content.SaitamaContent;
import com.onepunchcrafts.content.BorosContent;
import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.common.skills.boros.BorosPack;
import com.onepunchcrafts.runtime.PowerEngine;
import com.onepunchcrafts.api.ability.AbilityContext;
import com.onepunchcrafts.runtime.ability.AbilityBook;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;

import com.onepunchcrafts.common.nuclear.NuclearBlast;

import java.util.UUID;

/** Executes pure Timeline commands against Minecraft at the environment Seam. */
public final class MinecraftExecutionSink implements PowerEngine.ExecutionSink {
    private final ServerPlayer actor;

    public MinecraftExecutionSink(ServerPlayer actor) { this.actor = actor; }

    @Override public void strike(Id strikeId, String targetId) {
        LivingEntity target = living(targetId);
        if (target == null || target == actor) return;
        if (requiresCosmicForm(strikeId) && !state().tags().contains(GarouContent.TAG_COSMIC)) {
            actor.displayClientMessage(net.minecraft.network.chat.Component
                    .translatable("technique.garou.requires_cosmic"), true);
            return;
        }
        if (strikeId.equals(GarouContent.COPIED_SERIOUS_STRIKE)
                && !state().tags().contains(GarouContent.TAG_MODE_SAITAMA)) {
            actor.displayClientMessage(net.minecraft.network.chat.Component
                    .translatable("technique.garou.copied_serious_punch.requires_mode"), true);
            return;
        }
        // barrage against barrage: the weaker one breaks, and a broken barrage's blow never lands
        if (GodSlayerHold.clash(actor, target, strikeId)) return;
        var strike = OnePunchRuntime.REGISTRIES.strikes.require(strikeId);
        var damage = strike.damage();
        if (isGarouStrike(strikeId)) damage = damage.withAmount(damage.amount() * garouDamageMultiplier(strikeId));
        if (isCrossFangStrike(strikeId) && GarouCombatSystem.crossFangPiercing(actor)) {
            // the flow answered a blow: the assault cuts through the target's guard, the fangs hit harder
            GarouCombatSystem.pierce(target, actor.serverLevel().getGameTime() + 1);
            damage = damage.withAmount(damage.amount() * (strikeId.equals(GarouContent.CROSS_FANG_STRIKE) ? 1.5 : 1.25));
        }
        if (strikeId.equals(SaitamaContent.WEAKENING_STRIKE)) {
            stripEquipment(target);
            damage = damage.withAmount(Math.min(Math.max(0, target.getHealth() - 0.0001), 100_000));
        }
        boolean barrage = damage.tags().contains(SaitamaContent.TAG_BARRAGE_HIT);
        if (strikeId.equals(GarouContent.JAB_STRIKE) || strikeId.equals(GarouContent.CROSS_STRIKE)
                || strikeId.equals(GarouContent.SIDE_KICK_STRIKE) || strikeId.equals(GarouContent.UPPERCUT_STRIKE))
            GarouCombatSystem.adaptationCounter(actor, target);
        MinecraftDamageAdapter adapter = new MinecraftDamageAdapter(actor, target);
        var result = OnePunchRuntime.DAMAGE.execute(new DamageContext(actor.getStringUUID(), adapter, damage), adapter);
        // Barrage hits keep the victim pinned: no knockback, no per-hit blast
        // (the storm's presentation and the finisher own those).
        if (!isGarouStrike(strikeId) && damage.tier() == DamageTier.DRAGON && result.hadEffect() && !barrage) {
            MinecraftEffectRuntime.apply(target, SaitamaContent.EFFECT_PUNCHED);
            // Vanilla knockback pushes AWAY from the passed vector, so it must
            // point from the target to the attacker.
            Vec3 offset = actor.position().subtract(target.position());
            target.knockback(5, offset.x, offset.z);
            // The punch's signature blast at the victim.
            HelpUtility.explodeWithoutKnockBackFor(actor, target.getX(), target.getY() + 0.0625D, target.getZ(), 12.0F);
            actor.serverLevel().sendParticles(ParticleTypes.FLAME,
                    target.getX(), target.getY(), target.getZ(), 10, 0, 0, 0, 0);
        }
        if (result.hadEffect() && isGarouStrike(strikeId)) {
            if(GarouPhysicality.physicalStrike(strikeId))
                GarouPhysicality.impact(actor,target.getBoundingBox().getCenter(),strikeId.equals(GarouContent.HEAVY_STRIKE));
            GarouMonsterization.response(actor, target);
            if (strikeId.equals(GarouContent.JAB_STRIKE) || strikeId.equals(GarouContent.CROSS_STRIKE)
                    || strikeId.equals(GarouContent.SIDE_KICK_STRIKE) || strikeId.equals(GarouContent.UPPERCUT_STRIKE)) {
                MinecraftPowerDispatcher.chain(actor, GarouContent.FLOWING_WATER);
                GarouCombatSystem.counterContact(actor);
            }
            if (strikeId.equals(GarouContent.JAB_STRIKE) || strikeId.equals(GarouContent.CROSS_STRIKE))
                GarouMonsterization.followUp(actor, target);
        }
        if (barrage && result.hadEffect()) pinBarrageTarget(target);
        if (!barrage) {
            if (isGarouStrike(strikeId)) {
                // Containment depends on contact, not HP loss; only Saitama is immune.
                boolean godSlayer = strikeId.equals(GarouContent.GOD_SLAYER_STORM_STRIKE)
                        || strikeId.equals(GarouContent.GOD_SLAYER_STRIKE);
                boolean physicalImpact = godSlayer
                        ? target.isAlive() && !HelpUtility.isSaitamaServerSide(target)
                        : result.hadEffect();
                if (physicalImpact) {
                    garouPhysicalImpact(target, strikeId);
                    GarouCombatSystem.landed(actor, target, strikeId);
                }
                // the singularity's own blows come from the well, not from Garou's hand
                if ((physicalImpact || !GarouPhysicality.physicalStrike(strikeId))
                        && !strikeId.equals(GarouContent.GRAVITY_CRUSH_STRIKE) && !strikeId.equals(GarouContent.GRAVITY_COLLAPSE_STRIKE))
                    garouImpact(target, strikeId);
            }
            else impactCue(target, damage.tier(), strikeId);
        }
    }

    @Override public void timeline(AbilityBook.Emission emission) {
        Timeline.Command command = emission.step().command();
        if (command instanceof Timeline.Command.Cue cue) cue(cue.cueId(), emission);
        else if (command instanceof Timeline.Command.StrikeTarget strike) {
            String targetId=resolveTarget(strike.target(),emission);
            LivingEntity target=living(targetId);
            if(!emission.timelineId().equals(SaitamaContent.TIMELINE_QUICK_BACKSTAB)
                    || target!=null && QuickBackstabTargeting.visible(actor,target))strike(strike.strikeId(),targetId);
        }
        else if (command instanceof Timeline.Command.TeleportToTarget teleport) {
            LivingEntity target = living(resolveTarget(teleport.target(), emission));
            if (target != null && (!emission.timelineId().equals(SaitamaContent.TIMELINE_QUICK_BACKSTAB)
                    || QuickBackstabTargeting.visible(actor,target))) {
                Vec3 from = actor.position().add(0, actor.getBbHeight() * 0.55, 0);
                Vec3 to = target.position().add(0, target.getBbHeight() * 0.55, 0);
                Vec3 travel = to.subtract(from);
                int style = emission.timelineId().equals(SaitamaContent.TIMELINE_QUICK_BACKSTAB)
                        ? SaitamaTechniqueVfxPacket.QUICK_BACKSTAB
                        : SaitamaTechniqueVfxPacket.AREA_ROUTE;
                Id technique = style == SaitamaTechniqueVfxPacket.QUICK_BACKSTAB
                        ? SaitamaContent.QUICK_BACKSTAB : SaitamaContent.NORMAL_PUNCHES_IN_AREA;
                if (profile(technique) == VfxProfile.NEW)
                    SaitamaTechniqueVfxPacket.broadcast(actor.serverLevel(), new SaitamaTechniqueVfxPacket(
                            actor.getId(), from, travel.lengthSqr() == 0 ? actor.getLookAngle() : travel.normalize(),
                            (float) travel.length(), style, 8));
                actor.teleportTo(target.getX(), target.getY(), target.getZ());
            }
        } else if (command instanceof Timeline.Command.StrikeSweep sweep) {
            GarouPhysicality.attackTerrain(actor,sweep.range(),false);
            WhirlwindCombat.sweep(actor, sweep, target -> strike(sweep.strikeId(), target));
        } else if (command instanceof Timeline.Command.StrikeArea area) {
            AABB bounds = actor.getBoundingBox().inflate(area.horizontalRadius(), area.verticalRadius(), area.horizontalRadius());
            actor.serverLevel().getEntitiesOfClass(LivingEntity.class, bounds,
                    target -> target != actor && target.isAlive()).forEach(target -> strike(area.strikeId(), target.getStringUUID()));
        } else if (command instanceof Timeline.Command.StrikeCone cone) {
            if(GarouPhysicality.physicalStrike(cone.strikeId()))GarouPhysicality.attackTerrain(actor,cone.range(),false);
            // A barrage is steerable. Presentation follows the caster every
            // frame, so gameplay must resolve against the same current aim.
            Vec3 origin = actor.getEyePosition();
            Vec3 look = actor.getLookAngle();
            double minimumDot = Math.cos(Math.toRadians(cone.halfAngleDegrees()));
            AABB bounds = new AABB(origin, origin.add(look.scale(cone.range()))).inflate(cone.range());
            actor.serverLevel().getEntitiesOfClass(LivingEntity.class, bounds, target -> {
                if (target == actor || !target.isAlive()) return false;
                Vec3 toTarget = target.getBoundingBox().getCenter().subtract(origin);
                return toTarget.lengthSqr() <= cone.range() * cone.range()
                        && toTarget.normalize().dot(look) >= minimumDot;
            }).forEach(target -> strike(cone.strikeId(), target.getStringUUID()));
        } else if (command instanceof Timeline.Command.StrikeCylinder cylinder) {
            Vec3 origin = origin(emission);
            Vec3 look = look(emission);
            Vec3 end = origin.add(look.scale(cylinder.length()));
            AABB bounds = new AABB(origin, end).inflate(cylinder.radius());
            actor.serverLevel().getEntitiesOfClass(LivingEntity.class, bounds, target -> {
                if (target == actor || !target.isAlive()) return false;
                Vec3 relative = target.getBoundingBox().getCenter().subtract(origin);
                double along = relative.dot(look);
                return along >= 0 && along <= cylinder.length()
                        && relative.subtract(look.scale(along)).lengthSqr() <= cylinder.radius() * cylinder.radius();
            }).forEach(target -> strike(cylinder.strikeId(), target.getStringUUID()));
        } else if (command instanceof Timeline.Command.DestroyCylinder) {
            Vec3 direction = look(emission);
            SeriousPunch.releaseSeriousVisuals(actor, actor.serverLevel(), direction);
            MinecraftDestructionSystem.startCylinder(actor, origin(emission), direction,
                    ((Timeline.Command.DestroyCylinder) command).radius(),
                    ((Timeline.Command.DestroyCylinder) command).length(),
                    SaitamaContent.SERIOUS_STRIKE);
        } else if (command instanceof Timeline.Command.Dash dash) {
            Vec3 start = actor.getEyePosition();
            Vec3 direction = look(emission);
            Vec3 end = start.add(direction.scale(dash.distance()));
            Vec3 hit = actor.serverLevel().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, actor)).getLocation().subtract(direction);
            actor.teleportTo(hit.x, hit.y - actor.getEyeHeight(), hit.z);
            if (profile(SaitamaContent.DASH) == VfxProfile.NEW)
                SaitamaTechniqueVfxPacket.broadcast(actor.serverLevel(), new SaitamaTechniqueVfxPacket(
                        actor.getId(), start, direction, (float) start.distanceTo(hit),
                        SaitamaTechniqueVfxPacket.DASH, 12));
            else
                SaitamaVfxPacket.broadcast(actor.serverLevel(), new SaitamaVfxPacket(actor.getId(), start, direction,
                        (float) start.distanceTo(hit), SaitamaVfxPacket.STYLE_DASH, 12, VfxProfile.ORIGINAL));
        } else if (command instanceof Timeline.Command.ApplyEffect apply) {
            // Legacy saved selections cannot reactivate the retired timed adaptation buff.
            if (apply.effectId().equals(GarouContent.EFFECT_ADAPTATION)) return;
            if (apply.effectId().equals(GarouContent.EFFECT_MONSTERIZATION)) {
                GarouMonsterization.activate(actor);
                return;
            }
            if (apply.effectId().equals(GarouContent.EFFECT_COSMIC_ASCENSION)) {
                // A second activation mid-ascension changes nothing; the form is on its way.
                if (state().tags().contains(GarouContent.TAG_ASCENDING)) return;
                // Cosmic Fear is a persistent form: activating its Technique a
                // second time performs the authored expiry path and turns it off.
                if (state().tags().contains(GarouContent.TAG_COSMIC)) {
                    if (!state().effects().remove(GarouContent.EFFECT_COSMIC_FEAR, this::effect)) {
                        state().tags().remove(GarouContent.TAG_COSMIC);
                        garouEffectCue(GarouContent.CUE_COSMIC_END);
                    }
                    return;
                }
                // locked in survival until awakened (GarouCosmicAwakening); once it is, it is his freely
                if (!GarouCosmicAwakening.available(actor)) {
                    actor.displayClientMessage(GarouCosmicAwakening.lockedMessage(actor), true);
                    return;
                }
            }
            state().effects().apply(OnePunchRuntime.REGISTRIES.effects.require(apply.effectId()),
                    actor.serverLevel().getGameTime(), this::effect);
        }
    }

    @Override public void effect(EffectSpec.Operation operation) {
        if (operation instanceof EffectSpec.Operation.AddTag add) state().tags().add(add.tag());
        else if (operation instanceof EffectSpec.Operation.RemoveTag remove) state().tags().remove(remove.tag());
        else if (operation instanceof EffectSpec.Operation.AttributeDelta delta)
            state().attributes().setBase(delta.attribute(), state().attributes().base(delta.attribute()) + delta.amount());
        else if (operation instanceof EffectSpec.Operation.ResourceDelta delta) {
            // Creative is the test contract: forms can be activated repeatedly
            // without the HUD briefly lying about the available cosmic power.
            if (!(actor.isCreative() && delta.resource().equals(GarouContent.ENERGY) && delta.amount() < 0))
                state().resources().add(delta.resource(), delta.amount());
        }
        else if (operation instanceof EffectSpec.Operation.Cue cue) garouEffectCue(cue.cue());
    }

    private void cue(Id cue, AbilityBook.Emission emission) {
        if (BorosContent.TECHNIQUES.contains(cue)) {
            if (HelpUtility.getSkillData(actor).getSkillPack() instanceof BorosPack boros)
                boros.executeTechnique(cue, actor);
            return;
        }
        if (cue.equals(GarouContent.CUE_GAMMA_RAY)) {
            GarouAnimation.play(actor, "garou_gamma_charge", 12);
            gammaRayBurst();
            return;
        }
        if (cue.equals(GarouContent.CUE_GAMMA_CHARGE)) {
            GarouAnimation.play(actor, "garou_gamma_charge", 42);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.getEyePosition(),
                    actor.getLookAngle(), 1, GarouVfxPacket.GAMMA_CHARGE, 42));
            actor.serverLevel().playSound(null, actor.getX(), actor.getEyeY(), actor.getZ(),
                    SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1.0f, 0.65f);
            return;
        }
        if (cue.equals(GarouContent.CUE_FLOW)) {
            GarouAnimation.play(actor, "garou_flowing_water", 12);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.getEyePosition(),
                    actor.getLookAngle(), 1, GarouVfxPacket.MARTIAL_FLOW, 12));
            return;
        }
        if (cue.equals(GarouContent.CUE_WATER_COMBO)) {
            GarouAnimation.play(actor, "garou_water_combo", 16);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.getEyePosition(),
                    actor.getLookAngle(), 1, GarouVfxPacket.WATER_COMBO, 16));
            return;
        }
        if (cue.equals(GarouContent.CUE_WHIRLWIND)) {
            boolean single = emission.timelineId().equals(new Id("onepunchcrafts", "timeline/garou_wind_slash"));
            GarouAnimation.play(actor, single ? "garou_wind_slash" : "garou_whirlwind", single ? 5 : 10);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.getEyePosition(),
                    actor.getLookAngle(), 1, GarouVfxPacket.WHIRLWIND_CUTS, single ? 5 : 10));
            return;
        }
        if (cue.equals(GarouContent.CUE_CROSS_FANG)) {
            // the flowing stance: a frontal blow slides off; recharge counted from here
            long now = actor.serverLevel().getGameTime();
            if (!ignoresRecharge(emission))
                state().abilities().cooldown(GarouContent.CROSS_FANG, emission.startTick() + GarouContent.CROSS_FANG_COOLDOWN);
            GarouCombatSystem.startCrossFangFlow(actor, now + GarouContent.CROSS_FANG_FLOW_TICKS);
            GarouAnimation.play(actor, "garou_cross_fang_flow", GarouContent.CROSS_FANG_FLOW_TICKS);
            actor.displayClientMessage(net.minecraft.network.chat.Component.translatable("technique.garou.cross_fang.flow"), true);
            actor.serverLevel().playSound(null, actor.blockPosition(), SoundEvents.AMBIENT_UNDERWATER_ENTER,
                    SoundSource.PLAYERS, 0.5f, 1.6f);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.getEyePosition(),
                    actor.getLookAngle(), 1, GarouVfxPacket.CROSS_FANG_FLOW, GarouContent.CROSS_FANG_FLOW_TICKS));
            return;
        }
        if (cue.equals(GarouContent.CUE_CROSS_FANG_BEAT)
                && emission.step().command() instanceof Timeline.Command.Cue beat) {
            // each blow of the assault is seen and heard, landing or not
            boolean water = beat.params().scale() < 0.5;
            Id strike = water ? GarouContent.CROSS_FANG_FLOW_STRIKE : GarouContent.CROSS_FANG_CUT_STRIKE;
            Vec3 hand = garouStrikeAnchor(strike);
            // the crescent lands where the assault holds its target, offset toward the striking hand
            Vec3 landing = actor.getEyePosition().add(actor.getLookAngle().scale(1.05))
                    .add(hand.subtract(actor.position().add(0, hand.y - actor.getY(), 0)).scale(0.5)).subtract(0, 0.45, 0);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(),
                    landing, actor.getLookAngle(), 1,
                    water ? GarouVfxPacket.CROSS_FANG_WATER_HIT : GarouVfxPacket.CROSS_FANG_CUT_HIT, 6));
            actor.serverLevel().playSound(null, hand.x, hand.y, hand.z,
                    water ? SoundEvents.PLAYER_SPLASH : SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                    water ? 0.45f : 0.7f, water ? 1.7f + beat.params().color() * 0.04f : 1.3f + beat.params().color() * 0.05f);
            return;
        }
        if (cue.equals(GarouContent.CUE_CROSS_FANG_ASSAULT)) {
            int assault = GarouContent.CROSS_FANG_TICKS - GarouContent.CROSS_FANG_FLOW_TICKS;
            boolean piercing = GarouCombatSystem.startCrossFangAssault(actor,
                    actor.serverLevel().getGameTime() + assault);
            // answering a blow is the technique's point: the recharge shortens
            if (piercing && !ignoresRecharge(emission)) state().abilities().cooldown(GarouContent.CROSS_FANG,
                    emission.startTick() + GarouContent.CROSS_FANG_COOLDOWN_DEFLECTED);
            if (piercing) actor.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable("technique.garou.cross_fang.pierce"), true);
            GarouAnimation.play(actor, "garou_cross_fang_assault", assault);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.getEyePosition(),
                    actor.getLookAngle(), piercing ? 1.5f : 1, GarouVfxPacket.CROSS_FANG_ASSAULT, assault));
            if (piercing) actor.serverLevel().playSound(null, actor.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_3,
                    SoundSource.PLAYERS, 0.9f, 1.3f);
            return;
        }
        if (cue.equals(GarouContent.CUE_GOD_SLAYER)) {
            if (!ignoresRecharge(emission))
                state().abilities().cooldown(GarouContent.GOD_SLAYER, emission.startTick() + GarouContent.GOD_SLAYER_COOLDOWN);
            GarouAnimation.play(actor, "garou_god_slayer_storm", GarouContent.GOD_SLAYER_TICKS);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.position(),
                    actor.getLookAngle(), (float) GarouContent.GOD_SLAYER_RADIUS, GarouVfxPacket.GOD_SLAYER_STORM,
                    GarouContent.GOD_SLAYER_TICKS));
            return;
        }
        if (cue.equals(GarouContent.CUE_GOD_SLAYER_BEAT)
                && emission.step().command() instanceof Timeline.Command.Cue beat) {
            // every blow of the storm is seen and heard, landing or not
            int index = beat.params().color();
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.position(),
                    actor.getLookAngle(), index, GarouVfxPacket.GOD_SLAYER_BEAT, 3));
            actor.serverLevel().playSound(null, actor.getX(), actor.getEyeY(), actor.getZ(),
                    index % 2 == 0 ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS,
                    0.45f, 1.25f + (index % 5) * 0.08f);
            return;
        }
        if (cue.equals(GarouContent.CUE_GOD_SLAYER_FINISH)) {
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.position(),
                    actor.getLookAngle(), (float) GarouContent.GOD_SLAYER_RADIUS, GarouVfxPacket.GOD_SLAYER_FINISH, 8));
            // the instant blow lands on each of them at once: each gets its own finishing mark (scale 2)
            var bounds = actor.getBoundingBox().inflate(GarouContent.GOD_SLAYER_RADIUS, GarouContent.GOD_SLAYER_HEIGHT,
                    GarouContent.GOD_SLAYER_RADIUS);
            actor.serverLevel().getEntitiesOfClass(LivingEntity.class, bounds, e -> e != actor && e.isAlive()).stream()
                    .limit(8).forEach(victim -> {
                        Vec3 centre = victim.getBoundingBox().getCenter();
                        Vec3 toward = centre.subtract(actor.getEyePosition());
                        Vec3 face = victim.getBoundingBox().clip(actor.getEyePosition(), centre).orElse(centre);
                        GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), face,
                                toward.lengthSqr() < 1e-6 ? actor.getLookAngle() : toward.normalize(), 2,
                                GarouVfxPacket.GOD_SLAYER_HIT, 4));
                    });
            actor.serverLevel().playSound(null, actor.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                    SoundSource.PLAYERS, 1.0f, 0.6f);
            actor.serverLevel().playSound(null, actor.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.35f, 1.7f);
            return;
        }
        if (cue.equals(GarouContent.CUE_MODE)) {
            opponentMode(emission);
            return;
        }
        if (cue.equals(GarouContent.CUE_GRAVITY_CHARGE)) {
            if (!state().tags().contains(GarouContent.TAG_COSMIC)) {
                actor.displayClientMessage(net.minecraft.network.chat.Component.translatable("technique.garou.requires_cosmic"), true);
                return;
            }
            GarouAnimation.play(actor, "garou_gravity_knuckle", 8);
            // the field gathers around the fist; whoever was hit already starts to slide in
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), garouStrikeAnchor(GarouContent.GRAVITY_STRIKE),
                    actor.getLookAngle(), 0.9f, GarouVfxPacket.GRAVITY_CHARGE, GarouContent.GRAVITY_IMPACT_AT + 3));
            LivingEntity target = living(emission.primaryTarget());
            if (target != null && target.isAlive() && !HelpUtility.isSaitamaServerSide(target)) {
                Vec3 pull = actor.getEyePosition().subtract(target.getBoundingBox().getCenter());
                if (pull.lengthSqr() > 1.0e-4) {
                    target.setDeltaMovement(target.getDeltaMovement().add(pull.normalize().scale(0.6)));
                    target.hurtMarked = true;
                }
            }
            actor.serverLevel().playSound(null, actor.getX(), actor.getEyeY(), actor.getZ(), SoundEvents.WARDEN_SONIC_CHARGE,
                    SoundSource.PLAYERS, 0.8f, 1.6f);
            return;
        }
        if (cue.equals(GarouContent.CUE_GRAVITY_IMPACT)) {
            if (!state().tags().contains(GarouContent.TAG_COSMIC)) return;
            // the punch opens the singularity where it lands: on the one it hit, at arm's length
            LivingEntity target = living(emission.primaryTarget());
            Vec3 centre;
            if (target != null && target.isAlive() && target.distanceTo(actor) <= GravityWells.MELEE_REACH) {
                strike(GarouContent.GRAVITY_STRIKE, target.getStringUUID());
                centre = target.getBoundingBox().getCenter();
            } else {
                centre = gravityPoint(2.2);
            }
            GravityWells.open(actor, centre);
            return;
        }
        if (cue.equals(GarouContent.CUE_GRAVITY_BARRAGE)) {
            if (!state().tags().contains(GarouContent.TAG_COSMIC)) {
                actor.displayClientMessage(net.minecraft.network.chat.Component.translatable("technique.garou.requires_cosmic"), true);
                return;
            }
            int length = GarouContent.GRAVITY_BARRAGE_FIRST + GarouContent.GRAVITY_BARRAGE_BLOWS * GarouContent.GRAVITY_BARRAGE_SPACING;
            GarouAnimation.play(actor, "garou_god_slayer_storm", length);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), garouStrikeAnchor(GarouContent.GRAVITY_STRIKE),
                    actor.getLookAngle(), 0.9f, GarouVfxPacket.GRAVITY_CHARGE, length));
            actor.serverLevel().playSound(null, actor.getX(), actor.getEyeY(), actor.getZ(), SoundEvents.WARDEN_SONIC_CHARGE,
                    SoundSource.PLAYERS, 0.9f, 1.2f);
            return;
        }
        if (cue.equals(GarouContent.CUE_GRAVITY_BARRAGE_BLOW)
                && emission.step().command() instanceof Timeline.Command.Cue blowCue) {
            if (!state().tags().contains(GarouContent.TAG_COSMIC)) return;
            // each blow drives a small singularity a little farther ahead, alternating sides
            int blow = blowCue.params().color();
            double ahead = 3.5 + blow * 1.3;
            double sideways = (blow % 2 == 0 ? 1 : -1) * (1.2 + (blow % 3) * 0.6);
            Vec3 look = actor.getLookAngle();
            Vec3 side = look.cross(new Vec3(0, 1, 0));
            side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
            Vec3 point = gravityPoint(Math.min(ahead, GravityWells.BARRAGE_REACH)).add(side.scale(sideways));
            actor.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(point, point).inflate(2.5),
                    e -> e != actor && e.isAlive()).forEach(e -> strike(GarouContent.GRAVITY_CRUSH_STRIKE, e.getStringUUID()));
            GravityWells.open(actor, point, GravityWells.BARRAGE_RADIUS, GravityWells.BARRAGE_LIFE);
            actor.serverLevel().playSound(null, point.x, point.y, point.z, SoundEvents.PLAYER_ATTACK_STRONG,
                    SoundSource.PLAYERS, 0.9f, 0.6f + blow * 0.08f);
            return;
        }
        if (cue.equals(GarouContent.CUE_GRAVITY)) {
            GarouAnimation.play(actor, "garou_gravity_knuckle", 14);
            gravityPull(emission, emission.timelineId().equals(new Id("onepunchcrafts", "timeline/garou_nuclear_gravity")));
            return;
        }
        if (cue.equals(GarouContent.CUE_NUCLEAR)) {
            if (!state().tags().contains(GarouContent.TAG_COSMIC)) {
                actor.displayClientMessage(net.minecraft.network.chat.Component.translatable("technique.garou.requires_cosmic"), true);
                return;
            }
            NuclearBlast.arm(actor);
            GarouAnimation.play(actor, "garou_nuclear_fission", 16);
            // gathered at the fist: at the eye, the caster's own camera sat inside it
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(),
                    garouStrikeAnchor(GarouContent.NUCLEAR_STRIKE), actor.getLookAngle(), 1.0f, GarouVfxPacket.NUCLEAR_CHARGE, 16));
            return;
        }
        if (cue.equals(GarouContent.CUE_NUCLEAR_DETONATE)) {
            if (NuclearBlast.disarm(actor)) NuclearBlast.detonate(actor, nuclearCentre(emission), this::nuclearHit);
            return;
        }
        if (cue.equals(GarouContent.CUE_NUCLEAR_GRAVITY)) {
            if (!state().tags().contains(GarouContent.TAG_COSMIC)) {
                actor.displayClientMessage(net.minecraft.network.chat.Component.translatable("technique.garou.requires_cosmic"), true);
                return;
            }
            GarouAnimation.play(actor, "garou_god_slayer_storm", GarouContent.NUCLEAR_GRAVITY_RELEASE_AT);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.getEyePosition(),
                    actor.getLookAngle(), 1.3f, GarouVfxPacket.NUCLEAR_GRAVITY_CHARGE, GarouContent.NUCLEAR_GRAVITY_FIRST + 2));
            return;
        }
        if (cue.equals(GarouContent.CUE_NUCLEAR_GRAVITY_BLOW)
                && emission.step().command() instanceof Timeline.Command.Cue blowCue) {
            if (!state().tags().contains(GarouContent.TAG_COSMIC)) return;
            int blow = blowCue.params().color();
            ServerLevel level = actor.serverLevel();
            if (blow == 0) {
                // the right hand opens the singularity on the target, close at hand, or just ahead
                LivingEntity target = living(emission.primaryTarget());
                Vec3 centre = target != null && target.isAlive() && target.distanceTo(actor) <= 8
                        ? target.getBoundingBox().getCenter() : gravityPoint(4);
                GravityWells.openContained(actor, centre, 12,
                        GarouContent.NUCLEAR_GRAVITY_RELEASE_AT - GarouContent.NUCLEAR_GRAVITY_FIRST + 1);
                level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 1.2f, 0.6f);
            } else if (blow % 2 == 0) {
                // the right hand again: the well drags them tighter
                GravityWells.yank(actor);
                level.playSound(null, actor.getX(), actor.getEyeY(), actor.getZ(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.8f, 0.6f);
            } else {
                // the left hand's fission burst falls into the well: it strikes those held in its core
                GravityWells.feed(actor).ifPresent(centre -> {
                    double core = GravityWells.containedCore(actor) * 1.6;
                    level.getEntitiesOfClass(LivingEntity.class, new AABB(centre, centre).inflate(core),
                            e -> e != actor && e.isAlive() && e.distanceToSqr(centre) <= core * core)
                            .forEach(e -> strike(GarouContent.NUCLEAR_GRAVITY_BURST_STRIKE, e.getStringUUID()));
                    GarouVfxPacket.broadcast(level, new GarouVfxPacket(actor.getId(), centre, actor.getLookAngle(),
                            0.8f, GarouVfxPacket.NUCLEAR_GRAVITY_IMPACT, 10));
                    level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.7f, 1.6f);
                });
            }
            return;
        }
        if (cue.equals(GarouContent.CUE_NUCLEAR_GRAVITY_RELEASE)) {
            // it can hold no more: everything it swallowed goes off at once, bigger for each burst
            // and for each technique of the combo it closes (Io)
            GravityWells.release(actor).ifPresent(released -> {
                int variety = MinecraftPowerDispatcher.comboVariety(actor, GarouContent.NUCLEAR_GRAVITY_KNUCKLE);
                double bonus = (1 + 0.25 * released.swallowed()) * com.onepunchcrafts.runtime.combat.ComboChain.bonus(variety);
                if (variety > 0) actor.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "technique.garou.nuclear_gravity_knuckle.finisher", variety,
                        String.format(java.util.Locale.ROOT, "%.2f", com.onepunchcrafts.runtime.combat.ComboChain.bonus(variety))), true);
                NuclearBlast.detonate(actor, released.centre(), (target, share) -> nuclearHit(target, share * bonus));
            });
            return;
        }
        if (cue.equals(GarouContent.CUE_PORTAL)) {
            GarouAnimation.play(actor, "garou_portal", 12);
            portalVfx(emission, false);
            return;
        }
        if (cue.equals(GarouContent.CUE_PORTAL_COMBO)) {
            GarouAnimation.play(actor, "garou_portal_combo", 32);
            portalVfx(emission, true);
            return;
        }
        if (cue.equals(GarouContent.CUE_ASCENSION_IMPACT)) {
            // He lands from the Moon: the crater opens under him and he climbs to his feet,
            // holding out his hand. A skipped or cancelled ascension has already moved on.
            if (!state().tags().contains(GarouContent.TAG_ASCENDING)) return;
            ServerLevel level = actor.serverLevel();
            GarouCrater.openOnce(actor.getUUID(), level, actor.blockPosition().below());
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, actor.getX(), actor.getY(), actor.getZ(), 3, 4, 1, 4, 0);
            level.playSound(null, actor.getX(), actor.getY(), actor.getZ(), SoundEvents.GENERIC_EXPLODE,
                    SoundSource.PLAYERS, 2.0f, 0.5f);
            GarouAnimation.play(actor, "garou_rise", GarouContent.ASCENSION_TICKS - GarouContent.ASCENSION_IMPACT_TICK);
            return;
        }
        if (cue.equals(GarouContent.CUE_COSMIC_FEAR_BURST)) {
            if (!state().tags().contains(GarouContent.TAG_COSMIC)) {
                actor.displayClientMessage(net.minecraft.network.chat.Component.translatable("technique.garou.requires_cosmic"), true);
                return;
            }
            GarouAnimation.play(actor, "garou_cosmic_fear_burst", 18);
            cosmicFearBurst();
            return;
        }
        if (cue.equals(GarouContent.CUE_COPIED_SERIOUS)) {
            if (!state().tags().contains(GarouContent.TAG_MODE_SAITAMA)) {
                actor.displayClientMessage(net.minecraft.network.chat.Component
                        .translatable("technique.garou.copied_serious_punch.requires_mode"), true);
                return;
            }
            GarouAnimation.play(actor, "garou_copied_serious", 26);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.getEyePosition(),
                    actor.getLookAngle(), 1.6f, GarouVfxPacket.COPIED_SERIOUS, 30));
            return;
        }
        if (cue.equals(GarouContent.CUE_COSMIC_CALAMITY)) {
            if (!state().tags().contains(GarouContent.TAG_COSMIC)) {
                actor.displayClientMessage(net.minecraft.network.chat.Component.translatable("technique.garou.requires_cosmic"), true);
                return;
            }
            GarouAnimation.play(actor, "garou_cosmic_calamity", 58);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.getEyePosition(),
                    actor.getLookAngle(), 2.0f, GarouVfxPacket.COSMIC_CALAMITY, 58));
            return;
        }
        if (cue.equals(SaitamaContent.CUE_TABLE_FLIP)) {
            // the grip: the slab grows while Z is held and is thrown when it is let go
            TableFlipSystem.grip(actor, false);
            return;
        }
        if (cue.equals(SaitamaContent.CUE_ORBIT_TABLE_FLIP)) {
            // still in development: never thrown from a release jar, whatever sends the cue
            TableFlipSystem.grip(actor, !net.minecraftforge.fml.loading.FMLEnvironment.production);
            return;
        }
        if (cue.equals(SaitamaContent.CUE_SERIOUS_WINDUP)) {
            HelpUtility.clientEffects(actor);
            SeriousPunchVfxPacket.broadcast(actor.serverLevel(), new SeriousPunchVfxPacket(
                    com.onepunchcrafts.common.vfx.SeriousPunchFront.nextInstanceId(),
                    origin(emission).add(0, actor.getEyeHeight(), 0).add(look(emission).scale(1.2)),
                    look(emission), SeriousPunch.WINDUP_TICKS, profile(SaitamaContent.SERIOUS_PUNCH)));
        } else if (cue.equals(SaitamaContent.CUE_BARRAGE)) {
            NetworkRegister.sendToAllClientsExcept(actor, new AnimationPacket(actor.getStringUUID(), "multiple_punches"));
            SaitamaVfxPacket.broadcast(actor.serverLevel(), new SaitamaVfxPacket(actor.getId(), actor.getEyePosition(),
                    actor.getLookAngle(), 1, SaitamaVfxPacket.STYLE_BARRAGE,
                    ConsecutiveNormalPunches.DURATION_TICKS, profile(SaitamaContent.NORMAL_PUNCH)));
            NormalBarragePressure.start(actor);
        } else if (cue.equals(SaitamaContent.CUE_WEAK_BARRAGE)) {
            NetworkRegister.sendToAllClientsExcept(actor, new AnimationPacket(actor.getStringUUID(), "multiple_punches"));
            SaitamaVfxPacket.broadcast(actor.serverLevel(), new SaitamaVfxPacket(actor.getId(), actor.getEyePosition(),
                    actor.getLookAngle(), 0.6f, SaitamaVfxPacket.STYLE_BARRAGE, 100,
                    profile(SaitamaContent.WEAK_PUNCH)));
        } else if (cue.equals(SaitamaContent.CUE_BARRAGE_HIT)) {
            float progress = ConsecutiveNormalPunches.progress(emission.step().tick());
            actor.serverLevel().playSound(null, actor.getX(), actor.getEyeY(), actor.getZ(),
                    SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS,
                    0.45f + progress * 0.2f, 0.8f + progress * 0.7f);
        } else if (cue.equals(SaitamaContent.CUE_BARRAGE_FINISH)) {
            barrageFinisher();
            NormalBarragePressure.finish(actor, actor.getEyePosition(), actor.getLookAngle());
        } else if (cue.equals(SaitamaContent.CUE_BARRAGE_END)) {
            NetworkRegister.sendToAllClientsExcept(actor, new AnimationPacket(actor.getStringUUID(), "stop"));
        }
    }

    /** Final beat: launch everyone still in the cone and blow one big impact. */
    private void barrageFinisher() {
        Vec3 origin = actor.getEyePosition();
        Vec3 look = actor.getLookAngle();
        double range = ConsecutiveNormalPunches.RANGE + 1.0;
        double minimumDot = Math.cos(Math.toRadians(ConsecutiveNormalPunches.HALF_ANGLE_DEGREES + 3.0));
        AABB bounds = new AABB(origin, origin.add(look.scale(range))).inflate(range);
        actor.serverLevel().getEntitiesOfClass(LivingEntity.class, bounds, target -> {
            if (target == actor || !target.isAlive()) return false;
            Vec3 toTarget = target.getBoundingBox().getCenter().subtract(origin);
            return toTarget.lengthSqr() <= range * range && toTarget.normalize().dot(look) >= minimumDot;
        }).forEach(target -> {
            target.hasImpulse = true;
            target.setDeltaMovement(target.getDeltaMovement().add(look.x * 3.0, 0.55, look.z * 3.0));
            target.hurtMarked = true;
        });
        Vec3 burst = origin.add(look.scale(3.0));
        SaitamaVfxPacket.broadcast(actor.serverLevel(), new SaitamaVfxPacket(actor.getId(),
                burst, look, 2.2f, SaitamaVfxPacket.STYLE_PUNCH_IMPACT, 18,
                profile(SaitamaContent.NORMAL_PUNCH)));
        actor.serverLevel().playSound(null, burst.x, burst.y, burst.z, SoundEvents.GENERIC_EXPLODE,
                SoundSource.PLAYERS, 1.4f, 0.7f);
    }

    /** Hit-stun without teleporting: repeated waves bleed away escape motion. */
    private void pinBarrageTarget(LivingEntity target) {
        // Boros breaking away is not held: he is propelled out of the barrage, as he re-formed after it in the manga.
        if (target instanceof com.onepunchcrafts.common.entity.BorosEntity boros && boros.breakingAway()) return;
        Vec3 movement = target.getDeltaMovement();
        target.setDeltaMovement(movement.x * 0.2, Math.min(movement.y, 0.08), movement.z * 0.2);
        target.hasImpulse = true;
        target.hurtMarked = true;
    }

    private void impactCue(LivingEntity target, DamageTier tier, Id strikeId) {
        if (tier == DamageTier.SERIOUS) return;
        float scale = tier == DamageTier.DRAGON ? 1.0f : 0.5f;
        Vec3 direction = target.position().subtract(actor.position());
        if (direction.lengthSqr() > 0) direction = direction.normalize();
        Vec3 contact = target.position().add(0, target.getBbHeight() * 0.6, 0);
        if (strikeId.equals(SaitamaContent.WEAKENING_STRIKE)) {
            if (profile(SaitamaContent.WEAKENING_PUNCH) == VfxProfile.NEW)
                SaitamaTechniqueVfxPacket.broadcast(actor.serverLevel(), new SaitamaTechniqueVfxPacket(
                        actor.getId(), contact, direction, scale,
                        SaitamaTechniqueVfxPacket.WEAKENING, 12));
            return;
        }
        Id technique = strikeId.equals(SaitamaContent.WEAK_STRIKE)
                ? SaitamaContent.WEAK_PUNCH : SaitamaContent.NORMAL_PUNCH;
        SaitamaVfxPacket.broadcast(actor.serverLevel(), new SaitamaVfxPacket(actor.getId(),
                contact, direction, scale,
                SaitamaVfxPacket.STYLE_PUNCH_IMPACT, tier == DamageTier.DRAGON ? 16 : 10,
                profile(technique)));
        double knockback = state().attributes().value(SaitamaContent.ATTR_ATTACK_KNOCKBACK);
        if (knockback > 0) {
            if (profile(SaitamaContent.ATTACK_KNOCKBACK) == VfxProfile.NEW)
                SaitamaTechniqueVfxPacket.broadcast(actor.serverLevel(), new SaitamaTechniqueVfxPacket(
                        actor.getId(), contact, direction, (float) Math.min(6.0, 0.5 + knockback / 20.0),
                        SaitamaTechniqueVfxPacket.ATTACK_KNOCKBACK, 12));
        }
    }

    private static boolean ignoresRecharge(AbilityBook.Emission emission) {
        return emission.parameters().getOrDefault(AbilityContext.IGNORE_RECHARGE, 0.0) != 0;
    }

    private static boolean isCrossFangStrike(Id strikeId) {
        return strikeId.equals(GarouContent.CROSS_FANG_STRIKE) || strikeId.equals(GarouContent.CROSS_FANG_FLOW_STRIKE)
                || strikeId.equals(GarouContent.CROSS_FANG_CUT_STRIKE);
    }

    private boolean isGarouStrike(Id strikeId) {
        return GarouContent.GAROU_STRIKES.contains(strikeId);
    }

    private boolean requiresCosmicForm(Id strikeId) {
        return strikeId.equals(GarouContent.GRAVITY_STRIKE) || strikeId.equals(GarouContent.GRAVITY_CRUSH_STRIKE)
                || strikeId.equals(GarouContent.GRAVITY_COLLAPSE_STRIKE) || strikeId.equals(GarouContent.NUCLEAR_STRIKE)
                || strikeId.equals(GarouContent.NUCLEAR_GRAVITY_STRIKE) || strikeId.equals(GarouContent.PORTAL_STRIKE_DAMAGE)
                || strikeId.equals(GarouContent.COSMIC_BURST_STRIKE) || strikeId.equals(GarouContent.COSMIC_STRIKE)
                || strikeId.equals(GarouContent.CALAMITY_STRIKE) || strikeId.equals(GarouContent.COPIED_SERIOUS_STRIKE);
    }

    /** Progression is intentionally kept at the Minecraft seam, where form state is authoritative. */
    private double garouDamageMultiplier(Id strikeId) {
        // Every blow grows with the form; a Serious one already settles the fight on its own terms.
        if (OnePunchRuntime.REGISTRIES.strikes.require(strikeId).damage().tier() == DamageTier.SERIOUS) return 1.0;
        return garouFormMultiplier(state().tags());
    }

    /** How much stronger Garou's martial blows are in his current form. */
    static double garouFormMultiplier(com.onepunchcrafts.runtime.state.TagSet tags) {
        boolean saitamaMode = tags.contains(GarouContent.TAG_MODE_SAITAMA);
        int stage = 0;
        for (int s = 4; s >= 1 && stage == 0; s--)
            if (tags.contains(GarouContent.MONSTER_STAGE_TAGS.get(s - 1))) stage = s;
        // the retired timed monster buff still counts, as the first carapace stage did
        if (stage == 0 && tags.contains(GarouContent.TAG_MONSTER)) return 1.8;
        return com.onepunchcrafts.runtime.combat.GarouMonsterizationRules.formStrength(stage,
                tags.contains(GarouContent.TAG_COSMIC), saitamaMode);
    }

    /**
     * How far Z can send the blast: far enough to watch the mushroom (some 300 blocks across) from
     * outside it and to set several off apart. The aim stops at the edge of the loaded world: past
     * it, the blast goes off there instead of loading chunks.
     */
    public static final double NUCLEAR_REACH = 600;

    /** Ground zero: the creature punched or aimed at, else the block aimed at, else open air ahead. */
    private Vec3 nuclearCentre(AbilityBook.Emission emission) {
        LivingEntity target = living(emission.primaryTarget());
        if (target != null && target.isAlive() && target.distanceTo(actor) < NUCLEAR_REACH + 16)
            return target.getBoundingBox().getCenter();
        Vec3 eye = actor.getEyePosition();
        Vec3 end = eye.add(actor.getLookAngle().scale(NUCLEAR_REACH));
        return com.onepunchcrafts.common.nuclear.LoadedRay.reach(actor.serverLevel(),
                new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, actor));
    }

    /** The Nuclear Fission strike scaled by the blast's falloff, without the per-target impact picture (the blast is the picture). */
    private void nuclearHit(LivingEntity target, double share) {
        var damage = OnePunchRuntime.REGISTRIES.strikes.require(GarouContent.NUCLEAR_STRIKE).damage();
        damage = damage.withAmount(damage.amount() * share * garouFormMultiplier(state().tags()));
        MinecraftDamageAdapter adapter = new MinecraftDamageAdapter(actor, target);
        OnePunchRuntime.DAMAGE.execute(new DamageContext(actor.getStringUUID(), adapter, damage), adapter);
    }

    private void garouImpact(LivingEntity target, Id strikeId) {
        ServerLevel level = actor.serverLevel();
        // Gameplay resolves with its authored cone/area. Presentation is a
        // separate concern: a strike starts at an anatomical hand/foot anchor
        // and ends at the first surface of the entity that was actually hit.
        Vec3 anchor = garouStrikeAnchor(strikeId);
        Vec3 contact = target.getBoundingBox().clip(anchor, target.getBoundingBox().getCenter())
                .orElse(target.getBoundingBox().getCenter());
        Vec3 travel = contact.subtract(anchor);
        Vec3 direction = travel.lengthSqr() < 1.0e-4 ? actor.getLookAngle() : travel.normalize();
        int style = garouImpactStyle(strikeId);
        float scale = garouImpactScale(strikeId);
        int life = switch (style) {
            case GarouVfxPacket.NUCLEAR_FISSION, GarouVfxPacket.NUCLEAR_GRAVITY_IMPACT,
                    GarouVfxPacket.COSMIC_CALAMITY, GarouVfxPacket.COPIED_SERIOUS -> 24;
            case GarouVfxPacket.GAMMA_IMPACT, GarouVfxPacket.CROSS_FANG -> 18;
            default -> 10;
        };
        GarouVfxPacket.broadcast(level, new GarouVfxPacket(actor.getId(), anchor, direction,
                (float) Math.max(0.12, travel.length()), GarouVfxPacket.STRIKE_TRAIL, 5));
        GarouVfxPacket.broadcast(level, new GarouVfxPacket(actor.getId(), contact, direction, scale, style, life));
        level.playSound(null, contact.x, contact.y, contact.z,
                scale >= 1.6f ? SoundEvents.GENERIC_EXPLODE
                        : strikeId.equals(GarouContent.JAB_STRIKE) || strikeId.equals(GarouContent.MONSTER_ARM_STRIKE)
                        ? SoundEvents.PLAYER_ATTACK_WEAK : strikeId.equals(GarouContent.SIDE_KICK_STRIKE)
                        || strikeId.equals(GarouContent.CROSS_STRIKE) ? SoundEvents.PLAYER_ATTACK_KNOCKBACK
                        : SoundEvents.PLAYER_ATTACK_CRIT,
                SoundSource.PLAYERS, scale >= 1.6f ? 1.45f : 0.65f, scale >= 1.6f ? 0.72f
                        : strikeId.equals(GarouContent.JAB_STRIKE) ? 1.35f : 0.95f);
    }

    private Vec3 garouStrikeAnchor(Id strikeId) {
        Vec3 look = actor.getLookAngle();
        Vec3 forward = new Vec3(look.x, 0, look.z);
        if (forward.lengthSqr() < 1.0e-4) forward = new Vec3(0, 0, 1);
        forward = forward.normalize();
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        Vec3 base = actor.position();

        if (strikeId.equals(GarouContent.JAB_STRIKE) && GarouCombatSystem.lowerHandStrike(actor))
            return base.add(right.scale(-0.35)).add(forward.scale(0.65)).add(0, 0.95, 0);
        if (strikeId.equals(GarouContent.MONSTER_ARM_STRIKE))
            return base.add(right.scale(GarouMonsterization.strikingHand(actor) == 0 ? -0.35 : 0.35))
                    .add(forward.scale(0.65)).add(0, 0.95, 0);
        if (strikeId.equals(GarouContent.JAB_STRIKE))
            return base.add(right.scale(-0.34)).add(forward.scale(0.48)).add(0, 1.17, 0);
        if (strikeId.equals(GarouContent.SIDE_KICK_STRIKE))
            return base.add(right.scale(0.43)).add(forward.scale(0.58)).add(0, 0.72, 0);
        if (strikeId.equals(GarouContent.UPPERCUT_STRIKE))
            return base.add(right.scale(0.32)).add(forward.scale(0.43)).add(0, 1.03, 0);
        if (strikeId.equals(GarouContent.CROSS_FANG_STRIKE) || strikeId.equals(GarouContent.GOD_SLAYER_STRIKE))
            return base.add(right.scale(0.26)).add(forward.scale(0.53)).add(0, 1.18, 0);
        // the Cross Fang's water comes from the left hand, its wind from the right
        if (strikeId.equals(GarouContent.CROSS_FANG_FLOW_STRIKE))
            return base.add(right.scale(-0.34)).add(forward.scale(0.48)).add(0, 1.17, 0);
        return base.add(right.scale(0.34)).add(forward.scale(0.48)).add(0, 1.17, 0);
    }

    private int garouImpactStyle(Id strikeId) {
        if (strikeId.equals(GarouContent.JAB_STRIKE) || strikeId.equals(GarouContent.MONSTER_ARM_STRIKE))
            return GarouVfxPacket.JAB_IMPACT;
        if (strikeId.equals(GarouContent.WHIRLWIND_STRIKE)) return GarouVfxPacket.WHIRLWIND_CUTS;
        if (strikeId.equals(GarouContent.CROSS_STRIKE) || strikeId.equals(GarouContent.HEAVY_STRIKE)) return GarouVfxPacket.CROSS_IMPACT;
        if (strikeId.equals(GarouContent.SIDE_KICK_STRIKE)) return GarouVfxPacket.SIDE_KICK_IMPACT;
        if (strikeId.equals(GarouContent.UPPERCUT_STRIKE)) return GarouVfxPacket.UPPERCUT_IMPACT;
        if (strikeId.equals(GarouContent.CROSS_FANG_STRIKE)) return GarouVfxPacket.CROSS_FANG;
        // the beats already drew each blow's crescent; a landed blow adds its contact burst
        if (strikeId.equals(GarouContent.CROSS_FANG_FLOW_STRIKE) || strikeId.equals(GarouContent.CROSS_FANG_CUT_STRIKE))
            return GarouVfxPacket.CROSS_IMPACT;
        if (strikeId.equals(GarouContent.GOD_SLAYER_STRIKE)) return GarouVfxPacket.GOD_SLAYER;
        if (strikeId.equals(GarouContent.GOD_SLAYER_STORM_STRIKE)) return GarouVfxPacket.GOD_SLAYER_HIT;
        if (strikeId.equals(GarouContent.GRAVITY_STRIKE)) return GarouVfxPacket.GRAVITY_KNUCKLE;
        if (strikeId.equals(GarouContent.NUCLEAR_STRIKE)) return GarouVfxPacket.NUCLEAR_FISSION;
        if (strikeId.equals(GarouContent.NUCLEAR_GRAVITY_STRIKE)) return GarouVfxPacket.NUCLEAR_GRAVITY_IMPACT;
        if (strikeId.equals(GarouContent.PORTAL_STRIKE_DAMAGE)) return GarouVfxPacket.PORTAL_STRIKE;
        if (strikeId.equals(GarouContent.COSMIC_BURST_STRIKE)) return GarouVfxPacket.COSMIC_FEAR_BURST;
        if (strikeId.equals(GarouContent.COSMIC_STRIKE)) return GarouVfxPacket.GAMMA_IMPACT;
        if (strikeId.equals(GarouContent.COPIED_SERIOUS_STRIKE)) return GarouVfxPacket.COPIED_SERIOUS;
        if (strikeId.equals(GarouContent.CALAMITY_STRIKE)) return GarouVfxPacket.COSMIC_CALAMITY;
        return GarouVfxPacket.MARTIAL_FLOW;
    }

    private float garouImpactScale(Id strikeId) {
        if (strikeId.equals(GarouContent.JAB_STRIKE) || strikeId.equals(GarouContent.MONSTER_ARM_STRIKE)) return 0.42f;
        if (strikeId.equals(GarouContent.CROSS_STRIKE) || strikeId.equals(GarouContent.UPPERCUT_STRIKE)) return 0.85f;
        if (strikeId.equals(GarouContent.CROSS_FANG_STRIKE) || strikeId.equals(GarouContent.GOD_SLAYER_STRIKE)) return 1.25f;
        if (strikeId.equals(GarouContent.CROSS_FANG_FLOW_STRIKE) || strikeId.equals(GarouContent.CROSS_FANG_CUT_STRIKE)) return 0.55f;
        if (strikeId.equals(GarouContent.NUCLEAR_STRIKE) || strikeId.equals(GarouContent.NUCLEAR_GRAVITY_STRIKE)) return 1.8f;
        if (strikeId.equals(GarouContent.COSMIC_STRIKE)) return 2.1f;
        if (strikeId.equals(GarouContent.COPIED_SERIOUS_STRIKE)) return 2.5f;
        if (strikeId.equals(GarouContent.CALAMITY_STRIKE)) return 3.2f;
        return 1.0f;
    }

    private void garouPhysicalImpact(LivingEntity target, Id strikeId) {
        Vec3 away = actor.position().subtract(target.position());
        if (away.lengthSqr() < 1.0e-4) away = actor.getLookAngle().scale(-1);
        // a finisher of the basic string knocks its target off balance: the storm can pin it
        if (strikeId.equals(GarouContent.CROSS_STRIKE) || strikeId.equals(GarouContent.SIDE_KICK_STRIKE))
            GodSlayerHold.launched(target);
        if (strikeId.equals(GarouContent.JAB_STRIKE) || strikeId.equals(GarouContent.MONSTER_ARM_STRIKE))
            target.knockback(0.12, away.x, away.z);
        else if (strikeId.equals(GarouContent.FLOW_STRIKE) || strikeId.equals(GarouContent.MARTIAL_STRIKE))
            target.knockback(0.18, away.x, away.z);
        else if (strikeId.equals(GarouContent.CROSS_STRIKE)) target.knockback(1.35, away.x, away.z);
        else if (strikeId.equals(GarouContent.SIDE_KICK_STRIKE)) target.knockback(2.8, away.x, away.z);
        else if (strikeId.equals(GarouContent.UPPERCUT_STRIKE)) {
            GodSlayerHold.launched(target);
            target.knockback(0.65, away.x, away.z);
            target.setDeltaMovement(target.getDeltaMovement().add(0, 1.15, 0));
        } else if (strikeId.equals(GarouContent.CROSS_FANG_STRIKE))
            target.knockback(GarouCombatSystem.crossFangPiercing(actor) ? 3.2 : 2.1, away.x, away.z);
        else if (strikeId.equals(GarouContent.CROSS_FANG_FLOW_STRIKE) || strikeId.equals(GarouContent.CROSS_FANG_CUT_STRIKE)) {
            // an unbroken assault: each blow draws the target to a point just ahead instead of
            // throwing it off, so the next one still reaches it
            // close enough that the arm reaches it: the blows visibly connect
            Vec3 hold = actor.getEyePosition().add(actor.getLookAngle().scale(1.4)).subtract(0, target.getBbHeight() * 0.6, 0);
            Vec3 pull = hold.subtract(target.position()).scale(0.35);
            if (pull.length() > 1.2) pull = pull.normalize().scale(1.2);
            target.setDeltaMovement(pull);
        }
        else if (strikeId.equals(GarouContent.GOD_SLAYER_STRIKE)) {
            // the instant blow buries whoever was pinned to the ground, and throws everyone else off
            if (GodSlayerHold.finish(target)) target.setDeltaMovement(0, -1, 0);
            else {
                target.knockback(2.4, away.x, away.z);
                target.setDeltaMovement(target.getDeltaMovement().add(0, 0.35, 0));
            }
        } else if (strikeId.equals(GarouContent.GOD_SLAYER_STORM_STRIKE)) {
            // held where they stand: even the fastest cannot slip out of the storm
            GodSlayerHold.strike(actor, target);
        }
        else if (strikeId.equals(GarouContent.GRAVITY_STRIKE)) GravityWells.crush(actor, target);
        else if (strikeId.equals(GarouContent.NUCLEAR_STRIKE) || strikeId.equals(GarouContent.NUCLEAR_GRAVITY_STRIKE))
            target.knockback(3.2, away.x, away.z);
        else if (strikeId.equals(GarouContent.COSMIC_BURST_STRIKE)) target.knockback(2.0, away.x, away.z);
        else if (strikeId.equals(GarouContent.COSMIC_STRIKE)) target.knockback(4.2, away.x, away.z);
        else if (strikeId.equals(GarouContent.CALAMITY_STRIKE)) {
            target.knockback(4.8, away.x, away.z);
            target.setDeltaMovement(target.getDeltaMovement().add(0, 0.8, 0));
        }
        target.hasImpulse = true;
        target.hurtMarked = true;
    }

    private void opponentMode(AbilityBook.Emission emission) {
        if (state().tags().contains(GarouContent.TAG_MODE)) {
            state().tags().remove(GarouContent.TAG_MODE);
            state().tags().remove(GarouContent.TAG_MODE_SAITAMA);
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), actor.getEyePosition(),
                    actor.getLookAngle(), 0.75f, GarouVfxPacket.MODE_SCAN, 10));
            return;
        }
        LivingEntity target = living(emission.primaryTarget());
        state().tags().add(GarouContent.TAG_MODE);
        boolean saitama = state().tags().contains(GarouContent.TAG_COSMIC)
                && target != null && HelpUtility.isSaitamaServerSide(target);
        if (saitama) state().tags().add(GarouContent.TAG_MODE_SAITAMA);
        GarouAnimation.play(actor, saitama ? "garou_mode_saitama" : "garou_mode_scan", 12);
        Vec3 focus = target == null ? actor.getEyePosition().add(actor.getLookAngle().scale(4))
                : target.getBoundingBox().getCenter();
        GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), focus, actor.getLookAngle(),
                saitama ? 1.25f : 0.9f, GarouVfxPacket.MODE_SCAN, 16));
        actor.serverLevel().playSound(null, actor.getX(), actor.getEyeY(), actor.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                SoundSource.PLAYERS, 0.7f, saitama ? 0.75f : 1.25f);
    }

    /** A point `distance` ahead along Garou's aim, stopping short of the first wall (and of unloaded land). */
    private Vec3 gravityPoint(double distance) {
        Vec3 eye = actor.getEyePosition();
        Vec3 look = actor.getLookAngle();
        Vec3 reached = com.onepunchcrafts.common.nuclear.LoadedRay.reach(actor.serverLevel(), new ClipContext(eye,
                eye.add(look.scale(distance + 1)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, actor));
        return reached.subtract(look.scale(1));
    }

    private void gravityPull(AbilityBook.Emission emission, boolean nuclear) {
        LivingEntity target = living(emission.primaryTarget());
        Vec3 fist = actor.getEyePosition().add(actor.getLookAngle().scale(1.1));
        if (target != null) {
            Vec3 pull = fist.subtract(target.getBoundingBox().getCenter());
            if (pull.lengthSqr() > 1.0e-4) {
                double strength = nuclear ? 0.72 : 0.42;
                target.setDeltaMovement(target.getDeltaMovement().add(pull.normalize().scale(strength)));
                target.hasImpulse = true;
                target.hurtMarked = true;
            }
        }
        GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), fist, actor.getLookAngle(),
                nuclear ? 1.45f : 1.0f, GarouVfxPacket.GRAVITY_KNUCKLE, 14));
    }

    private void portalVfx(AbilityBook.Emission emission, boolean combo) {
        LivingEntity target = living(emission.primaryTarget());
        Vec3 start = actor.getEyePosition().add(actor.getLookAngle().scale(1.2));
        int style = combo ? GarouVfxPacket.PORTAL_COMBO : GarouVfxPacket.PORTAL;
        GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), start, actor.getLookAngle(),
                combo ? 1.1f : 0.9f, style, combo ? 32 : 14));
        if (target != null) {
            Vec3 focus = target.getBoundingBox().getCenter();
            GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), focus, actor.getLookAngle(),
                    combo ? 1.55f : 1.0f, style, combo ? 32 : 14));
        }
        actor.serverLevel().playSound(null, start.x, start.y, start.z, SoundEvents.ENDERMAN_TELEPORT,
                SoundSource.PLAYERS, combo ? 1.05f : 0.7f, combo ? 0.52f : 0.82f);
    }

    private void cosmicFearBurst() {
        Vec3 center = actor.getBoundingBox().getCenter();
        GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), center.add(actor.getLookAngle().scale(4)), actor.getLookAngle(),
                2.1f, GarouVfxPacket.COSMIC_FEAR_BURST, 24));
        AABB area = actor.getBoundingBox().inflate(10, 5, 10);
        actor.serverLevel().getEntitiesOfClass(LivingEntity.class, area, target -> target != actor && target.isAlive())
                .forEach(target -> {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 2, false, true, true));
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1, false, true, true));
                });
    }

    private void garouEffectCue(Id cue) {
        ServerLevel level = actor.serverLevel();
        if (cue.equals(GarouContent.CUE_ADAPTATION)) {
            GarouAnimation.play(actor, "garou_adaptation", 20);
            GarouVfxPacket.broadcast(level, new GarouVfxPacket(actor.getId(), actor.position(), actor.getLookAngle(),
                    1, GarouVfxPacket.ADAPTATION, 28));
            level.playSound(null, actor.getX(), actor.getEyeY(), actor.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 0.8f, 1.45f);
        } else if (cue.equals(GarouContent.CUE_MONSTERIZE)) {
            GarouAnimation.play(actor, "garou_monsterize", 32);
            GarouVfxPacket.broadcast(level, new GarouVfxPacket(actor.getId(), actor.position(), actor.getLookAngle(),
                    1, GarouVfxPacket.MONSTERIZE, 38));
            level.playSound(null, actor.getX(), actor.getEyeY(), actor.getZ(), SoundEvents.WITHER_SPAWN,
                    SoundSource.PLAYERS, 0.45f, 1.5f);
        } else if (cue.equals(GarouContent.CUE_ASCENSION_START)) {
            // the cinematic opens on him beaten and on his back; the awakening pose replaces this
            GarouAnimation.play(actor, "garou_fallen", GarouContent.ASCENSION_IMPACT_TICK);
            GarouCrater.reset(actor.getUUID());
            Vec3 look = actor.getLookAngle();
            Vec3 facing = new Vec3(look.x, 0, look.z);
            GarouVfxPacket.broadcast(level, new GarouVfxPacket(actor.getId(), actor.position(),
                    facing.lengthSqr() < 1.0e-4 ? new Vec3(0, 0, 1) : facing.normalize(), 1,
                    GarouVfxPacket.COSMIC_ASCENSION, GarouContent.ASCENSION_TICKS));
        } else if (cue.equals(GarouContent.CUE_ASCENSION_END)) {
            // He comes down from the Moon onto this spot: the crater opens under him (where the
            // world allows destruction), and the form is handed over. Natural expiry and a skip
            // both land here.
            GarouCrater.openOnce(actor.getUUID(), level, actor.blockPosition().below());
            state().effects().apply(OnePunchRuntime.REGISTRIES.effects.require(GarouContent.EFFECT_COSMIC_FEAR),
                    level.getGameTime(), this::effect);
            // the awakening comes back whole: full now, so the cosmic maximum keeps it full
            if (GarouCosmicAwakening.consumeRestore(actor)) actor.setHealth(actor.getMaxHealth());
            NetworkRegister.sendToPlayer(actor, new PowerStateSnapshotPacket(PowerStateCodec.encode(state())));
            // he ends in his fighting stance, the awakening pose the form plays replaced by it
            GarouAnimation.play(actor, "garou_fight_pose", 70);
        } else if (cue.equals(GarouContent.CUE_COSMIC_START)) {
            GarouAnimation.play(actor, "garou_cosmic_awaken", 40);
            GarouVfxPacket.broadcast(level, new GarouVfxPacket(actor.getId(), actor.position(), actor.getLookAngle(),
                    1.35f, GarouVfxPacket.COSMIC_AWAKENING, 42));
            GarouVfxPacket.broadcast(level, new GarouVfxPacket(actor.getId(), actor.position(), actor.getLookAngle(),
                    1, GarouVfxPacket.COSMIC_AURA, 240));
            level.playSound(null, actor.getX(), actor.getEyeY(), actor.getZ(), SoundEvents.END_PORTAL_SPAWN,
                    SoundSource.PLAYERS, 0.55f, 1.65f);
        } else if (cue.equals(GarouContent.CUE_COSMIC_END)) {
            if (state().tags().contains(GarouContent.TAG_MODE_SAITAMA)) state().tags().remove(GarouContent.TAG_MODE_SAITAMA);
            GarouVfxPacket.broadcast(level, new GarouVfxPacket(actor.getId(), actor.position(), actor.getLookAngle(),
                    1.2f, GarouVfxPacket.COSMIC_END, 18));
            level.playSound(null, actor.getX(), actor.getEyeY(), actor.getZ(), SoundEvents.ENDERMAN_TELEPORT,
                    SoundSource.PLAYERS, 0.7f, 0.55f);
        }
    }

    private void gammaRayBurst() {
        if (!state().tags().contains(GarouContent.TAG_COSMIC)) {
            actor.displayClientMessage(net.minecraft.network.chat.Component.translatable("technique.garou.gamma_ray_burst.requires_cosmic"), true);
            return;
        }
        Vec3 origin = actor.getEyePosition();
        Vec3 direction = actor.getLookAngle();
        double length = 48;
        double radius = 2.35;
        Vec3 end = origin.add(direction.scale(length));
        GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), origin, direction,
                (float) length, GarouVfxPacket.GAMMA_BEAM, 12));
        AABB bounds = new AABB(origin, end).inflate(radius);
        actor.serverLevel().getEntitiesOfClass(LivingEntity.class, bounds, target -> {
            if (target == actor || !target.isAlive()) return false;
            Vec3 relative = target.getBoundingBox().getCenter().subtract(origin);
            double along = relative.dot(direction);
            return along >= 0 && along <= length
                    && relative.subtract(direction.scale(along)).lengthSqr() <= radius * radius;
        }).forEach(target -> strike(GarouContent.COSMIC_STRIKE, target.getStringUUID()));
        actor.serverLevel().playSound(null, origin.x, origin.y, origin.z, SoundEvents.GENERIC_EXPLODE,
                SoundSource.PLAYERS, 1.7f, 0.55f);
    }

    private void stripEquipment(LivingEntity target) {
        for (InteractionHand hand : InteractionHand.values()) {
            target.spawnAtLocation(target.getItemInHand(hand));
            target.setItemInHand(hand, ItemStack.EMPTY);
        }
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            target.spawnAtLocation(target.getItemBySlot(slot));
            target.setItemSlot(slot, ItemStack.EMPTY);
        }
    }

    private String resolveTarget(Timeline.TargetRef reference, AbilityBook.Emission emission) {
        if (reference == Timeline.TargetRef.PRIMARY) return emission.primaryTarget();
        int index = Math.max(0, emission.step().tick() / 5);
        return index < emission.capturedTargets().size() ? emission.capturedTargets().get(index) : null;
    }

    private LivingEntity living(String id) {
        if (id == null) return null;
        try {
            Entity entity = actor.serverLevel().getEntity(UUID.fromString(id));
            return entity instanceof LivingEntity living ? living : null;
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private Vec3 origin(AbilityBook.Emission emission) {
        return new Vec3(value(emission, "origin_x", actor.getX()), value(emission, "origin_y", actor.getY()),
                value(emission, "origin_z", actor.getZ()));
    }

    private Vec3 look(AbilityBook.Emission emission) {
        Vec3 look = new Vec3(value(emission, "look_x", actor.getLookAngle().x),
                value(emission, "look_y", actor.getLookAngle().y), value(emission, "look_z", actor.getLookAngle().z));
        return look.lengthSqr() == 0 ? actor.getLookAngle() : look.normalize();
    }

    private double value(AbilityBook.Emission emission, String key, double fallback) {
        return emission.parameters().getOrDefault(key, fallback);
    }

    private com.onepunchcrafts.runtime.state.PowerState state() {
        return HelpUtility.getSkillData(actor).getPowerState();
    }

    private VfxProfile profile(Id technique) { return state().vfxPreferences().get(technique); }
}
