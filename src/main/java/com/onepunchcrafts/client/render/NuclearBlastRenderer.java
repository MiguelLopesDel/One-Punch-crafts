package com.onepunchcrafts.client.render;

import net.minecraft.client.Minecraft;
import com.onepunchcrafts.common.nuclear.NuclearBlastTimeline;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.onepunchcrafts.OnePunchCrafts.MODID;
import static com.onepunchcrafts.client.render.ManagedPostChain.setFloat;
import static com.onepunchcrafts.client.render.ManagedPostChain.setMatrix;
import static com.onepunchcrafts.client.render.ManagedPostChain.setVec2;
import static com.onepunchcrafts.client.render.ManagedPostChain.setVec3;
import static com.onepunchcrafts.client.render.ManagedPostChain.setVec4;

/**
 * Shows the nuclear blasts the server announces: draws their clouds through {@code nuclear_blast.json}
 * (only while one lives), and plays each one's sound and shakes the camera when its shock front reaches
 * the viewer, which far away is long after the flash.
 *
 * Several blasts at once stay affordable. Blasts set off at the same spot within a few seconds are one
 * cloud to the eye and are drawn once; a cloud wholly outside the view is not drawn; and the GPU time
 * all of it takes is measured every frame ({@link GpuTimer}) and held within a budget by lowering, then
 * raising again, the clouds' resolution, their raymarch steps and how many are drawn
 * ({@link AdaptiveQuality}). Every blast's flash still counts.
 */
@Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
public final class NuclearBlastRenderer {
    /**
     * The cloud's march runs at 0.3 of the screen's resolution and the composite scales it up through
     * a 3x3 tent filter: soft smoke loses nothing visible there, and it is the one costly pass (on an
     * integrated GPU at 1080p, about 3-4 ms with the cloud in view far off, up to about 8 with it
     * filling the screen from close by).
     */
    private static final ManagedPostChain CHAIN = new ManagedPostChain(
            new ResourceLocation(MODID, "shaders/post/nuclear_blast.json"), "Nuclear blast")
            .scaledTarget("half", 0.3f);
    private static final List<Blast> BLASTS = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();
    /**
     * GPU milliseconds per frame all the clouds together may take. One cloud at full detail costs
     * about 8 ms on the integrated GPU at 1080p and must never be degraded: only several distinct
     * clouds on screen at once bring the detail down.
     */
    private static final double BUDGET_MS = 12.0;
    private static final AdaptiveQuality QUALITY = new AdaptiveQuality(BUDGET_MS);
    private static final GpuTimer TIMER = new GpuTimer();
    /** Blasts closer than this share of their scale, set off within this many ticks, are one cloud. */
    private static final double MERGE_DISTANCE = 0.35;
    private static final long MERGE_TICKS = 60;
    private static float loggedQuality = 1;

    private NuclearBlastRenderer() {}

    private static final class Blast {
        final ClientLevel level;
        final Vec3 centre;
        final int scale;
        final int craterRadius;
        final int blindTicks;
        final long start, blastId;
        boolean heard;

        Blast(ClientLevel level, Vec3 centre, int scale, int craterRadius, int blindTicks, long start, long blastId) {
            this.level = level;
            this.centre = centre;
            this.scale = scale;
            this.craterRadius = craterRadius;
            this.blindTicks = blindTicks;
            this.start = start;
            this.blastId = blastId;
        }

        float age(ClientLevel now, float partialTick) {
            return (now.getGameTime() - start + partialTick) / 20f;
        }
    }

