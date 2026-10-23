package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.GarouCombatStatusPacket;
import com.onepunchcrafts.runtime.combat.GarouCombatState;
import com.onepunchcrafts.runtime.combat.GarouMovementMath;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.onepunchcrafts.network.packet.GarouCombatInputPacket.*;

/** Garou's optional combat traversal. Special techniques retain their own timelines and cadence. */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GarouCombatSystem {
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final double TARGET_RANGE = 128;
    private static final String FLIGHT_GRAVITY = "onepunchcrafts:garou_flight_gravity";

    private GarouCombatSystem() {}

    private static final class Session {
        final GarouCombatState state = new GarouCombatState();
        final com.onepunchcrafts.runtime.combat.GarouAdaptationState adaptation =
                new com.onepunchcrafts.runtime.combat.GarouAdaptationState();
        int sequence = -1, flags, airJumpsUsed;
        long heavyAt=Long.MAX_VALUE, heavyReadyAt=Long.MIN_VALUE, heavyAgainAt=Long.MIN_VALUE;
        long lastInput, lastDash = Long.MIN_VALUE, pursuitUntil, parriedUntil;
        UUID target, exchangeTarget, pendingTarget;
        com.onepunchcrafts.api.Id pendingStrike;
        final com.onepunchcrafts.runtime.combat.MartialString string = new com.onepunchcrafts.runtime.combat.MartialString();
        long counterHitAt = Long.MIN_VALUE;
        long basicStartedAt, contactAt, recoveryUntil, exchangeUntil, liftUntil, braceGuardAt = Long.MIN_VALUE;
        boolean exchangeAirborne, splitGuardAttack, sentGuardPose;
        long guardSoundAt = Long.MIN_VALUE / 2;

        Vec3 dashVelocity = Vec3.ZERO;
        boolean dashNeedsRelease, airDashUsed, guardNeedsRelease, flightActive, previousNoGravity;
        GarouMovementMath.FlightForm lastFlightForm = GarouMovementMath.FlightForm.NONE;
        int lastTargetId = -2;
        // Cross Fang: the flowing stance's end, whether it deflected a blow, and the piercing assault's end
        long crossFangFlowUntil = Long.MIN_VALUE, crossFangPiercingUntil = Long.MIN_VALUE;
        boolean crossFangDeflected;
    }

    /** Targets a piercing Cross Fang is cutting through, until the given tick: their guard does not mitigate. */
    private static final Map<UUID, Long> PIERCED = new HashMap<>();

    /** Opens the Cross Fang's flowing stance: a frontal blow until `until` is deflected. */
    public static void startCrossFangFlow(ServerPlayer player, long until) {
        if (!eligible(player)) return;
        Session session = SESSIONS.computeIfAbsent(player.getUUID(), ignored -> new Session());
        session.crossFangFlowUntil = until;
        session.crossFangDeflected = false;
    }

    /** Ends the stance and starts the assault; it pierces when the stance deflected something. */
    public static boolean startCrossFangAssault(ServerPlayer player, long until) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) return false;
        session.crossFangFlowUntil = Long.MIN_VALUE;
        boolean piercing = session.crossFangDeflected;
        session.crossFangPiercingUntil = piercing ? until : Long.MIN_VALUE;
        return piercing;
    }

    public static boolean crossFangPiercing(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session != null && session.crossFangPiercingUntil >= player.serverLevel().getGameTime();
    }

    /** The next blows on `target` until `until` go through its guard, as the piercing assault does. */
    public static void pierce(LivingEntity target, long until) {
        // only a Garou's guard mitigates through this system; other targets keep no mark
        if (target instanceof ServerPlayer) PIERCED.merge(target.getUUID(), until, Math::max);
        // a raised shield drops, as an axe makes it
        if (target instanceof net.minecraft.world.entity.player.Player player && player.isBlocking())
            player.disableShield(true);
    }

    /**
     * The flowing stance takes a frontal blow (melee or projectile) and lets it slide off. Saitama's
     * blows are not deflected, as the guard does not mitigate them either.
     */
    private static boolean deflectCrossFang(LivingHurtEvent event, ServerPlayer player, Session session, long now) {
        var source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypeTags.BYPASSES_EFFECTS)
                || source.is(DamageTypeTags.IS_EXPLOSION)) return false;
        if (!(source.getEntity() instanceof LivingEntity attacker) || attacker == player
                || HelpUtility.isSaitamaServerSide(attacker)) return false;
        Vec3 from = source.getSourcePosition() != null ? source.getSourcePosition() : attacker.getEyePosition();
        Vec3 to = from.subtract(player.getEyePosition()).multiply(1, 0, 1);
        if (to.lengthSqr() < 1e-6) return false;
        Vec3 facing = player.getLookAngle().multiply(1, 0, 1).normalize();
        if (facing.dot(to.normalize()) < 0.2) return false;
        GarouMonsterization.pressure(player, attacker, event.getAmount());
        GarouMonsterization.response(player, attacker);
        event.setAmount(0);
        event.setCanceled(true);
        session.crossFangDeflected = true;
        if (source.getDirectEntity() == attacker && to.lengthSqr() < 64)
            attacker.knockback(0.4, attacker.getX() - player.getX(), attacker.getZ() - player.getZ());
        com.onepunchcrafts.network.packet.GarouVfxPacket.broadcast(player.serverLevel(),
                new com.onepunchcrafts.network.packet.GarouVfxPacket(player.getId(), player.getEyePosition(),
                        to.normalize(), 1, com.onepunchcrafts.network.packet.GarouVfxPacket.CROSS_FANG_DEFLECT, 8));
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED,
                SoundSource.PLAYERS, 0.6f, 1.4f);
        return true;
    }

    private static boolean eligible(ServerPlayer player) {
        var state = HelpUtility.getSkillData(player).getPowerState();
        return player.isAlive() && !player.isSpectator() && !player.isPassenger()
                && state.powerSetId().equals(GarouContent.POWER_SET)
                && !state.tags().contains(GarouContent.TAG_ASCENDING);
    }

    public static void input(ServerPlayer player, int sequence, int flags) {
        if (!eligible(player) || GodSlayerHold.isHeld(player) || GravityWells.crushed(player)) return;
        Session session = SESSIONS.computeIfAbsent(player.getUUID(), ignored -> new Session());
        long now = player.serverLevel().getGameTime();
        if (sequence <= session.sequence) return;
        session.sequence = sequence;
        if((flags & DASH_HELD)==0)session.dashNeedsRelease=false;
        boolean dashPressed=(flags & DASH)!=0 && !session.dashNeedsRelease;
        if((flags & DASH)!=0)session.dashNeedsRelease=true;
        session.flags = flags;
        session.lastInput = now;
        if ((flags & SUSPEND) != 0) {
            cancelBasic(player, session);
            session.liftUntil = 0;
            session.flags = SUSPEND;
            session.heavyAt=Long.MAX_VALUE;
            session.state.clear();
            session.pursuitUntil = 0;
            sendStatus(player, session, now);
            return;
        }
        boolean cosmic = cosmic(player);
        boolean aerial = cosmic || GarouMonsterization.winged(player);
        var form = GarouMovementMath.flightForm(cosmic, GarouMonsterization.winged(player));
        if (session.lastFlightForm != form) {
            session.state.clear();
            session.pursuitUntil = 0;
            session.lastFlightForm = form;
        }
        if ((flags & AIR_JUMP)!=0 && !player.onGround() && !aerial
                && GarouFlightCollision.environmentAllows(player)
                && session.airJumpsUsed<GarouPhysicality.airJumpLimit(player)) {
            session.airJumpsUsed++;
            session.heavyAt=Long.MAX_VALUE;
            GarouPhysicality.airJump(player);
            session.state.clear();
            session.pursuitUntil=0;
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
        }
        if ((flags & HEAVY_ATTACK)!=0 && now>=session.heavyReadyAt && now>=session.heavyAgainAt && !session.state.dashing(now)
                && (flags & (DASH | PURSUE | AIR_JUMP))==0) {
            // garou_cross reaches full extension at 0.28 seconds (about six ticks).
            cancelBasic(player, session);
            session.heavyAt=now+6;
            session.heavyReadyAt=now+10;
            // a committed blow, not a spammable one: the basic string stays the steady offense
            session.heavyAgainAt=now+20;
            session.pursuitUntil=0;
            session.state.setGuard(false,now);
            session.guardNeedsRelease=true;
            GarouAnimation.play(player,"garou_cross",10);
        }
        if ((flags & TARGET) != 0) {
            session.target = session.target == null ? acquire(player) : null;
            session.pursuitUntil = 0;
            sendStatus(player, session, now);
        }
        if (dashPressed && now != session.lastDash) {
            float forward = ((flags & FORWARD) != 0 ? 1 : 0) - ((flags & BACK) != 0 ? 1 : 0);
            float strafe = ((flags & RIGHT) != 0 ? 1 : 0) - ((flags & LEFT) != 0 ? 1 : 0);
            float vertical = aerial ? ((flags & JUMP) != 0 ? 1 : 0) - ((flags & DESCEND) != 0 ? 1 : 0) : 0;
            if ((aerial || player.onGround() || !session.airDashUsed)
                    && session.state.startDash(now, forward, strafe, vertical, aerial)) {
                cancelBasic(player, session);
                cancelMartialRecovery(player, now);
                var v = GarouMovementMath.aimedDash(player.getYRot(), player.getXRot(), cosmic);
                session.heavyAt=Long.MAX_VALUE;
                session.dashVelocity = new Vec3(v.x(), v.y(), v.z());
                if (!player.onGround()) session.airDashUsed = true;
                session.lastDash = now;
                session.pursuitUntil = 0;
                if ((flags & GUARD) != 0) session.guardNeedsRelease = true;
                player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP,
                        SoundSource.PLAYERS, 0.35f, cosmic ? 1.3f : 1.0f);
            }
        }
        if ((flags & PURSUE) != 0) {
            if (session.target == null) {
                // Prefer the last launched opponent only when the player explicitly asks to pursue.
                Entity recent = session.exchangeTarget == null || now > session.exchangeUntil ? null
                        : player.serverLevel().getEntity(session.exchangeTarget);
                if (recent instanceof LivingEntity living && validTarget(player, living) && visibleLoaded(player, living)
                        && player.distanceToSqr(living) <= TARGET_RANGE * TARGET_RANGE) session.target = session.exchangeTarget;
                else session.target = acquire(player);
            }
            boolean continuation = session.target != null && session.target.equals(session.exchangeTarget)
                    && now <= session.exchangeUntil && session.exchangeAirborne;
            if (target(player, session) != null && (aerial || player.onGround() || continuation)) {
                cancelBasic(player, session);
                cancelMartialRecovery(player, now);
                if (continuation && !aerial) session.liftUntil = now + 16;
                if (now >= session.pursuitUntil) GarouAnimation.play(player, "garou_approach", 10);
                session.heavyAt=Long.MAX_VALUE;
                session.pursuitUntil = now + 40;
                if ((flags & GUARD) != 0) session.guardNeedsRelease = true;
                session.state.setGuard(false, now);
            }
        }
        // Stop one-shot bits persisting in keepalive input.
        session.flags &= ~(DASH | TARGET | PURSUE | AIR_JUMP | HEAVY_ATTACK);
    }

    private static boolean heldCombat(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator()
                && HelpUtility.getSkillData(player).getPowerState().powerSetId().equals(GarouContent.POWER_SET)
                && !HelpUtility.getSkillData(player).getPowerState().tags().contains(GarouContent.TAG_ASCENDING)
                && player.getVehicle() instanceof com.onepunchcrafts.common.entity.BorosEntity boros && boros.holding(player);
    }
    public static void tick(ServerPlayer player) {
        if(heldCombat(player)) {
            Session held=SESSIONS.get(player.getUUID());
            if(held!=null) {
                held.flags=0;held.state.clear();held.pursuitUntil=0;held.liftUntil=0;
                updateFlight(player,held,false);
                if(GodSlayerHold.isHeld(player) || GravityWells.crushed(player))cancelBasic(player,held);
                else resolveBasic(player,held,player.serverLevel().getGameTime());
            }
            return;
        }
        if (!eligible(player)) { clear(player); return; }
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) {
            if (!cosmic(player) && !GarouMonsterization.winged(player)) return;
            session = new Session();
            SESSIONS.put(player.getUUID(), session);
        }
        long now = player.serverLevel().getGameTime();
        boolean cosmic = cosmic(player);
        var form = GarouMovementMath.flightForm(cosmic, GarouMonsterization.winged(player));
        boolean aerial = form != GarouMovementMath.FlightForm.NONE;
        if (GodSlayerHold.isHeld(player) || GravityWells.crushed(player)) {
            session.flags = 0;
            session.heavyAt=Long.MAX_VALUE;
            cancelBasic(player, session);
            session.liftUntil = 0;
            session.state.clear();
            session.pursuitUntil = 0;
            updateFlight(player, session, false);
            if (now % 4 == 0) sendStatus(player, session, now);
            return;
        }
        if (now - session.lastInput > 20) {
            session.flags = 0;
            session.pursuitUntil = 0;
        }
        if (session.lastFlightForm != form) {
            session.state.clear();
            session.pursuitUntil = 0;
        }
        session.lastFlightForm = form;
        LivingEntity target = target(player, session);
        if (session.target != null && target == null) { session.target = null; session.pursuitUntil = 0; }
        if (player.onGround() || !GarouFlightCollision.environmentAllows(player)) session.airJumpsUsed=0;
        resolveBasic(player, session, now);
        if (now>=session.heavyAt) {
            session.heavyAt=Long.MAX_VALUE;
            GarouPhysicality.heavyPunch(player);
        }
        if (player.onGround()) session.airDashUsed = false;
        boolean dashing = session.state.dashing(now);
        boolean pursuing = target != null && now < session.pursuitUntil;
        boolean combatLift = !aerial && now < session.liftUntil && GarouFlightCollision.environmentAllows(player)
                && (pursuing || (session.flags & JUMP) != 0) && (session.flags & (DESCEND | SUSPEND)) == 0;
        if (!combatLift && !aerial) session.liftUntil = 0;
        boolean flying = (aerial || combatLift) && GarouFlightCollision.environmentAllows(player)
                && (!player.onGround() || (session.flags & JUMP) != 0 || dashing || pursuing);
        boolean wasFlying = session.flightActive;
        updateFlight(player, session, flying);
        boolean wasGuarding = session.state.guardHeld();
        if ((session.flags & GUARD) == 0) session.guardNeedsRelease = false;
        session.state.setGuard((session.flags & GUARD) != 0 && !session.guardNeedsRelease && !dashing && !pursuing && now>=session.heavyReadyAt
                && (session.pendingStrike == null || GarouMonsterization.stage(player) == 4 && !cosmic), now);
        if (session.state.guardHeld() && !wasGuarding) cancelMartialRecovery(player, now);
        if (session.state.guardHeld() && (!wasGuarding || now % 20 == 0)
                && GarouContent.FLOWING_WATER.equals(HelpUtility.getSkillData(player).getPowerState().abilities().selectedTechnique())) {
            // A semantic refresh maintains controlled water while guarding, without restarting a combo.
            com.onepunchcrafts.network.packet.GarouVfxPacket.broadcast(player.serverLevel(),
                    new com.onepunchcrafts.network.packet.GarouVfxPacket(player.getId(), player.getEyePosition(),
                            player.getLookAngle(), 1, com.onepunchcrafts.network.packet.GarouVfxPacket.MARTIAL_FLOW, 8));
        }
        Vec3 motion = null;
        if (dashing) motion = session.dashVelocity;
        else if (pursuing) {
            Vec3 to = target.getBoundingBox().getCenter().subtract(player.getBoundingBox().getCenter());
            double stop = 2.2 + target.getBbWidth() * 0.5;
            if (to.length() <= stop || (session.flags & (BACK | LEFT | RIGHT | DESCEND | GUARD)) != 0) {
                session.pursuitUntil = 0;
                motion = player.getDeltaMovement().scale(0.35);
            } else {
                Vec3 predicted = to.add(target.getDeltaMovement().scale(Math.min(4, to.length() / 4)));
                if (!aerial && !combatLift && !player.onGround()) { session.pursuitUntil = 0; predicted = Vec3.ZERO; }
                if (!aerial && !combatLift) predicted = new Vec3(predicted.x, 0, predicted.z);
                double speed = Math.min(cosmic ? GarouMovementMath.COSMIC_DASH_SPEED : GarouMovementMath.BASE_DASH_SPEED,
                        Math.max(0, to.length() - stop));
                motion = predicted.normalize().scale(speed);
            }
        } else if (combatLift) {
            Vec3 current = player.getDeltaMovement();
            motion = new Vec3(current.x, Math.max(0, current.y * 0.55), current.z);
        } else if (flying) {
            Vec3 current = player.getDeltaMovement();
            var flight = GarouMovementMath.flight(form, player.getYRot(), player.getXRot(),
                    axis(session.flags, FORWARD, BACK), axis(session.flags, RIGHT, LEFT),
                    axis(session.flags, JUMP, DESCEND), new GarouMovementMath.Vector(current.x, current.y, current.z),
                    (session.flags & BOOST) != 0, session.state.guardHeld() || (session.flags & SUSPEND) != 0);
            motion = new Vec3(flight.x(), flight.y(), flight.z());
        }
        if (motion != null) {
            Vec3 safe = flying && !dashing && !pursuing ? GarouFlightCollision.clip(player, motion) : clipMotion(player, motion);
            boolean blocked = safe.subtract(motion).lengthSqr() > 0.0001;
            if (blocked) {
                session.pursuitUntil=0;
                session.state.stopDash();
                session.dashVelocity=Vec3.ZERO;
            }
            player.setDeltaMovement(safe);
            if (dashing || pursuing) player.hurtMarked = true;
            if (flying) player.fallDistance = 0;
            // Local prediction owns ordinary steering between bounded corrections.
            if (dashing || pursuing || blocked || wasFlying != flying || now % 4 == 0)
                player.connection.send(new ClientboundSetEntityMotionPacket(player));
            if (pursuing && safe.lengthSqr() > 0.04 && now % 4 == 0)
                com.onepunchcrafts.network.packet.GarouVfxPacket.broadcast(player.serverLevel(),
                        new com.onepunchcrafts.network.packet.GarouVfxPacket(player.getId(), player.position().add(0, 0.8, 0),
                                safe.normalize().scale(-1), (float) safe.length(),
                                com.onepunchcrafts.network.packet.GarouVfxPacket.MARTIAL_APPROACH, 4));
            if ((dashing || pursuing) && now % 2 == 0)
                player.serverLevel().sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.8,
                        player.getZ(), 2, 0.15, 0.25, 0.15, 0.005);
        }

        if (wasFlying != flying || wasGuarding != session.state.guardHeld() || now % 4 == 0 || session.lastTargetId != (target == null ? -1 : target.getId())) sendStatus(player, session, now);
    }

    /** One authored blow at a time: repeated input never builds a delayed attack queue. */
    public static boolean basicAttack(ServerPlayer player, LivingEntity target, int held) {
        if ((!eligible(player) && !heldCombat(player)) || !validTarget(player, target) || GodSlayerHold.isHeld(player)
                || GravityWells.crushed(player)) return true;
        Session session = SESSIONS.computeIfAbsent(player.getUUID(), ignored -> new Session());
        long now = player.serverLevel().getGameTime();
        if (session.pendingStrike != null || now < session.recoveryUntil) return true;
        int hit = session.string.peek(now);
        var finisher = com.onepunchcrafts.runtime.combat.MartialString.Finisher.held(
                (held & BACK) != 0, (held & JUMP) != 0);
        boolean finish = com.onepunchcrafts.runtime.combat.MartialString.isFinisher(hit);
        var timing = com.onepunchcrafts.runtime.combat.GarouStrikeTiming.of(finish, finisher);
        session.pendingStrike = !finish ? GarouContent.JAB_STRIKE : switch (finisher) {
            case CROSS -> GarouContent.CROSS_STRIKE;
            case SIDE_KICK -> GarouContent.SIDE_KICK_STRIKE;
            case UPPERCUT -> GarouContent.UPPERCUT_STRIKE;
        };
        session.pendingTarget = target.getUUID();
        session.pursuitUntil = 0;
        session.basicStartedAt = now;
        session.contactAt = now + timing.contactTick();
        // Partial transformation shortens jab recovery; contact beats still remain readable.
        session.recoveryUntil = Math.max(session.contactAt + 1, now +
                (GarouMonsterization.stage(player) > 0 || cosmic(player) ? 3 : 5));
        boolean splitGuard = !finish && session.state.guardHeld() && GarouMonsterization.stage(player) == 4 && !cosmic(player);
        session.heavyAt = Long.MAX_VALUE;
        if (session.state.guardHeld()) {
            if (splitGuard) session.state.consumeParry();
            else {
                session.guardNeedsRelease = true;
                session.state.setGuard(false, now);
                sendStatus(player, session, player.serverLevel().getGameTime());
            }
        }
        session.splitGuardAttack = splitGuard;
        // Publish the accepted strike to native first/third-person swing consumers as well.
        if (!splitGuard) player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        if (splitGuard) {
            GarouAnimation.stop(player);
            GarouMonsterization.guardedJab(player, session.contactAt);
        } else GarouAnimation.play(player, timing.animation(), timing.durationTicks());
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 0.28f, finish ? 0.9f : 1.35f);
        return true;
    }

    public static boolean lowerHandStrike(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session != null && session.splitGuardAttack && session.contactAt == player.serverLevel().getGameTime();
    }

    private static void resolveBasic(ServerPlayer player, Session session, long now) {
        if (session.pendingStrike == null || now < session.contactAt) return;
        var strike = session.pendingStrike;
        var id = session.pendingTarget;
        session.pendingStrike = null;
        session.pendingTarget = null;
        Entity entity = player.serverLevel().getEntity(id);
        if (!(entity instanceof LivingEntity target) || !validTarget(player, target)) return;
        Vec3 delta = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
        boolean heldTarget=player.getVehicle()==target && target instanceof com.onepunchcrafts.common.entity.BorosEntity boros && boros.holding(player);
        // Vehicle travel can precede rider repositioning in this tick; the hold already guarantees contact.
        if (!heldTarget && (delta.lengthSqr() > 25 || delta.normalize().dot(player.getLookAngle()) < 0.35
                || !visibleLoaded(player, target))) return;
        new MinecraftExecutionSink(player).strike(strike, target.getStringUUID());
        session.string.punch(session.basicStartedAt);
    }

    /** Mobility/defense cancels remaining martial beats, including a not-yet-delivered wind-up. */
    private static void cancelMartialRecovery(ServerPlayer player, long now) {
        var book = HelpUtility.getSkillData(player).getPowerState().abilities();
        boolean stopped = false;
        for (var running : book.running()) {
            String id = running.timeline().id().toString();
            if ((id.equals("onepunchcrafts:timeline/garou_water_stream_combo")
                    || id.equals("onepunchcrafts:timeline/garou_wind_slash")
                    || id.equals("onepunchcrafts:timeline/garou_whirlwind")) && now >= running.startedAt())
                stopped |= book.cancel(running.timeline().id());
        }
        if (stopped) GarouAnimation.stop(player);
    }

    private static void cancelBasic(ServerPlayer player, Session session) {
        if (session.pendingStrike == null) return;
        session.pendingStrike = null;
        session.pendingTarget = null;
        session.recoveryUntil = 0;
        if (session.splitGuardAttack) GarouMonsterization.cancelGuardedJab(player);
        session.splitGuardAttack = false;
        GarouAnimation.stop(player);
    }

    /** Contact creates an optional continuation; it never selects a target or starts pursuit by itself. */
    public static void landed(ServerPlayer player, LivingEntity target, com.onepunchcrafts.api.Id strike) {
        if (!eligible(player) || !target.isAlive() || HelpUtility.isSaitamaServerSide(target)) return;
        if (!strike.equals(GarouContent.CROSS_STRIKE) && !strike.equals(GarouContent.UPPERCUT_STRIKE)
                && !strike.equals(GarouContent.SIDE_KICK_STRIKE)) return;
        Session session = SESSIONS.computeIfAbsent(player.getUUID(), ignored -> new Session());
        session.exchangeTarget = target.getUUID();
        session.exchangeUntil = player.serverLevel().getGameTime() + 30;
        session.exchangeAirborne = strike.equals(GarouContent.UPPERCUT_STRIKE);
        if (session.counterHitAt != player.serverLevel().getGameTime())
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "combat.garou.follow_up", target.getDisplayName()), true);
    }

    /** Reject an unloaded segment and sweep the entire player box, including thin obstacles. */
    public static Vec3 clipMotion(ServerPlayer player, Vec3 requested) {
        GarouPhysicality.breach(player, requested);
        return GarouFlightCollision.clip(player, requested, false);
    }

    private static UUID acquire(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        LivingEntity best = null;
        double score = Double.MAX_VALUE;
        for (LivingEntity candidate : player.serverLevel().getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(TARGET_RANGE), e -> validTarget(player, e))) {
            Vec3 to = candidate.getBoundingBox().getCenter().subtract(eye);
            double distance = to.length();
            if (distance < 0.01 || distance > TARGET_RANGE) continue;
            double facing = to.normalize().dot(player.getLookAngle());
            if (facing < 0.97 || !visibleLoaded(player, candidate)) continue;
            double next = (1 - facing) * 500 + distance * 0.05;
            if (next < score) { score = next; best = candidate; }
        }
        return best == null ? null : best.getUUID();
    }

    private static boolean validTarget(ServerPlayer player, LivingEntity target) {
        return target != player && target.isAlive() && !target.isSpectator() && !player.isAlliedTo(target)
                && (!(target instanceof Player other) || !other.isCreative() && player.canHarmPlayer(other));
    }

    private static LivingEntity target(ServerPlayer player, Session session) {
        if (session.target == null) return null;
        Entity entity = player.serverLevel().getEntity(session.target);
        if (!(entity instanceof LivingEntity target) || !validTarget(player, target)
                || player.distanceToSqr(target) > TARGET_RANGE * TARGET_RANGE || !visibleLoaded(player, target)) return null;
        return target;
    }

    static boolean loadedArea(net.minecraft.server.level.ServerLevel level, BlockPos first, BlockPos second) {
        for (int x = Math.min(first.getX(), second.getX()) >> 4; x <= (Math.max(first.getX(), second.getX()) >> 4); x++) {
            for (int z = Math.min(first.getZ(), second.getZ()) >> 4; z <= (Math.max(first.getZ(), second.getZ()) >> 4); z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null) return false;
            }
        }
        return true;
    }

    private static boolean visibleLoaded(ServerPlayer player, LivingEntity target) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = target.getEyePosition();
        return loadedArea(player.serverLevel(),
                BlockPos.containing(Math.min(eye.x, end.x), Math.min(eye.y, end.y), Math.min(eye.z, end.z)),
                BlockPos.containing(Math.max(eye.x, end.x), Math.max(eye.y, end.y), Math.max(eye.z, end.z)))
                && player.hasLineOfSight(target);
    }

    /** Explicitly selected targets assist casts only within the technique's own reach. */
    public static java.util.Optional<LivingEntity> assistedTarget(ServerPlayer player, double reach) {
        Session session = SESSIONS.get(player.getUUID());
        LivingEntity selected = session == null || !eligible(player) ? null : target(player, session);
        return selected != null && player.distanceToSqr(selected) <= reach * reach
                ? java.util.Optional.of(selected) : java.util.Optional.empty();
    }

    /**
     * The directions the player holds right now (GarouCombatInputPacket flags), or 0 without a recent
     * report: the client sends them whenever they change, and at least every half second.
     */
    public static int heldFlags(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || player.serverLevel().getGameTime() - session.lastInput > 20) return 0;
        return session.flags;
    }

    /** A successful defense exposes this opponent's guard to one basic follow-up, not every ability. */
    public static void adaptationCounter(ServerPlayer player, LivingEntity target) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || !eligible(player) || HelpUtility.isSaitamaServerSide(target)) return;
        long now = player.serverLevel().getGameTime();
        if (session.adaptation.consumeCounter(target.getUUID(), now)) {
            pierce(target, now + 1);
            session.counterHitAt = now;
        }
    }

    public static void counterContact(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session != null && session.counterHitAt == player.serverLevel().getGameTime())
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("combat.garou.counter_hit"), true);
    }

    /** An authoritative correction ends traversal rather than replaying its remaining motion. */
    public static void positionCorrected(ServerPlayer player) {
        Session session=SESSIONS.get(player.getUUID());
        if(session==null)return;
        session.state.stopDash();
        session.dashVelocity=Vec3.ZERO;
        session.pursuitUntil=0;
        session.liftUntil=0;
    }

    public static void afterAttack(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session != null) session.heavyAt=Long.MAX_VALUE;
        if (session != null) cancelBasic(player, session);
        if (session != null && session.state.guardHeld()) {
            session.guardNeedsRelease = true;
            session.state.setGuard(false, player.serverLevel().getGameTime());
            sendStatus(player, session, player.serverLevel().getGameTime());
        }
    }

    private static boolean cosmic(ServerPlayer player) {
        return HelpUtility.getSkillData(player).getPowerState().tags().contains(GarouContent.TAG_COSMIC);
    }

    private static float axis(int flags, int positive, int negative) {
        return ((flags & positive) != 0 ? 1 : 0) - ((flags & negative) != 0 ? 1 : 0);
    }

    private static void updateFlight(ServerPlayer player, Session session, boolean enabled) {
        if (enabled) {
            if (!session.flightActive) {
                session.previousNoGravity = player.getPersistentData().contains(FLIGHT_GRAVITY)
                        ? player.getPersistentData().getBoolean(FLIGHT_GRAVITY) : player.isNoGravity();
                player.getPersistentData().putBoolean(FLIGHT_GRAVITY, session.previousNoGravity);
            }
            session.flightActive = true;
            player.setNoGravity(true);
            player.fallDistance = 0;
        } else if (session.flightActive || player.getPersistentData().contains(FLIGHT_GRAVITY)) {
            player.setNoGravity(session.flightActive ? session.previousNoGravity
                    : player.getPersistentData().getBoolean(FLIGHT_GRAVITY));
            player.getPersistentData().remove(FLIGHT_GRAVITY);
            session.flightActive = false;
        }
    }

    public static boolean guarding(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session != null && eligible(player) && session.state.guardHeld();
    }

    /** Only this server-owned flight exempts Garou from vanilla's hovering kick. */
    public static boolean controlsFlight(ServerPlayer player) {
        Session session=SESSIONS.get(player.getUUID());
        return session!=null && session.flightActive && eligible(player) && !GodSlayerHold.isHeld(player);
    }

    private static void sendStatus(ServerPlayer player, Session session, long now) {
        if (session.sentGuardPose != session.state.guardHeld()) {
            session.sentGuardPose = session.state.guardHeld();
            GarouMonsterization.refreshCombatPose(player);
        }
        LivingEntity target = target(player, session);
        session.lastTargetId = target == null ? -1 : target.getId();
        NetworkRegister.sendToPlayer(player, new GarouCombatStatusPacket(session.lastTargetId, session.state.guardHeld(),
                session.state.canParry(now) ? (int) (session.state.parryStartedAt() + GarouCombatState.PERFECT_PARRY_TICKS - now) : 0,
                session.flightActive, session.state.dashing(now) || now < session.pursuitUntil, GodSlayerHold.isHeld(player),
                session.flightActive ? session.previousNoGravity : player.isNoGravity(),
                !cosmic(player) && !GarouMonsterization.winged(player) && session.flightActive
                        ? (int) Math.max(0, session.liftUntil - now) : 0));
    }

    @SubscribeEvent
    public static void attack(net.minecraftforge.event.entity.player.AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && eligible(player)
                && !GarouContent.FLOWING_WATER.equals(HelpUtility.getSkillData(player).getPowerState().abilities().selectedTechnique()))
            afterAttack(player);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void defend(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !eligible(player)) return;
        Session session = SESSIONS.computeIfAbsent(player.getUUID(), ignored -> new Session());
        long tick = player.serverLevel().getGameTime();
        // a piercing Cross Fang cuts through this guard
        Long pierced = PIERCED.get(player.getUUID());
        if (pierced != null) {
            if (pierced >= tick) return;
            PIERCED.remove(player.getUUID());
        }
        if (session.crossFangFlowUntil >= tick && deflectCrossFang(event, player, session, tick)) return;
        var source = event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypeTags.BYPASSES_EFFECTS)
                || source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_PROJECTILE)) return;
        if (!(source.getDirectEntity() instanceof LivingEntity attacker) || source.getEntity() != attacker
                || attacker == player || HelpUtility.isSaitamaServerSide(attacker)) return;
        Vec3 to = attacker.getBoundingBox().getCenter().subtract(player.getEyePosition()).multiply(1, 0, 1);
        if (to.lengthSqr() > 64 || to.lengthSqr() < 1e-6) return;
        Vec3 facing = player.getLookAngle().multiply(1, 0, 1).normalize();
        if (facing.dot(to.normalize()) < 0.25) return;
        long now = player.serverLevel().getGameTime();
        var strike = MinecraftDamageAdapter.activeStrike(attacker, player);
        boolean readable = strike == null || strike.tier() == com.onepunchcrafts.api.combat.DamageTier.ENHANCED
                || strike.tier() == com.onepunchcrafts.api.combat.DamageTier.MUNDANE;
        if (!(event.getAmount() > 0) || !Float.isFinite(event.getAmount())) return;
        boolean withinPower = event.getAmount() <= player.getMaxHealth() * (cosmic(player) ? 3 : 0.75);
        String pattern = strike == null ? source.typeHolder().unwrapKey().map(key -> key.location().toString())
                .orElse(source.getMsgId()) : strike.strikeId().toString();
        int before = session.adaptation.progress(attacker.getUUID(), pattern, now);
        // Reading is technique, not strength: Garou learns any readable blow, even one he could never withstand.
        boolean learned = readable && session.adaptation.observe(attacker.getUUID(), pattern, now);
        int progress = session.adaptation.progress(attacker.getUUID(), pattern, now);
        if (progress > before) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    progress == 3 ? "combat.garou.learned" : "combat.garou.reading", attacker.getDisplayName(), progress), true);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.PLAYERS, 0.2f, 0.7f + progress * 0.25f);
        }
        if (!session.state.guardHeld()) return;
        boolean timed = session.state.canParry(now, learned ? 3 : 0);
        boolean perfect = timed && withinPower;
        if (timed && !withinPower && readable) {
            redirect(event, player, session, attacker, now, learned);
            return;
        }
        if (perfect) {
            session.adaptation.openCounter(attacker.getUUID(), now);
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(learned
                    ? "technique.garou.adaptation.counter" : "combat.garou.parried"), true);
        }
        if (perfect) {
            GarouMonsterization.pressure(player, attacker, event.getAmount());
            GarouMonsterization.response(player, attacker);
            event.setAmount(0);
            event.setCanceled(true);
            if (GarouContent.FLOWING_WATER.equals(HelpUtility.getSkillData(player).getPowerState().abilities().selectedTechnique())) {
                GarouAnimation.play(player, "garou_flowing_water", 12);
                com.onepunchcrafts.network.packet.GarouVfxPacket.broadcast(player.serverLevel(),
                        new com.onepunchcrafts.network.packet.GarouVfxPacket(player.getId(), player.getEyePosition(),
                                player.getLookAngle(), 1, com.onepunchcrafts.network.packet.GarouVfxPacket.MARTIAL_FLOW, 12));
            }
            session.state.consumeParry();
            session.parriedUntil = now + 2;
            attacker.knockback(0.5, attacker.getX() - player.getX(), attacker.getZ() - player.getZ());
            player.serverLevel().sendParticles(ParticleTypes.CRIT, player.getX(), player.getEyeY(), player.getZ(), 8, 0.3, 0.3, 0.3, 0.08);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.3f, 1.8f);
        } else {
            event.setAmount(event.getAmount() * (cosmic(player) ? 0.35f : 0.6f));
            if (now - session.guardSoundAt >= 6) {
                session.guardSoundAt = now;
                player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_NODAMAGE,
                        SoundSource.PLAYERS, 0.45f, 0.85f);
            }
            // Carapace can answer one absorbed frontal blow per guard press, never an unlimited parry.
            if (!cosmic(player) && GarouMonsterization.stage(player) >= 2 && withinPower
                    && session.braceGuardAt != session.state.guardStartedAt()) {
                session.braceGuardAt = session.state.guardStartedAt();
                session.adaptation.openCounter(attacker.getUUID(), now);
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("combat.garou.braced"), true);
            }
        }
    }

    /**
     * A blow too strong to stop, parried on time: Flowing Water turns it aside. Part of it still lands
     * (GarouCombatState.redirectedDamage) and Garou slides back with it; once the pattern is read, it also opens
     * the counter. Weathering a blow beyond his strength drives his monsterization twice as hard.
     */
    private static void redirect(LivingHurtEvent event, ServerPlayer player, Session session, LivingEntity attacker,
                                 long now, boolean learned) {
        float amount = event.getAmount();
        event.setAmount((float) GarouCombatState.redirectedDamage(amount, player.getMaxHealth()));
        session.state.consumeParry();
        GarouMonsterization.pressure(player, attacker, amount);
        GarouMonsterization.response(player, attacker, 6);
        if (learned) session.adaptation.openCounter(attacker.getUUID(), now);
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable(learned
                ? "technique.garou.adaptation.counter" : "combat.garou.redirected"), true);
        // Vanilla knockback pushes away from the passed vector: from Garou toward the attacker.
        player.knockback(1.2, attacker.getX() - player.getX(), attacker.getZ() - player.getZ());
        player.hurtMarked = true;
        GarouAnimation.play(player, "garou_flowing_water", 12);
        com.onepunchcrafts.network.packet.GarouVfxPacket.broadcast(player.serverLevel(),
                new com.onepunchcrafts.network.packet.GarouVfxPacket(player.getId(), player.getEyePosition(),
                        player.getLookAngle(), 1, com.onepunchcrafts.network.packet.GarouVfxPacket.MARTIAL_FLOW, 12));
        player.serverLevel().sendParticles(ParticleTypes.SWEEP_ATTACK, player.getX(), player.getEyeY() - 0.3, player.getZ(),
                2, 0.3, 0.2, 0.3, 0);
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.6f, 0.7f);
    }

    @SubscribeEvent
    public static void knockback(LivingKnockBackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Session session = SESSIONS.get(player.getUUID());
            if (session != null && player.serverLevel().getGameTime() < session.parriedUntil) event.setCanceled(true);
        }
    }

    public static void clear(ServerPlayer player) {
        PIERCED.remove(player.getUUID());
        Session session = SESSIONS.remove(player.getUUID());
        if (session == null && player.getPersistentData().contains(FLIGHT_GRAVITY)) {
            player.setNoGravity(player.getPersistentData().getBoolean(FLIGHT_GRAVITY));
            player.getPersistentData().remove(FLIGHT_GRAVITY);
        }
        if (session != null) {
            updateFlight(player, session, false);
            NetworkRegister.sendToPlayer(player, new GarouCombatStatusPacket(-1, false, 0, false, false,false,player.isNoGravity()));
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }
    @SubscribeEvent public static void died(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }
    @SubscribeEvent public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) clear(player);
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) clear(player);
        SESSIONS.clear();
        PIERCED.clear();
    }
}
