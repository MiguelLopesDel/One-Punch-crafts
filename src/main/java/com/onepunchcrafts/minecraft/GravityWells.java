package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.network.packet.GarouVfxPacket;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Gravity Knuckle, the gravity Garou copied from Blast: the punch crushes whoever it lands on, and
 * where it lands a singularity opens that draws in and consumes the matter around it, then collapses.
 * <ul>
 * <li><b>Crushed</b> (the one struck): pinned to the ground under many times his weight for two
 * seconds: no jump, no flight (Garou's own flight and dash, an elytra), slowed to a crawl.</li>
 * <li><b>Singularity</b> (three seconds where the punch landed): pulls every creature within 14 blocks,
 * harder the nearer, holds and crushes those in its core every half second, brings fliers down, and
 * consumes projectiles, dropped items and falling blocks that reach it.</li>
 * <li><b>Collapse</b>: it implodes, striking everyone near and throwing them off.</li>
 * </ul>
 * Saitama is neither moved nor crushed; the caster is never pulled by his own well.
 */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GravityWells {
    public static final double RADIUS = 14;
    public static final double CORE = 2.5;
    public static final double CONSUME = 2.0;
    public static final double COLLAPSE_RADIUS = 5;
    public static final int LIFE_TICKS = GarouContent.GRAVITY_WELL_LIFE;
    public static final int CRUSH_TICKS = 40;
    private static final int MAX_WELLS = 16;

    private static final class Well {
        final ServerLevel level;
        final UUID caster;
        final Vec3 centre;
        final long start;
        final double radius;
        final int life;
        /** A contained well (Nuclear Fission Gravity Knuckle) swallows the fission bursts fed to it. */
        final boolean contained;
        int swallowed;

        Well(ServerLevel level, UUID caster, Vec3 centre, long start, double radius, int life, boolean contained) {
            this.level = level;
            this.caster = caster;
            this.centre = centre;
            this.start = start;
            this.radius = radius;
            this.life = life;
            this.contained = contained;
        }

        double core() { return CORE * radius / RADIUS; }
    }

    /** What a released contained well held: where it was, and how many fission bursts it swallowed. */
    public record Released(Vec3 centre, int swallowed) {}
    /** The punch's singularity reaches no farther than the one it lands on: about arm's length. */
    public static final double MELEE_REACH = 5;
    /** The barrage's small singularities: smaller, shorter, opened at most this far ahead. */
    public static final double BARRAGE_RADIUS = 9, BARRAGE_REACH = 9;
    public static final int BARRAGE_LIFE = GarouContent.GRAVITY_BARRAGE_WELL_LIFE;

    private static final List<Well> WELLS = new ArrayList<>();
    private static final Map<LivingEntity, Long> CRUSHED = new WeakHashMap<>();

    private GravityWells() {}

    public static boolean crushed(LivingEntity entity) {
        Long until = CRUSHED.get(entity);
        return until != null && entity.level().getGameTime() <= until;
    }

    /** The one the punch landed on: pinned under his own weight many times over. */
    public static void crush(ServerPlayer caster, LivingEntity target) {
        if (!immovable(target)) CRUSHED.put(target, caster.serverLevel().getGameTime() + CRUSH_TICKS);
    }

    /** Opens a singularity where the punch landed. */
    public static void open(ServerPlayer caster, Vec3 centre) {
        open(caster, centre, RADIUS, LIFE_TICKS);
    }

    public static void open(ServerPlayer caster, Vec3 centre, double radius, int life) {
        open(caster, centre, radius, life, false);
    }

    /**
     * Opens the well a Nuclear Fission Gravity Knuckle feeds: it swallows the fission bursts thrown
     * into it ({@link #feed}) and, released ({@link #release}), lets them all go at once. Left alone
     * (the barrage cut short) it collapses as any other.
     */
    public static void openContained(ServerPlayer caster, Vec3 centre, double radius, int life) {
        WELLS.removeIf(w -> w.contained && w.caster.equals(caster.getUUID()));
        open(caster, centre, radius, life, true);
    }

    private static void open(ServerPlayer caster, Vec3 centre, double radius, int life, boolean contained) {
        if (WELLS.size() >= MAX_WELLS) WELLS.remove(0);
        ServerLevel level = caster.serverLevel();
        WELLS.add(new Well(level, caster.getUUID(), centre, level.getGameTime(), radius, life, contained));
        GarouVfxPacket.broadcast(level, new GarouVfxPacket(caster.getId(), centre, caster.getLookAngle(),
                (float) radius, GarouVfxPacket.GRAVITY_WELL, life));
        level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 1.4f, 0.5f);
        level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.2f, 0.4f);
    }

    /** A fission burst falls into the caster's contained well; returns where it is and how wide its core. */
    public static java.util.Optional<Vec3> feed(ServerPlayer caster) {
        for (Well well : WELLS)
            if (well.contained && well.caster.equals(caster.getUUID())) {
                well.swallowed++;
                return java.util.Optional.of(well.centre);
            }
        return java.util.Optional.empty();
    }

    /** Core radius of the caster's contained well (where the swallowed bursts strike). */
    public static double containedCore(ServerPlayer caster) {
        for (Well well : WELLS) if (well.contained && well.caster.equals(caster.getUUID())) return well.core();
        return CORE;
    }

    /** Pulls the caster's contained well harder for an instant (the gravity hand's blows). */
    public static void yank(ServerPlayer caster) {
        for (Well well : WELLS)
            if (well.contained && well.caster.equals(caster.getUUID()))
                for (LivingEntity living : well.level.getEntitiesOfClass(LivingEntity.class,
                        new AABB(well.centre, well.centre).inflate(well.radius), e -> e.isAlive() && e != caster)) {
                    if (immovable(living)) continue;
                    Vec3 to = well.centre.subtract(living.getBoundingBox().getCenter());
                    if (to.lengthSqr() < 1e-4) continue;
                    living.setDeltaMovement(living.getDeltaMovement().add(to.normalize().scale(1.2)).add(0, 0.1, 0));
                    living.hurtMarked = true;
                }
    }

    /** Ends the caster's contained well without its collapse, giving what it held. */
    public static java.util.Optional<Released> release(ServerPlayer caster) {
        Iterator<Well> iterator = WELLS.iterator();
        while (iterator.hasNext()) {
            Well well = iterator.next();
            if (!well.contained || !well.caster.equals(caster.getUUID())) continue;
            iterator.remove();
            GarouVfxPacket.broadcast(well.level, new GarouVfxPacket(caster.getId(), well.centre, caster.getLookAngle(),
                    (float) (COLLAPSE_RADIUS * well.radius / RADIUS), GarouVfxPacket.GRAVITY_COLLAPSE, 12));
            return java.util.Optional.of(new Released(well.centre, well.swallowed));
        }
        return java.util.Optional.empty();
    }

    private static boolean immovable(Entity entity) {
        return HelpUtility.isSaitamaServerSide(entity)
                || entity instanceof Player player && (player.isCreative() || player.isSpectator());
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        crushTick();
        if (WELLS.isEmpty()) return;
        Iterator<Well> iterator = WELLS.iterator();
        List<Runnable> afterwards = new ArrayList<>();
        while (iterator.hasNext()) {
            Well well = iterator.next();
            long age = well.level.getGameTime() - well.start;
            ServerPlayer caster = well.level.getServer().getPlayerList().getPlayer(well.caster);
            if (age >= well.life || caster == null || caster.level() != well.level) {
                iterator.remove();
                if (caster != null && caster.level() == well.level) afterwards.add(() -> collapse(well, caster));
                continue;
            }
            pull(well, caster, age, afterwards);
        }
        // strikes run after the walk: a blow can kill, and dying can touch the wells
        afterwards.forEach(Runnable::run);
    }

    private static void pull(Well well, ServerPlayer caster, long age, List<Runnable> afterwards) {
        if (!well.level.isLoaded(net.minecraft.core.BlockPos.containing(well.centre))) return;
        AABB bounds = new AABB(well.centre, well.centre).inflate(well.radius);
        boolean crushTick = age % GarouContent.GRAVITY_CRUSH_INTERVAL == 0;
        for (Entity entity : well.level.getEntities((Entity) null, bounds, e -> e.isAlive() && e != caster)) {
            Vec3 to = well.centre.subtract(entity.getBoundingBox().getCenter());
            double distance = to.length();
            if (distance > well.radius) continue;
            Vec3 direction = distance < 1e-4 ? Vec3.ZERO : to.scale(1 / distance);
            if (entity instanceof Projectile || entity instanceof ItemEntity || entity instanceof FallingBlockEntity
                    || entity instanceof ExperienceOrb) {
                // matter falls in and is gone
                if (distance < CONSUME) entity.discard();
                else entity.setDeltaMovement(entity.getDeltaMovement().scale(0.6).add(direction.scale(0.9)));
                entity.hasImpulse = true;
                continue;
            }
            if (!(entity instanceof LivingEntity living) || immovable(living)) continue;
            double near = 1 - distance / well.radius;
            Vec3 motion = living.getDeltaMovement();
            if (distance < well.core()) {
                // held in the core: barely moving, drawn to the very centre
                motion = motion.scale(0.2).add(direction.scale(Math.min(0.25, distance * 0.2)));
                if (crushTick) afterwards.add(() -> new MinecraftExecutionSink(caster)
                        .strike(GarouContent.GRAVITY_CRUSH_STRIKE, living.getStringUUID()));
            } else {
                // strong enough to beat ground friction and a mob walking away: from 0.3 a tick at the
                // edge to 1.4 near the core, with a little lift so the ground does not eat it
                motion = motion.scale(0.5).add(direction.scale(0.3 + 1.1 * near));
                if (living.onGround()) motion = motion.add(0, 0.12, 0);
                double speed = motion.length();
                if (speed > 3) motion = motion.scale(3 / speed);
            }
            living.setDeltaMovement(motion);
            if (living instanceof Player player && player.isFallFlying()) player.stopFallFlying();
            living.fallDistance = 0;
            living.hasImpulse = true;
            living.hurtMarked = true;
        }
    }

    private static void collapse(Well well, ServerPlayer caster) {
        double collapse = COLLAPSE_RADIUS * well.radius / RADIUS;
        GarouVfxPacket.broadcast(well.level, new GarouVfxPacket(caster.getId(), well.centre, caster.getLookAngle(),
                (float) collapse, GarouVfxPacket.GRAVITY_COLLAPSE, 12));
        well.level.playSound(null, well.centre.x, well.centre.y, well.centre.z, SoundEvents.GENERIC_EXPLODE,
                SoundSource.PLAYERS, 1.3f, 0.55f);
        AABB bounds = new AABB(well.centre, well.centre).inflate(collapse);
        for (LivingEntity living : well.level.getEntitiesOfClass(LivingEntity.class, bounds,
                e -> e.isAlive() && e != caster && e.distanceToSqr(well.centre) <= collapse * collapse)) {
            new MinecraftExecutionSink(caster).strike(GarouContent.GRAVITY_COLLAPSE_STRIKE, living.getStringUUID());
            if (!living.isAlive() || immovable(living)) continue;
            Vec3 away = living.position().subtract(well.centre);
            away = away.lengthSqr() < 1e-4 ? new Vec3(0, 1, 0) : away.normalize();
            living.setDeltaMovement(away.x * 1.6, 0.5, away.z * 1.6);
            living.hurtMarked = true;
        }
    }

    /** The crushed are held to the ground: falling fast, barely moving, never rising. */
    private static void crushTick() {
        if (CRUSHED.isEmpty()) return;
        Iterator<Map.Entry<LivingEntity, Long>> iterator = CRUSHED.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            LivingEntity living = entry.getKey();
            if (!living.isAlive() || living.level().getGameTime() > entry.getValue()) {
                iterator.remove();
                continue;
            }
            Vec3 motion = living.getDeltaMovement();
            living.setDeltaMovement(motion.x * 0.25, Math.min(motion.y, living.onGround() ? 0 : -1.2), motion.z * 0.25);
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 4, false, false, false));
            if (living instanceof Player player && player.isFallFlying()) player.stopFallFlying();
            living.fallDistance = 0;
            living.hasImpulse = true;
            living.hurtMarked = true;
        }
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent event) {
        WELLS.clear();
        CRUSHED.clear();
    }
}
