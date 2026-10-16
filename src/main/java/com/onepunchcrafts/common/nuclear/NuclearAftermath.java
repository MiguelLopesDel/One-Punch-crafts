package com.onepunchcrafts.common.nuclear;

import com.onepunchcrafts.common.RegisterEffects;
import com.onepunchcrafts.common.effect.RadiationEffect;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.NuclearBlastPacket;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Server-owned cloud fields. All overlapping fields are resolved once per entity per pulse. */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class NuclearAftermath {
    private static final List<Cloud> CLOUDS = new ArrayList<>();
    private static long sequence;

    static long nextId() { return ++sequence; }

    private static final int PULSE_TICKS = 5;
    private static final int MAX_DEBRIS = 64;

    private NuclearAftermath() {}

    static void start(ServerPlayer caster, Vec3 centre, int scale, int craterRadius, Set<UUID> viewers, long blastId) {
        CLOUDS.add(new Cloud(caster.serverLevel(), caster.getUUID(), caster.getId(), centre,
                scale, craterRadius, caster.serverLevel().getGameTime(), new HashSet<>(viewers), blastId));
    }

    private static final class Cloud {
        final ServerLevel level;
        final UUID caster;
        final int casterId, scale, craterRadius;
        final Vec3 centre;
        final long start, blastId;
        final Set<UUID> viewers;
        int debris;

        Cloud(ServerLevel level, UUID caster, int casterId, Vec3 centre, int scale, int craterRadius,
              long start, Set<UUID> viewers, long blastId) {
            this.level = level;
            this.caster = caster;
            this.casterId = casterId;
            this.centre = centre;
            this.scale = scale;
            this.craterRadius = craterRadius;
            this.start = start;
            this.blastId = blastId;
            this.viewers = viewers;
        }

        float age() { return (level.getGameTime() - start) / 20f; }
    }

    private static final class Exposure {
        Vec3 wind = Vec3.ZERO;
        float heat;
        float radiation;
        int clouds;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || CLOUDS.isEmpty()) return;
        CLOUDS.removeIf(cloud -> cloud.age() >= NuclearBlastTimeline.LIFETIME);
        Map<Entity, Exposure> affected = new HashMap<>();
        for (int i = 0; i < CLOUDS.size(); i++) {
            Cloud cloud = CLOUDS.get(i);
            if (cloud.level.getGameTime() % 20 == 0) syncViewers(cloud);
            if (cloud.level.getGameTime() % PULSE_TICKS != 0) continue;
            collect(cloud, affected);
            if (cloud.level.getGameTime() % 10 == 0) {
                int slot = (i + (int) ((cloud.level.getGameTime() / 10) % CLOUDS.size())) % CLOUDS.size();
                int samples = Math.min(8, 32 / CLOUDS.size() + (slot < 32 % CLOUDS.size() ? 1 : 0));
                disturbTerrain(cloud, samples);
            }
        }
        affected.forEach(NuclearAftermath::apply);
    }

    /** Players entering the area see the existing cloud at its actual age, without a new flash. */
    private static void syncViewers(Cloud cloud) {
        Set<UUID> present = new HashSet<>();
        for (ServerPlayer player : cloud.level.players()) {
            if (player.position().distanceToSqr(cloud.centre) > NuclearBlast.VISIBLE_RANGE * NuclearBlast.VISIBLE_RANGE) continue;
            present.add(player.getUUID());
            if (cloud.viewers.add(player.getUUID()))
                NetworkRegister.sendToPlayer(player, new NuclearBlastPacket(cloud.casterId, cloud.centre,
                        cloud.scale, cloud.craterRadius, 0, cloud.start, cloud.blastId));
        }
        cloud.viewers.retainAll(present);
    }

    private static void collect(Cloud cloud, Map<Entity, Exposure> affected) {
        float age = cloud.age();
        double activity = NuclearBlastTimeline.activity(age);
        double capR = Math.max(1, NuclearBlastTimeline.capRadius(age, cloud.scale));
        double capH = NuclearBlastTimeline.capHeight(age, cloud.scale);
        double width = Math.max(capR * 1.25, cloud.scale * 1.9);
        double depth = Math.min(cloud.craterRadius * 0.32, cloud.centre.y - cloud.level.getMinBuildHeight());
        AABB bounds = new AABB(cloud.centre.x - width, cloud.centre.y - depth,
                cloud.centre.z - width, cloud.centre.x + width,
                cloud.centre.y + capH + capR, cloud.centre.z + width);
        for (Entity entity : cloud.level.getEntities((Entity) null, bounds, e ->
                e.isAlive() && (e instanceof LivingEntity || e instanceof ItemEntity || e instanceof FallingBlockEntity))) {
            if (entity.getUUID().equals(cloud.caster) || entity.isSpectator()) continue;
            if (entity instanceof Player player && (player.isCreative() || HelpUtility.isSaitamaServerSide(player))) continue;
            Vec3 p = entity.getBoundingBox().getCenter().subtract(cloud.centre);
            double rho = Math.sqrt(p.x * p.x + p.z * p.z);
            double bowl = -Math.min(depth, cloud.craterRadius * 0.32
                    * Math.max(0, 1 - rho * rho / Math.max(1.0, (double) cloud.craterRadius * cloud.craterRadius)));
            double aboveFloor = p.y - bowl;
            if (aboveFloor < -1) continue;
            double flat = NuclearBlastTimeline.flatten(age);
            double capY = capR * (1 - flat * 0.5);
            double cap = 1 - Math.sqrt(rho * rho / (capR * capR) + (p.y - capH) * (p.y - capH) / (capY * capY));
            double stemR = cloud.scale * 0.26 * NuclearBlastTimeline.stem(age)
                    * (1 + 0.9 * Math.exp(-Math.max(aboveFloor, 0) / (cloud.scale * 0.12)));
            double stem = p.y < capH ? 1 - rho / Math.max(1, stemR) : -1;
            double dust = NuclearBlastTimeline.surge(age) * Math.exp(-Math.max(aboveFloor, 0) / (cloud.scale * 0.12))
                    * Math.max(0, 1 - rho / Math.max(1, NuclearBlastTimeline.surgeRadius(age, cloud.scale)));
            double coverage = Math.max(Math.max(cap, stem), dust - 0.15);
            if (coverage <= 0) continue;
            // Solid shelters block the near-ground field; the giant cap does not expose caves below it.
            Vec3 source = cloud.centre.add(0, Math.max(bowl + 3, Math.min(p.y, capH)), 0);
            if (entity instanceof LivingEntity && cloud.level.hasChunksAt(BlockPos.containing(entity.getBoundingBox().getCenter()), BlockPos.containing(source))
                    && cloud.level.clip(new net.minecraft.world.level.ClipContext(
                    entity.getBoundingBox().getCenter(), source,
                    net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, entity)).getType()
                    == net.minecraft.world.phys.HitResult.Type.BLOCK) continue;
            Exposure exposure = affected.computeIfAbsent(entity, ignored -> new Exposure());
            float density = (float) Math.min(1, coverage * 3);
            if (activity * coverage > 0.04) exposure.clouds++;
            exposure.radiation += activity * density;
            double groundHeat = Math.exp(-age / 10.0) * Math.max(0, 1 - rho / Math.max(1, cloud.craterRadius))
                    * Math.exp(-Math.max(aboveFloor, 0) / (cloud.scale * 0.08));
            exposure.heat += (float) ((NuclearBlastTimeline.heat(age) * Math.max(0, cap) + groundHeat) * density);
            double pull = NuclearBlastTimeline.updraft(age) * density;
            Vec3 radial = rho > 0.01 ? new Vec3(p.x / rho, 0, p.z / rho) : Vec3.ZERO;
            double swirl = NuclearBlastTimeline.circulation(age) * density;
            double ringX = rho - capR * 0.6;
            double ringY = (p.y - capH) * 1.35;
            double ringLength = Math.max(1, Math.hypot(ringX, ringY));
            double capWeight = Math.min(1, Math.max(0, cap * 3));
            Vec3 roll = radial.scale(ringY / ringLength * 0.1 * swirl * capWeight)
                    .add(0, -ringX / ringLength * 0.1 * swirl * capWeight, 0);
            exposure.wind = exposure.wind.add(radial.scale(-0.09 * pull * (1 - capWeight)))
                    .add(-radial.z * swirl * 0.025, 0.13 * pull * (1 - capWeight), radial.x * swirl * 0.025)
                    .add(roll);
        }
    }

    private static void apply(Entity entity, Exposure exposure) {
        // Vector addition allows opposed winds to cancel. Saturation prevents overlapping blasts launching entities infinitely.
        Vec3 impulse = exposure.wind;
        if (impulse.lengthSqr() > 0.22 * 0.22) impulse = impulse.normalize().scale(0.22);
        if (entity.getDeltaMovement().lengthSqr() < 9) {
            entity.setDeltaMovement(entity.getDeltaMovement().add(impulse));
            entity.hasImpulse = true;
            entity.hurtMarked = true;
        }
        if (!(entity instanceof LivingEntity living) || entity.level().getGameTime() % 20 != 0) return;
        // Contributions add with diminishing returns and one damage call, independent of blast iteration order.
        float heat = (float) (1 - Math.exp(-exposure.heat));
        if (heat > 0.06 && !living.fireImmune()) {
            living.hurt(living.damageSources().hotFloor(), heat * (2 + living.getMaxHealth() * 0.002f));
            if (heat > 0.25) living.setSecondsOnFire(2);
        }
        int amplifier = Math.min(2, Math.max(0, exposure.clouds - 1));
        MobEffectInstance current = living.getEffect(RegisterEffects.RADIATION.get());
        if (exposure.radiation > 0.08 && (current == null || current.getAmplifier() < amplifier)) {
            // Do not refresh every second: that would restart RadiationEffect's progression indefinitely.
            int duration = current == null ? RadiationEffect.DURATION : current.getDuration();
            living.addEffect(new MobEffectInstance(RegisterEffects.RADIATION.get(), duration, amplifier, false, true, true));
        }
    }

    /** A fixed number of loaded surface samples; no scans or chunk generation while the cloud persists. */
    private static void disturbTerrain(Cloud cloud, int samples) {
        if (cloud.craterRadius <= 0 || !cloud.level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        Entity owner = cloud.level.getEntity(cloud.caster);
        if (!(owner instanceof LivingEntity living)) return;
        float age = cloud.age();
        float activity = NuclearBlastTimeline.activity(age);
        for (int i = 0; i < samples; i++) {
            if (cloud.level.random.nextFloat() > activity) continue;
            double angle = cloud.level.random.nextDouble() * Math.PI * 2;
            double radius = Math.sqrt(cloud.level.random.nextDouble()) * cloud.craterRadius;
            int x = (int) Math.floor(cloud.centre.x + Math.cos(angle) * radius);
            int z = (int) Math.floor(cloud.centre.z + Math.sin(angle) * radius);
            // hasChunk can accept a pending FULL future; Level.getHeight would then wait for it.
            // Read only an already available chunk and skip its unloaded neighborhood before updates.
            var chunk = cloud.level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null || !loadedNeighborhood(cloud.level, x >> 4, z >> 4)) continue;
            BlockPos floor = new BlockPos(x,
                    chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15), z);
            if (cloud.level.isOutsideBuildHeight(floor) || cloud.level.isOutsideBuildHeight(floor.above())) continue;
            var state = chunk.getBlockState(floor);
            if (state.isAir() || !state.getFluidState().isEmpty() || state.getDestroySpeed(cloud.level, floor) < 0) continue;
            if (!net.minecraftforge.event.ForgeEventFactory.onEntityDestroyBlock(living, floor, state)) continue;
            if (age < 20 && cloud.debris < MAX_DEBRIS && (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND)
                    || state.is(BlockTags.LEAVES) || state.is(Blocks.GRAVEL))) {
                FallingBlockEntity debris = FallingBlockEntity.fall(cloud.level, floor, state);
                debris.dropItem = false;
                Vec3 toward = cloud.centre.subtract(Vec3.atCenterOf(floor)).multiply(1, 0, 1).normalize();
                debris.setDeltaMovement(toward.scale(0.15).add(0, 0.35 + NuclearBlastTimeline.updraft(age) * 0.4, 0));
                cloud.debris++;
                NuclearCarver.bump(cloud.level, floor);
                cloud.level.levelEvent(2001, floor, Block.getId(state));
            } else if (age < 12 && (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND))) {
                cloud.level.setBlock(floor, Blocks.COARSE_DIRT.defaultBlockState(), 3);
                NuclearCarver.bump(cloud.level, floor);
            } else if (age < 10 && cloud.level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)
                    && cloud.level.isEmptyBlock(floor.above()) && cloud.level.random.nextInt(4) == 0) {
                var fire = BaseFireBlock.getState(cloud.level, floor.above());
                if (fire.canSurvive(cloud.level, floor.above())) {
                    cloud.level.setBlock(floor.above(), fire, 3);
                    NuclearCarver.bump(cloud.level, floor.above());
                }
            }
        }
    }

    /** Neighbor notifications and falling blocks must not pull in pending chunks either. */
    private static boolean loadedNeighborhood(ServerLevel level, int chunkX, int chunkZ) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (level.getChunkSource().getChunkNow(chunkX + dx, chunkZ + dz) == null) return false;
            }
        }
        return true;
    }

    @SubscribeEvent
    public static void unload(net.minecraftforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) return;
        CLOUDS.removeIf(cloud -> cloud.level == event.getLevel());
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent event) { CLOUDS.clear(); }
}
