package com.onepunchcrafts.client.render;

import net.minecraft.client.Minecraft;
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
 * Shows the nuclear blasts the server announces: draws the newest one through
 * {@code nuclear_blast.json} (only while one lives), and plays its sound and shakes the camera when
 * its shock front reaches the viewer, which far away is long after the flash.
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

    private NuclearBlastRenderer() {}

    private static final class Blast {
        final ClientLevel level;
        final Vec3 centre;
        final int scale;
        final int blindTicks;
        final long start;
        boolean heard;

        Blast(ClientLevel level, Vec3 centre, int scale, int blindTicks, long start) {
            this.level = level;
            this.centre = centre;
            this.scale = scale;
            this.blindTicks = blindTicks;
            this.start = start;
        }

        float age(ClientLevel now, float partialTick) {
            return (now.getGameTime() - start + partialTick) / 20f;
        }
    }

    public static void add(Vec3 centre, int scale, int blindTicks) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        BLASTS.add(new Blast(level, centre, scale, blindTicks, level.getGameTime()));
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
        for (Blast blast : BLASTS) {
            double distance = camera.distanceTo(blast.centre);
            if (!blast.heard && blast.age(level, 0) >= NuclearBlastTimeline.arrival(distance, blast.scale)) {
                blast.heard = true;
                boom(minecraft, camera, blast, distance);
            }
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

    /**
     * The blast whose cloud is drawn (one at a time, it is the costly pass): the newest, unless it
     * went off inside one still rising, which then keeps growing. With no cooldown, punch after
     * punch would otherwise restart the cloud at the fireball every time and it would never grow.
     */
    private static Blast shown() {
        Blast newest = BLASTS.get(BLASTS.size() - 1);
        for (Blast blast : BLASTS) {
            if (blast == newest) break;
            if (blast.centre.distanceTo(newest.centre) < blast.scale) return blast;
        }
        return newest;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || BLASTS.isEmpty()) return;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || !CHAIN.isActive()) return;
        float partial = event.getPartialTick();
        Blast blast = shown();
        float age = blast.age(level, partial);
        if (age < 0) return;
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
        for (Blast other : BLASTS) {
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
        uniforms.put("Age", age);
        uniforms.put("Fireball", new float[]{capHeight, capRadius, heat, 0});
        uniforms.put("Shock", new float[]{shock, NuclearBlastTimeline.condensation(age), NuclearBlastTimeline.distortion(age), 0});
        uniforms.put("Cloud", new float[]{NuclearBlastTimeline.stem(age), NuclearBlastTimeline.opacity(age), flat, 0});
        uniforms.put("Surge", new float[]{NuclearBlastTimeline.surgeRadius(age, scale), NuclearBlastTimeline.surge(age)});
        uniforms.put("BlastScreen", new float[]{screenX, screenY, inFront ? 1 : 0});
        uniforms.put("Flash", flashed);
        uniforms.put("Blind", blind);
        uniforms.put("SkyLight", sky);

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
