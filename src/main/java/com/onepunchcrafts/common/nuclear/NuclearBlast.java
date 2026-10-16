package com.onepunchcrafts.common.nuclear;

import com.onepunchcrafts.ServerConfig;
import com.onepunchcrafts.common.RegisterEffects;
import com.onepunchcrafts.common.effect.RadiationEffect;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.NuclearBlastPacket;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.UUID;
import java.util.function.ObjDoubleConsumer;

/**
 * The Nuclear Fission Fist going off: everything inside the fireball takes the full strike, the
 * shock wave carries a fading share of it further out and throws creatures away from ground zero,
 * whoever lives through it carries radiation sickness away, and whoever looks at the flash is
 * blinded by it, except Saitama and the one who threw the punch. The crater and the picture are
 * scaled by {@link ServerConfig#NUCLEAR_CRATER_RADIUS}.
 */
public final class NuclearBlast {
    /** How far the flash still blinds: past this, it is a light on the horizon. */
    public static final double BLIND_RANGE = 280;
    /** How far away the flash and the cloud are still sent to players. */
    public static final double VISIBLE_RANGE = 4096;
    /** The blast's scale when the crater is turned off: the creatures and the picture keep their default size. */
    static final int DEFAULT_SCALE = 80;
    /** The longest whiteout, for someone staring straight into a close flash. */
    public static final int MAX_BLIND_TICKS = 160;

    /** Blasts charged and not gone off yet, per caster: every punch sets off its own. */
    private static final Map<UUID, Integer> ARMED = new HashMap<>();

    private NuclearBlast() {}

    /** A punch has charged a blast; the next {@link #disarm} lets it go off. There is no cooldown. */
    public static void arm(ServerPlayer caster) {
        ARMED.merge(caster.getUUID(), 1, Integer::sum);
    }

    /** Whether a charged blast is waiting to go off; one fewer is afterwards. */
    public static boolean disarm(ServerPlayer caster) {
        Integer armed = ARMED.get(caster.getUUID());
        if (armed == null) return false;
        if (armed <= 1) ARMED.remove(caster.getUUID());
        else ARMED.put(caster.getUUID(), armed - 1);
        return true;
    }

    /** The blast's scale in blocks: the crater radius, or the default when the crater is off. */
    public static int scale() {
        int radius = ServerConfig.NUCLEAR_CRATER_RADIUS.get();
        return radius > 0 ? radius : DEFAULT_SCALE;
    }

    /**
     * The size the blast is drawn at: larger than the crater, as the fireball and the cloud are in a
     * real one, so that it towers over the land and is seen from far away.
     */
    public static int visualScale(int scale) { return Math.round(scale * 1.5f); }

    public static double fireballRadius(int scale) { return scale * 0.45; }

    public static double shockRadius(int scale) { return scale * 2.0; }

    /** The share of the strike a creature takes at `distance` blocks: all of it in the fireball, fading to none at the shock front. */
    public static double falloff(double distance, int scale) {
        double fireball = fireballRadius(scale);
        double shock = shockRadius(scale);
        if (distance <= fireball) return 1;
        if (distance >= shock) return 0;
        double t = 1 - (distance - fireball) / (shock - fireball);
        return t * t * t;
    }

    /**
     * Ticks of whiteout for someone `distance` blocks away, looking `facing` (the cosine between their
     * look and the direction of the blast), with the fireball hidden behind terrain or not.
     */
    public static int blindTicks(double distance, double facing, boolean occluded, int scale) {
        if (distance >= BLIND_RANGE) return 0;
        // looking at it blinds; the glare inside the shock radius blinds a little whichever way you look
        double look = Math.max(0, Math.min(1, (facing - 0.05) / 0.85));
        double strength = Math.pow(look, 1.5) + (distance < shockRadius(scale) ? 0.25 : 0);
        if (occluded) strength *= 0.15;
        // whole up close, fading out towards the edge of the range
        double edge = Math.max(0, Math.min(1, (distance - BLIND_RANGE * 0.5) / (BLIND_RANGE * 0.5)));
        strength = Math.min(1, strength) * (1 - edge * edge * (3 - 2 * edge));
        int ticks = (int) Math.round(MAX_BLIND_TICKS * strength);
        return ticks < 6 ? 0 : ticks;
    }

    /**
     * Sets the blast off at `centre`. `strike` applies the punch to a creature with the given share
     * of its damage, through the mod's damage rules.
     */
    public static void detonate(ServerPlayer caster, Vec3 centre, ObjDoubleConsumer<LivingEntity> strike) {
        ServerLevel level = caster.serverLevel();
        int scale = scale();
        double shock = shockRadius(scale);

        AABB bounds = new AABB(centre, centre).inflate(shock * 1.25);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, bounds, e -> e != caster && e.isAlive())) {
            Vec3 middle = target.getBoundingBox().getCenter();
            double distance = middle.distanceTo(centre);
            double share = falloff(distance, scale);
            if (share > 0) {
                strike.accept(target, share);
                Vec3 away = middle.subtract(centre);
                away = away.lengthSqr() < 1.0e-4 ? new Vec3(0, 1, 0) : away.normalize();
                double push = 0.6 + 4.0 * share;
                target.setDeltaMovement(target.getDeltaMovement().add(away.x * push, 0.35 + 0.9 * share, away.z * push));
                target.hasImpulse = true;
                target.hurtMarked = true;
            }
            if (!target.isAlive() || distance >= shock
                    || target instanceof Player player && HelpUtility.isSaitamaServerSide(player)) continue;
            target.addEffect(new MobEffectInstance(RegisterEffects.RADIATION.get(), RadiationEffect.DURATION, 0, false, true, true));
            if (!(target instanceof Player) && distance < shock) target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120));
        }

        if (ServerConfig.NUCLEAR_CRATER_RADIUS.get() > 0 && level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))
            NuclearCarver.start(level, BlockPos.containing(centre), ServerConfig.NUCLEAR_CRATER_RADIUS.get());

        long blastId = NuclearAftermath.nextId();
        Set<UUID> viewers = new HashSet<>();
        int craterRadius = level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                ? ServerConfig.NUCLEAR_CRATER_RADIUS.get() : 0;
        for (ServerPlayer player : level.players()) {
            double distance = player.getEyePosition().distanceTo(centre);
            if (distance > VISIBLE_RANGE) continue;
            viewers.add(player.getUUID());
            int blind = 0;
            if (player != caster && !HelpUtility.isSaitamaServerSide(player)) {
                Vec3 toBlast = centre.subtract(player.getEyePosition());
                double facing = toBlast.lengthSqr() < 1.0e-4 ? 1 : player.getLookAngle().dot(toBlast.normalize());
                blind = blindTicks(distance, facing, occluded(level, player, centre, scale), scale);
            }
            NetworkRegister.sendToPlayer(player, new NuclearBlastPacket(caster.getId(), centre, visualScale(scale),
                    craterRadius, blind, level.getGameTime(), blastId));
        }
        NuclearAftermath.start(caster, centre, visualScale(scale), craterRadius, viewers, blastId);
    }

    /** Whether terrain hides the fireball (its upper half, which rises fast) from the player. */
    private static boolean occluded(ServerLevel level, ServerPlayer player, Vec3 centre, int scale) {
        Vec3 eye = player.getEyePosition();
        Vec3 target = centre.add(0, fireballRadius(scale) * 0.5, 0);
        if (eye.distanceTo(target) > BLIND_RANGE) return false;
        var hit = LoadedRay.clip(level, new ClipContext(eye, target, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getLocation().distanceTo(target) > fireballRadius(scale) * 0.5;
    }
}
