package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.network.packet.GarouVfxPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The God Slayer Instant Attack's storm, drawn with the cutting material: every blow throws short
 * crimson crescents around whoever it strikes (or ahead of Garou when it strikes nothing), red-and-black
 * speed lines cross the storm, a landing blow flashes a white star, Garou's arms leave layered echoes
 * and fist trails that fade in a tick or two, and the instant finish throws out a broken ring.
 * Each blow's marks overlap the next blow's only faintly ({@link GodSlayerGeometry#fade}), and the storm
 * thickens blow by blow, so it reads as dozens of strikes without becoming an aura. Whoever is held in
 * the storm wears a thin hold ring; just before the finish, ink lines rush in toward Garou, and the
 * finish itself lands on every victim as a white star and a crimson X.
 */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT)
public final class GodSlayerRenderer {
    private static final double LENS = 0.45;
    private static final int HIT_LIFE = 1, FINISH_LIFE = 8, ECHO_TICKS = 3, HOLD_TICKS = 3, CONVERGE_TICKS = 3;
    private static final float[] ECHO_ALPHA = {0.75f, 0.5f, 0.3f, 0.15f};

    private static final Map<Integer, Run> RUNS = new HashMap<>();
    private static Object level;

    private record Beat(float time, int index, Vec3 origin, Vec3 look) {}
    private record Hit(float time, Vec3 contact, Vec3 direction, boolean finishing) {}
    private record Sample(float time, Vec3 shoulder, Vec3 wrist) {}

    private static final class Run {
        float start, until, finishAt = Float.NaN;
        double radius = 4;
        Vec3 finishCentre;
        final List<Beat> beats = new ArrayList<>();
        final List<Hit> hits = new ArrayList<>();
        final Map<Integer, ArrayDeque<Sample>> arms = new HashMap<>();
    }

    private GodSlayerRenderer() {}

    private static void resetLevel() {
        Object current = Minecraft.getInstance().level;
        if (current != level) { RUNS.clear(); level = current; }
    }

    /** One of the storm's VFX events (styles GOD_SLAYER_STORM to GOD_SLAYER_BROKEN). */
    public static void event(int caster, Vec3 origin, Vec3 direction, float scale, int style, int lifeTicks) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        resetLevel();
        float now = mc.level.getGameTime();
        if (style == GarouVfxPacket.GOD_SLAYER_STORM) {
            if (!RUNS.containsKey(caster) && RUNS.size() >= 32) return;
            Run run = new Run();
            run.start = now;
            run.until = now + lifeTicks + FINISH_LIFE;
            run.radius = scale;
            RUNS.put(caster, run);
            return;
        }
        if (style == GarouVfxPacket.GOD_SLAYER_BROKEN) {
            // a stronger barrage broke it: the storm stops where it is
            RUNS.remove(caster);
            return;
        }
        Run run = RUNS.computeIfAbsent(caster, ignored -> {
            Run late = new Run();
            late.start = now;
            late.until = now + 40;
            return late;
        });
        Vec3 look = direction.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : direction.normalize();
        switch (style) {
            case GarouVfxPacket.GOD_SLAYER_BEAT -> {
                if (run.beats.size() < 32) run.beats.add(new Beat(now, Math.round(scale), origin, look));
            }
            case GarouVfxPacket.GOD_SLAYER_HIT -> {
                if (run.hits.size() < 128) run.hits.add(new Hit(now, origin, look, scale >= 1.5f));
            }
            case GarouVfxPacket.GOD_SLAYER_FINISH -> {
                run.finishAt = now;
                run.finishCentre = origin;
                run.radius = scale;
                run.until = Math.max(run.until, now + FINISH_LIFE + 1);
            }
            default -> { }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        resetLevel();
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float now = mc.level.getGameTime();
        RUNS.values().removeIf(run -> now > run.until);
        for (Run run : RUNS.values()) {
            run.beats.removeIf(b -> now - b.time > GodSlayerGeometry.BLOW_LIFE + 1);
            run.hits.removeIf(h -> now - h.time > Math.max(HIT_LIFE + 1, HOLD_TICKS + 1) + (h.finishing ? FINISH_LIFE : 0));
        }
    }

    // ---------------------------------------------------------------- arm echoes, recorded from the posed model

    @Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class GodSlayerLayers {
        @SubscribeEvent
        public static void attachGodSlayerLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                PlayerRenderer renderer = event.getSkin(skin);
                if (renderer != null) renderer.addLayer(new Layer(renderer, event.getContext().getItemInHandRenderer()));
            }
        }
    }

    // Records where the animated arms are (it draws nothing itself), through the item-layer base that
    // survives player-animation-lib's first-person filter, like the other Garou layers.
    private static final class Layer extends PlayerItemInHandLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, ItemInHandRenderer items) {
            super(parent, items);
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float swing, float amount, float partial, float age, float yaw, float pitch) {
            Run run = RUNS.get(player.getId());
            if (run == null || player.isInvisible() || !Float.isNaN(run.finishAt)) return;
            float now = player.level().getGameTime() + partial;
            record(run, 0, now, stack, getParentModel().rightArm);
            record(run, 1, now, stack, getParentModel().leftArm);
        }
    }

    private static void record(Run run, int hand, float now, PoseStack stack, ModelPart arm) {
        var history = run.arms.computeIfAbsent(hand, ignored -> new ArrayDeque<>());
        if (!history.isEmpty() && now - history.getLast().time < 0.25f) return;
        stack.pushPose();
        arm.translateAndRotate(stack);
        Matrix4f pose = stack.last().pose();
        Matrix3f invView = new Matrix3f(RenderSystem.getInverseViewRotationMatrix());
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 shoulder = vec(invView.transform(pose.transformPosition(new Vector3f(0, 0, 0)))).add(camera);
        Vec3 wrist = vec(invView.transform(pose.transformPosition(new Vector3f(0, 0.7f, 0)))).add(camera);
        stack.popPose();
        if (!history.isEmpty() && history.getLast().wrist.distanceToSqr(wrist) > 16) history.clear();
        history.addLast(new Sample(now, shoulder, wrist));
        while (history.size() > 24 || now - history.getFirst().time > ECHO_TICKS) history.removeFirst();
    }

    // ---------------------------------------------------------------- the storm, in the world

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || RUNS.isEmpty()
                || !WhirlwindRenderType.ready()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float now = mc.level.getGameTime() + event.getPartialTick();
        Vec3 camera = event.getCamera().getPosition();
        var stack = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        stack.pushPose();
        stack.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f pose = new Matrix4f(stack.last().pose());
        for (Run run : RUNS.values()) {
            for (boolean glow : new boolean[]{false, true}) {
                VertexConsumer out = buffers.getBuffer(WhirlwindRenderType.materialType(glow));
                echoes(pose, out, run, now, camera, glow);
                for (Beat beat : run.beats) beat(pose, out, run, beat, now, camera, glow);
                holds(pose, out, run, now, camera, glow);
                converge(pose, out, run, now, camera, glow);
                for (Hit hit : run.hits) {
                    if (hit.finishing) finishingCut(pose, out, hit, now, camera, glow);
                    else star(pose, out, hit, now, camera, glow);
                }
                finish(pose, out, run, now, camera, glow);
            }
        }
        stack.popPose();
        buffers.endBatch(WhirlwindRenderType.materialType(false));
        buffers.endBatch(WhirlwindRenderType.materialType(true));
    }

    /** The arms' layered echoes (shoulder to fist, fading by age) and the fists' crimson trails. */
    private static void echoes(Matrix4f pose, VertexConsumer out, Run run, float now, Vec3 camera, boolean glow) {
        for (var history : run.arms.values()) {
            if (history.size() < 2) continue;
            Sample[] samples = history.toArray(Sample[]::new);
            // four echoes at arm width, older ones fainter
            int drawn = 0;
            for (int i = samples.length - 2; i >= 0 && drawn < ECHO_ALPHA.length; i -= 2, drawn++) {
                float age = now - samples[i].time;
                float alpha = ECHO_ALPHA[drawn] * Math.max(0, 1 - age / ECHO_TICKS);
                if (alpha <= 0) continue;
                Vec3 a = samples[i].shoulder, b = samples[i].wrist;
                Vec3[] arm = {a, a.add(b.subtract(a).scale(0.5)), b};
                strip(pose, out, arm, k -> glow ? 0.2 : 0.13, camera, alpha, glow, WhirlwindRenderer.PALETTE_CRIMSON);
            }
            // the fist's trail through its recent positions
            Vec3[] trail = new Vec3[samples.length];
            for (int i = 0; i < samples.length; i++) trail[i] = samples[i].wrist;
            if (trail[0].distanceTo(trail[trail.length - 1]) > 0.2)
                strip(pose, out, trail, k -> (glow ? 0.12 : 0.06) * Math.pow(Math.sin(Math.PI * k / (trail.length - 1)), 0.35),
                        camera, 0.9f, glow, WhirlwindRenderer.PALETTE_CRIMSON);
        }
    }

    /** One blow: crescents around everyone it struck (or ahead of Garou), and speed lines through the storm. */
    private static void beat(Matrix4f pose, VertexConsumer out, Run run, Beat beat, float now, Vec3 camera, boolean glow) {
        float alpha = (float) GodSlayerGeometry.fade(now - beat.time);
        if (alpha <= 0) return;
        List<Vec3> centres = new ArrayList<>();
        for (Hit hit : run.hits)
            if (!hit.finishing && Math.abs(hit.time - beat.time) < 0.6f && centres.size() < 6) centres.add(hit.contact);
        Vec3 flat = new Vec3(beat.look.x, 0, beat.look.z);
        flat = flat.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : flat.normalize();
        if (centres.isEmpty()) centres.add(beat.origin.add(flat.scale(1.4)).add(0, 1.2, 0));
        for (int c = 0; c < centres.size(); c++) {
            Vec3 centre = centres.get(c);
            for (int j = 0; j < GodSlayerGeometry.crescentsFor(beat.index); j++) {
                int seed = beat.index * 31 + c * 7 + j;
                Vec3[] points = new Vec3[17];
                for (int i = 0; i < points.length; i++) {
                    var q = GodSlayerGeometry.crescent(seed, i / 16.0);
                    points[i] = centre.add(q.x(), q.y(), q.z());
                }
                strip(pose, out, points, k -> (glow ? 0.16 : 0.09) * Math.pow(Math.sin(Math.PI * k / 16.0), 0.35),
                        camera, alpha, glow, WhirlwindRenderer.PALETTE_CRIMSON);
                // the narrow white highlight along the cut's middle
                Vec3[] highlight = java.util.Arrays.copyOfRange(points, 5, 15);
                strip(pose, out, highlight, k -> (glow ? 0.03 : 0.014) * Math.pow(Math.sin(Math.PI * k / 9.0), 0.5),
                        camera, alpha, glow, WhirlwindRenderer.PALETTE_WHITE);
            }
        }
        Vec3 middle = beat.origin.add(0, 1.1, 0);
        for (int j = 0; j < GodSlayerGeometry.speedLinesFor(beat.index); j++) {
            int seed = beat.index * 17 + j;
            var a = GodSlayerGeometry.speedLine(seed, 0, run.radius);
            var b = GodSlayerGeometry.speedLine(seed, 1, run.radius);
            Vec3 from = middle.add(a.x(), a.y(), a.z()), to = middle.add(b.x(), b.y(), b.z());
            Vec3[] points = {from, from.add(to.subtract(from).scale(0.5)), to};
            // tapered at both ends, so they read as streaks rather than rods
            strip(pose, out, points, k -> (glow ? 0.05 : 0.028) * (k == 1 ? 1 : 0.25), camera, alpha * 0.9f, glow,
                    j % 2 == 0 ? WhirlwindRenderer.PALETTE_CRIMSON : WhirlwindRenderer.PALETTE_INK);
        }
    }

    /** A landing blow: a sharp white star at the contact. */
    private static void star(Matrix4f pose, VertexConsumer out, Hit hit, float now, Vec3 camera, boolean glow) {
        float age = now - hit.time;
        if (age < 0 || age > HIT_LIFE) return;
        float alpha = 1 - age / HIT_LIFE;
        Vec3 dir = hit.direction;
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir).normalize();
        int seed = (int) (hit.contact.x * 37 + hit.contact.z * 91 + hit.time * 13);
        double length = 0.45 + age * 0.2;
        for (int k = 0; k < 4; k++) {
            var d = GodSlayerGeometry.star(seed, k);
            Vec3 ray = side.scale(d.x()).add(up.scale(d.y()));
            Vec3[] points = {hit.contact, hit.contact.add(ray.scale(length * 0.5)), hit.contact.add(ray.scale(length))};
            strip(pose, out, points, i -> (glow ? 0.14 : 0.07) * (1 - i / 2.0 * 0.8), camera, alpha, glow,
                    WhirlwindRenderer.PALETTE_WHITE);
        }
    }

    /** Whoever was struck in the last few ticks is held: a thin crimson-and-ink ring around the waist. */
    private static void holds(Matrix4f pose, VertexConsumer out, Run run, float now, Vec3 camera, boolean glow) {
        if (!Float.isNaN(run.finishAt) && now >= run.finishAt) return;
        List<Vec3> held = new ArrayList<>();
        for (int i = run.hits.size() - 1; i >= 0 && held.size() < 8; i--) {
            Hit hit = run.hits.get(i);
            if (hit.finishing || now - hit.time > HOLD_TICKS) continue;
            if (held.stream().noneMatch(v -> v.distanceToSqr(hit.contact) < 0.5)) held.add(hit.contact);
        }
        for (int h = 0; h < held.size(); h++) {
            Vec3 waist = held.get(h).add(0, -0.75, 0);
            double spin = now * 0.9 + h;
            for (int arc = 0; arc < 3; arc++) {
                Vec3[] points = new Vec3[9];
                for (int i = 0; i < points.length; i++) {
                    double theta = spin + arc * Math.PI * 2 / 3 + i / 8.0 * 1.6;
                    points[i] = waist.add(Math.cos(theta) * 0.55, 0, Math.sin(theta) * 0.55);
                }
                strip(pose, out, points, i -> (glow ? 0.06 : 0.03) * Math.pow(Math.sin(Math.PI * i / 8.0), 0.35), camera,
                        0.7f, glow, arc == 0 ? WhirlwindRenderer.PALETTE_CRIMSON : WhirlwindRenderer.PALETTE_INK);
            }
        }
    }

    /** The anticipation: in the last ticks before the finish, ink and red lines rush in toward Garou. */
    private static void converge(Matrix4f pose, VertexConsumer out, Run run, float now, Vec3 camera, boolean glow) {
        if (run.beats.isEmpty() || !Float.isNaN(run.finishAt)) return;
        float until = run.start + GarouContent.GOD_SLAYER_FINISHER_AT - now;
        if (until <= 0 || until > CONVERGE_TICKS) return;
        float progress = 1 - until / CONVERGE_TICKS;
        Vec3 centre = run.beats.get(run.beats.size() - 1).origin.add(0, 1.1, 0);
        for (int k = 0; k < 10; k++) {
            double angle = k * Math.PI * 2 / 10 + 0.31;
            Vec3 dir = new Vec3(Math.cos(angle), (k % 3 - 1) * 0.3, Math.sin(angle)).normalize();
            double far = run.radius * (1.1 - 0.75 * progress), near = Math.max(0.5, far - 1.0);
            Vec3 from = centre.add(dir.scale(far)), to = centre.add(dir.scale(near));
            Vec3[] points = {from, from.add(to.subtract(from).scale(0.5)), to};
            strip(pose, out, points, i -> (glow ? 0.06 : 0.032) * (0.3 + i * 0.35), camera, 0.4f + 0.6f * progress, glow,
                    k % 2 == 0 ? WhirlwindRenderer.PALETTE_INK : WhirlwindRenderer.PALETTE_CRIMSON);
        }
    }

    /** The finish landing on a victim: a big white star and a crimson X cut across them. */
    private static void finishingCut(Matrix4f pose, VertexConsumer out, Hit hit, float now, Vec3 camera, boolean glow) {
        float age = now - hit.time;
        if (age < 0 || age > FINISH_LIFE) return;
        float alpha = 1 - age / FINISH_LIFE;
        Vec3 dir = hit.direction;
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir).normalize();
        // seen through the victim's own eyes the mark would sit on the lens and fade: set it toward Garou
        boolean own = hit.contact.distanceTo(camera) < 1.2;
        Vec3 at = own ? hit.contact.subtract(dir.scale(0.9)) : hit.contact;
        double size = own ? 0.55 : 1;  // that close it would fill the screen
        if (age < 3) {
            float flash = 1 - age / 3;
            double length = (1.3 + age * 0.4) * size;
            for (int k = 0; k < 4; k++) {
                double angle = k * Math.PI / 2 + Math.PI / 4;
                Vec3 ray = side.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
                Vec3[] points = {at, at.add(ray.scale(length * 0.5)), at.add(ray.scale(length))};
                strip(pose, out, points, i -> (glow ? 0.2 : 0.1) * (1 - i / 2.0 * 0.85), camera, flash, glow,
                        WhirlwindRenderer.PALETTE_WHITE);
            }
        }
        // the X, slashed across the body (from shoulder height down to the hips)
        Vec3 body = own ? at.add(0, -0.2, 0) : at.add(0, -0.45, 0);
        for (int k = 0; k < 2; k++) {
            Vec3 axis = side.scale(k == 0 ? 1 : -1).add(up.scale(1.4)).normalize();
            Vec3[] points = new Vec3[7];
            for (int i = 0; i < points.length; i++) points[i] = body.add(axis.scale((i / 6.0 - 0.5) * 1.7 * size));
            strip(pose, out, points, i -> (glow ? 0.15 : 0.08) * Math.pow(Math.sin(Math.PI * i / 6.0), 0.35), camera,
                    alpha, glow, WhirlwindRenderer.PALETTE_CRIMSON);
        }
    }

    /** The instant finish: a broken ring racing out, crimson with white edges. */
    private static void finish(Matrix4f pose, VertexConsumer out, Run run, float now, Vec3 camera, boolean glow) {
        if (Float.isNaN(run.finishAt) || run.finishCentre == null) return;
        float age = now - run.finishAt;
        if (age < 0 || age > FINISH_LIFE) return;
        float alpha = 1 - age / FINISH_LIFE;
        // the ring leaves after the instant (at once it would be a cluster of blobs around Garou)
        if (age < 1) return;
        for (int k = 0; k < GodSlayerGeometry.RING_FRAGMENTS; k++) {
            Vec3[] points = new Vec3[9];
            for (int i = 0; i < points.length; i++) {
                var q = GodSlayerGeometry.ring(k, i / 8.0, age, run.radius);
                points[i] = run.finishCentre.add(q.x(), q.y(), q.z());
            }
            strip(pose, out, points, i -> (glow ? 0.16 : 0.09) * Math.pow(Math.sin(Math.PI * i / 8.0), 0.35), camera, alpha,
                    glow, WhirlwindRenderer.PALETTE_CRIMSON);
        }
    }

    private static void strip(Matrix4f pose, VertexConsumer out, Vec3[] points, java.util.function.IntToDoubleFunction width,
                              Vec3 eye, float alpha, boolean glow, float palette) {
        Vec3[] sides = new Vec3[points.length];
        Vec3 previous = null;
        for (int i = 0; i < points.length; i++) {
            Vec3 tangent = points[Math.min(points.length - 1, i + 1)].subtract(points[Math.max(0, i - 1)]);
            Vec3 side = tangent.cross(eye.subtract(points[i])).normalize();
            if (side.lengthSqr() < 1e-6) side = previous == null ? new Vec3(1, 0, 0) : previous;
            if (previous != null && side.dot(previous) < 0) side = side.scale(-1);
            previous = side;
            sides[i] = side.scale(width.applyAsDouble(i));
        }
        for (int i = 0; i < points.length - 1; i++) {
            float a = i / (float) (points.length - 1), b = (i + 1) / (float) (points.length - 1);
            corner(pose, out, points[i].subtract(sides[i]), a, 0, alpha, glow, eye, palette);
            corner(pose, out, points[i].add(sides[i]), a, 1, alpha, glow, eye, palette);
            corner(pose, out, points[i + 1].add(sides[i + 1]), b, 1, alpha, glow, eye, palette);
            corner(pose, out, points[i + 1].subtract(sides[i + 1]), b, 0, alpha, glow, eye, palette);
        }
    }

    /** Fades what passes right by the lens (the struck stand where it all happens). */
    private static void corner(Matrix4f pose, VertexConsumer out, Vec3 p, float u, float v, float alpha, boolean glow,
                               Vec3 eye, float palette) {
        float near = (float) Math.max(0, Math.min(1, (p.distanceTo(eye) - LENS) / (LENS * 2)));
        WhirlwindRenderer.vertex(pose, out, p, u, v, alpha * near, glow, eye, palette);
    }

    private static Vec3 vec(Vector3f v) { return new Vec3(v.x, v.y, v.z); }
}