    public static void add(Vec3 centre, int scale, int craterRadius, int blindTicks, long startTick, long blastId) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        if (BLASTS.stream().anyMatch(b -> b.level == level && b.blastId == blastId)) return;
        // a first blast after a quiet spell starts from full detail again
        if (BLASTS.isEmpty()) QUALITY.reset();
        Blast blast = new Blast(level, centre, scale, craterRadius, blindTicks, startTick, blastId);
        double distance = minecraftCameraDistance(centre);
        blast.heard = blast.age(level, 0) > NuclearBlastTimeline.arrival(distance, scale) + 3;
        BLASTS.add(blast);
    }

    private static double minecraftCameraDistance(Vec3 centre) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(centre);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) {
            BLASTS.clear();
            return;
        }
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        BLASTS.removeIf(blast -> blast.level != level || blast.age(level, 0) > NuclearBlastTimeline.LIFETIME);
        for (int i = 0; i < BLASTS.size(); i++) {
            Blast blast = BLASTS.get(i);
            double distance = camera.distanceTo(blast.centre);
            int slot = (i + (int) (level.getGameTime() % BLASTS.size())) % BLASTS.size();
            int samples = 24 / BLASTS.size() + (slot < 24 % BLASTS.size() ? 1 : 0);
            terrainDebris(level, camera, blast, samples);
            if (level.getGameTime() % 40 == 0 && distance < blast.scale * 1.8) {
                float activity = NuclearBlastTimeline.activity(blast.age(level, 0));
                float volume = activity * (float) Math.max(0, 1 - distance / (blast.scale * 1.8));
                if (volume > 0.02f) play(minecraft, SoundEvents.ELYTRA_FLYING, camera, volume * 0.25f / BLASTS.size(), 0.6f);
            }
            if (!blast.heard && blast.age(level, 0) >= NuclearBlastTimeline.arrival(distance, blast.scale)) {
                blast.heard = true;
                boom(minecraft, camera, blast, distance);
            }
        }
    }

    /** Small fragments use the actual crater blocks and the game's particle lighting and depth. */
    private static void terrainDebris(ClientLevel level, Vec3 camera, Blast blast, int samples) {
        float age = blast.age(level, 0);
        if (blast.craterRadius <= 0 || age < 0.3f || age >= NuclearBlastTimeline.LIFETIME) return;
        if (camera.distanceTo(blast.centre) > blast.craterRadius + 96) return;
        for (int i = 0; i < samples; i++) {
            int x = Mth.floor(camera.x + (RANDOM.nextDouble() - 0.5) * 112);
            int z = Mth.floor(camera.z + (RANDOM.nextDouble() - 0.5) * 112);
            double dx = x + 0.5 - blast.centre.x;
            double dz = z + 0.5 - blast.centre.z;
            double radius = Math.sqrt(dx * dx + dz * dz);
            if (radius > blast.craterRadius || !level.hasChunkAt(new BlockPos(x, 0, z))) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - camera.y) > 72) continue;
            BlockPos floor = new BlockPos(x, y - 1, z);
            var state = level.getBlockState(floor);
            if (state.isAir() || !state.getFluidState().isEmpty()) continue;
            float strength = NuclearBlastTimeline.activity(age);
            if (RANDOM.nextFloat() > strength) continue;
            double outward = (age < 1 ? 0.2 : -0.15) * strength / Math.max(radius, 1);
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state),
                    x + RANDOM.nextDouble(), y + 0.1, z + RANDOM.nextDouble(),
                    dx * outward, 0.3 + strength * 0.6, dz * outward);
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    x + 0.5, y + 0.2, z + 0.5, dx * outward * 0.2, 0.04, dz * outward * 0.2);
        }
    }

    /** The sound arrives: a crack and a long roll of thunder, deeper and quieter the further away. */
    private static void boom(Minecraft minecraft, Vec3 camera, Blast blast, double distance) {
        float near = NuclearBlastTimeline.shake(distance, blast.scale);
        Vec3 toward = blast.centre.subtract(camera);
        Vec3 at = camera.add(toward.lengthSqr() < 1 ? Vec3.ZERO : toward.normalize().scale(4));
        play(minecraft, SoundEvents.GENERIC_EXPLODE, at, 0.6f + 0.4f * near, 0.45f + 0.2f * near);
        play(minecraft, SoundEvents.LIGHTNING_BOLT_THUNDER, at, 0.5f + 0.5f * near, 0.5f);
        play(minecraft, SoundEvents.GENERIC_EXPLODE, at, 0.4f + 0.5f * near, 0.3f);
    }

    private static void play(Minecraft minecraft, SoundEvent sound, Vec3 at, float volume, float pitch) {
        minecraft.getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.PLAYERS, volume, pitch, RANDOM,
                at.x, at.y, at.z));
    }

    @SubscribeEvent
    public static void shake(ViewportEvent.ComputeCameraAngles event) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || BLASTS.isEmpty()) return;
        Vec3 camera = event.getCamera().getPosition();
        float partial = (float) event.getPartialTick();
        float amount = 0;
        for (Blast blast : BLASTS) {
            double distance = camera.distanceTo(blast.centre);
            float since = blast.age(level, partial) - NuclearBlastTimeline.arrival(distance, blast.scale);
            if (since < 0 || since > 3) continue;
            amount += NuclearBlastTimeline.shake(distance, blast.scale) * (float) Math.exp(-since * 1.6f);
        }
        if (amount <= 0.001f) return;
        float time = (level.getGameTime() + partial) * 1.7f;
        float degrees = Math.min(amount, 1.5f) * 3.5f;
        event.setPitch(event.getPitch() + degrees * Mth.sin(time * 2.3f) * 0.8f);
        event.setYaw(event.getYaw() + degrees * Mth.sin(time * 1.7f + 1.3f) * 0.6f);
        event.setRoll(event.getRoll() + degrees * Mth.sin(time * 3.1f + 0.4f) * 0.5f);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || BLASTS.isEmpty()) return;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || !CHAIN.isActive()) return;
        Vec3 camera = event.getCamera().getPosition();
        TIMER.collect(QUALITY::sample);
        float quality = QUALITY.quality();
        if (Math.abs(quality - loggedQuality) > 0.001f) {
            com.onepunchcrafts.OnePunchCrafts.LOGGER.debug("[onepunchcrafts] nuclear clouds: quality {} at {} ms on the GPU",
                    String.format(java.util.Locale.ROOT, "%.2f", quality),
                    String.format(java.util.Locale.ROOT, "%.2f", QUALITY.averageMs()));
            loggedQuality = quality;
        }
        List<Blast> visible = drawn(level, event, camera, quality);
        if (visible.isEmpty()) return;
        // the pixels marched shrink with quality, and are shared out among the clouds drawn
        float resolution = (0.12f + 0.18f * quality) / (float) Math.sqrt(visible.size());
        CHAIN.scaledTarget("half", Math.max(0.08f, Math.round(resolution * 50) / 50f));
        CHAIN.prepareTargets();
        var main = minecraft.getMainRenderTarget();
        var worldDepth = CHAIN.target("world_depth");
        if (worldDepth == null) return;
        if (main.isStencilEnabled() && !worldDepth.isStencilEnabled()) worldDepth.enableStencil();
        worldDepth.copyDepthFrom(main);
        boolean timed = TIMER.begin();
        try {
            for (int index = 0; index < visible.size(); index++) {
                renderBlast(event, visible.get(index), index == visible.size() - 1, quality);
                // PostPass clears its output target, including main's depth on the final blit.
                // Every cloud must see the world's depth, never the previous fullscreen quad.
                main.copyDepthFrom(worldDepth);
            }
        } finally {
            main.copyDepthFrom(worldDepth);
            main.bindWrite(false);
            if (timed) TIMER.end();
        }
    }

    /**
     * The clouds to draw this frame, farthest first: one per spot (the oldest of the blasts set off
     * there together), only those reaching into the view, and no more than the quality allows, nearest
     * kept. When none is drawn but a flash is still going, the nearest is drawn anyway: the flash and
     * the whiteout ride on the last cloud's pass.
     */
    private static List<Blast> drawn(ClientLevel level, RenderLevelStageEvent event, Vec3 camera, float quality) {
        float partial = event.getPartialTick();
        List<Blast> live = BLASTS.stream().filter(b -> b.level == level)
                .filter(b -> { float age = b.age(level, partial); return age >= 0 && age < NuclearBlastTimeline.LIFETIME; })
                .sorted(java.util.Comparator.comparingLong((Blast b) -> b.start)).toList();
        if (live.isEmpty()) return List.of();
        List<Blast> spots = new ArrayList<>();
        for (Blast blast : live) {
            boolean together = spots.stream().anyMatch(kept -> Math.abs(blast.start - kept.start) <= MERGE_TICKS
                    && horizontal(blast.centre, kept.centre) < Math.min(blast.scale, kept.scale) * MERGE_DISTANCE);
            if (!together) spots.add(blast);
        }
        var frustum = new org.joml.FrustumIntersection(new Matrix4f(event.getProjectionMatrix())
                .mul(ManagedPostChain.afterLevelViewRotation()));
        int limit = Math.max(1, Math.round(1 + 3 * quality));
        List<Blast> seen = spots.stream().filter(b -> {
                    Vec3 rel = b.centre.subtract(camera);
                    return frustum.testSphere((float) rel.x, (float) rel.y, (float) rel.z, reach(b, b.age(level, partial)));
                })
                .sorted(java.util.Comparator.comparingDouble((Blast b) -> camera.distanceToSqr(b.centre)))
                .limit(limit).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        if (seen.isEmpty()) {
            boolean flashing = live.stream().anyMatch(b -> {
                float age = b.age(level, partial);
                return NuclearBlastTimeline.whiteout(age * 20, b.blindTicks) > 0
                        || NuclearBlastTimeline.flash(age, camera.distanceTo(b.centre), b.scale) > 0;
            });
            if (!flashing) return List.of();
            seen.add(live.stream().min(java.util.Comparator.comparingDouble((Blast b) -> camera.distanceToSqr(b.centre))).orElseThrow());
        }
        java.util.Collections.reverse(seen);
        return seen;
    }

    /** How far from its centre a blast draws anything at `age`: cap, ground surge, crater, a shock still rippling. */
    private static float reach(Blast blast, float age) {
        float cap = NuclearBlastTimeline.capHeight(age, blast.scale) + NuclearBlastTimeline.capRadius(age, blast.scale);
        float reach = Math.max(cap, Math.max(NuclearBlastTimeline.surgeRadius(age, blast.scale), blast.craterRadius));
        if (NuclearBlastTimeline.distortion(age) > 0.001f) reach = Math.max(reach, NuclearBlastTimeline.shockRadius(age, blast.scale));
        return reach * 1.1f + 8;
    }

    private static double horizontal(Vec3 a, Vec3 b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static void renderBlast(RenderLevelStageEvent event, Blast blast, boolean finalPass, float quality) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null) return;
        float partial = event.getPartialTick();
        float age = blast.age(level, partial);
        if (age < 0 || age >= NuclearBlastTimeline.LIFETIME) return;
        int scale = blast.scale;

        Vec3 camera = event.getCamera().getPosition();
        Vec3 rel = blast.centre.subtract(camera);
        Matrix4f projection = new Matrix4f(event.getProjectionMatrix());
        // not event.getPoseStack(): at AFTER_LEVEL that holds the projection, not the camera
        Matrix4f modelView = ManagedPostChain.afterLevelViewRotation();
        Matrix4f invProjection = new Matrix4f(projection).invert();
        Matrix4f invView = new Matrix4f(modelView).invert();
        Vector4f clip = new Matrix4f(projection).mul(modelView)
                .transform(new Vector4f((float) rel.x, (float) rel.y, (float) rel.z, 1));
        boolean inFront = clip.w > 0.05f;
        float screenX = inFront ? clip.x / clip.w * 0.5f + 0.5f : 0.5f;
        float screenY = inFront ? clip.y / clip.w * 0.5f + 0.5f : 0.5f;

        float capRadius = NuclearBlastTimeline.capRadius(age, scale);
        float capHeight = NuclearBlastTimeline.capHeight(age, scale);
        float heat = NuclearBlastTimeline.heat(age);
        float flat = NuclearBlastTimeline.flatten(age);
        float shock = NuclearBlastTimeline.shockRadius(age, scale);
        // every blast's flash counts, also one whose cloud is not the one drawn
        float blind = 0;
        float flashed = 0;
        for (Blast other : finalPass ? BLASTS : java.util.Collections.<Blast>emptyList()) {
            float otherAge = other.age(level, partial);
            blind = Math.max(blind, NuclearBlastTimeline.whiteout(otherAge * 20, other.blindTicks));
            flashed = Math.max(flashed, NuclearBlastTimeline.flash(otherAge, camera.distanceTo(other.centre), other.scale));
        }
        float sky = level.getSkyDarken(partial);

        // one table of everything the shaders get: it feeds them, and the development capture
        Map<String, Object> uniforms = new LinkedHashMap<>();
        uniforms.put("InvProjMat", invProjection);
        uniforms.put("InvViewMat", invView);
        uniforms.put("BlastRel", new float[]{(float) rel.x, (float) rel.y, (float) rel.z});
        uniforms.put("Scale", (float) scale);
        uniforms.put("Crater", new float[]{blast.craterRadius,
                (float) Math.min(blast.craterRadius * 0.32, Math.max(0, blast.centre.y - level.getMinBuildHeight()))});
        float sunAngle = level.getSunAngle(partial);
        uniforms.put("SunDir", new float[]{-Mth.sin(sunAngle), Math.max(0.08f, Mth.cos(sunAngle)), 0.2f});
        uniforms.put("Age", age);
        float contact = 0;
        Vec3 capCentre = blast.centre.add(0, capHeight, 0);
        for (Blast other : BLASTS) {
            if (other == blast || other.level != level) continue;
            float otherAge = other.age(level, partial);
            float otherRadius = NuclearBlastTimeline.capRadius(otherAge, other.scale);
            Vec3 otherCap = other.centre.add(0, NuclearBlastTimeline.capHeight(otherAge, other.scale), 0);
            double overlap = Math.max(0, 1 - capCentre.distanceTo(otherCap) / Math.max(1, capRadius + otherRadius));
            contact += overlap * NuclearBlastTimeline.activity(otherAge);
        }
        float mixing = 1 + Math.min(1, contact);
        uniforms.put("Flow", new float[]{NuclearBlastTimeline.updraft(age) * mixing,
                NuclearBlastTimeline.circulation(age) * mixing});
        uniforms.put("Fireball", new float[]{capHeight, capRadius, heat, finalPass ? 1 : 0});
        uniforms.put("Shock", new float[]{shock, NuclearBlastTimeline.condensation(age), NuclearBlastTimeline.distortion(age), 0});
        uniforms.put("Cloud", new float[]{NuclearBlastTimeline.stem(age), NuclearBlastTimeline.opacity(age), flat, 0});
        uniforms.put("Surge", new float[]{NuclearBlastTimeline.surgeRadius(age, scale), NuclearBlastTimeline.surge(age)});
        uniforms.put("BlastScreen", new float[]{screenX, screenY, inFront ? 1 : 0});
        uniforms.put("Flash", flashed);
        uniforms.put("Blind", blind);
        uniforms.put("SkyLight", sky);
        uniforms.put("Quality", quality);

        java.nio.file.Path capture = NuclearBlastCapture.before(age, uniforms);
        CHAIN.process(partial, effect -> {
            for (Map.Entry<String, Object> uniform : uniforms.entrySet()) {
                Object value = uniform.getValue();
                if (value instanceof Matrix4f matrix) setMatrix(effect, uniform.getKey(), matrix);
                else if (value instanceof Float number) setFloat(effect, uniform.getKey(), number);
                else if (value instanceof float[] v && v.length == 2) setVec2(effect, uniform.getKey(), v[0], v[1]);
                else if (value instanceof float[] v && v.length == 3) setVec3(effect, uniform.getKey(), new Vec3(v[0], v[1], v[2]));
                else if (value instanceof float[] v && v.length == 4) setVec4(effect, uniform.getKey(), v[0], v[1], v[2], v[3]);
            }
        });
        if (capture != null) NuclearBlastCapture.after(CHAIN.target("half"));
    }
}
