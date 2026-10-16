package com.onepunchcrafts.client.render;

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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The Cross Fang Dragon Slayer Fist, drawn with the two arts' own materials: Bang's flowing water
 * (WaterStreamRenderType) on the left arm and Bomb's cutting wind, in crimson (WhirlwindRenderType),
 * on the right. During the flow the water dominates; as the assault speeds up both wind around the
 * torso as a double helix that leans forward along the arms, each blow leaves its own crescent, and
 * at the peak fang-shaped arcs from both sides cross and converge on the impact, which bursts into
 * radial streaks (the flash and the distortion rings come from the post chain's CROSS_FANG impact).
 * Water stays one smooth strand; wind stays sharp fragments.
 */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT)
public final class CrossFangRenderer {
    private static final int FLOW = GarouContent.CROSS_FANG_FLOW_TICKS;
    /** Ticks from the assault's start to the crossing fangs. */
    private static final int TO_FANGS = GarouContent.CROSS_FANG_FINISHER_AT - GarouContent.CROSS_FANG_FLOW_TICKS;
    private static final int FANG_GROWTH = 2, FANG_FADE = 9, HIT_TICKS = CrossFangGeometry.BLOW_TICKS, DEFLECT_TICKS = 8;
    /** The fangs give way to the burst this soon after they meet, so the impact has its own frame. */
    private static final int FANG_HOLD = 2;
    /**
     * Within this distance of whoever looks (the victim stands right where it all lands), marks,
     * fangs and the burst fade out instead of covering the view.
     */
    private static final double LENS = 0.35;

    private static final Map<Integer, Run> RUNS = new HashMap<>();
    private static Object level;
    /** Set while this renderer adds its own impact, so it is not taken for the server's. */
    private static boolean addingLocalImpact;

    private record Mark(float time, boolean water, Vec3 origin, Vec3 direction, int index) {}

    private static final class Run {
        float flowStart = Float.NaN, assaultStart = Float.NaN;
        boolean piercing, impactSeen, localImpact;
        Vec3 impact;
        final List<Mark> hits = new ArrayList<>();
        final List<Mark> deflects = new ArrayList<>();

        float fangsAt() { return Float.isNaN(assaultStart) ? Float.NaN : assaultStart + TO_FANGS; }

        /** The assault's progress, 0 during the flow and 1 at the fangs. */
        float progress(float now) {
            return Float.isNaN(assaultStart) ? 0 : Math.max(0, Math.min(1, (now - assaultStart) / TO_FANGS));
        }

        boolean over(float now) {
            if (!Float.isNaN(assaultStart)) return now > fangsAt() + FANG_FADE + 2;
            return Float.isNaN(flowStart) || now > flowStart + FLOW + 20;
        }
    }

    private CrossFangRenderer() {}

    private static void resetLevel() {
        Object current = Minecraft.getInstance().level;
        if (current != level) { RUNS.clear(); level = current; }
    }

    /** One of the Cross Fang's own VFX events (styles CROSS_FANG_FLOW to CROSS_FANG_DEFLECT). */
    public static void event(int caster, Vec3 origin, Vec3 direction, float scale, int style) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        resetLevel();
        float now = mc.level.getGameTime();
        if (style == GarouVfxPacket.CROSS_FANG_FLOW) {
            if (!RUNS.containsKey(caster) && RUNS.size() >= 32) return;
            Run run = new Run();
            run.flowStart = now;
            RUNS.put(caster, run);
            return;
        }
        Run run = RUNS.computeIfAbsent(caster, ignored -> {
            Run late = new Run();
            late.flowStart = now - FLOW;
            return late;
        });
        Vec3 dir = direction.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : direction.normalize();
        switch (style) {
            case GarouVfxPacket.CROSS_FANG_ASSAULT -> {
                run.assaultStart = now;
                run.piercing = scale > 1.2f;
            }
            case GarouVfxPacket.CROSS_FANG_WATER_HIT, GarouVfxPacket.CROSS_FANG_CUT_HIT -> {
                if (run.hits.size() < 16) run.hits.add(new Mark(now, style == GarouVfxPacket.CROSS_FANG_WATER_HIT,
                        origin, dir, run.hits.size()));
            }
            case GarouVfxPacket.CROSS_FANG_DEFLECT -> {
                if (run.deflects.size() < 8) run.deflects.add(new Mark(now, true, origin, dir, run.deflects.size()));
            }
            default -> { }
        }
    }

    /**
     * The server's CROSS_FANG impact for this caster: the fangs converge on it. Returns true when
     * this renderer already played a local impact for the same blow (a whiff becomes a hit late),
     * so the duplicate is skipped.
     */
    public static boolean impact(int caster, Vec3 origin) {
        if (addingLocalImpact) return false;
        Run run = RUNS.get(caster);
        if (run == null || Float.isNaN(run.assaultStart)) return false;
        run.impact = origin;
        run.impactSeen = true;
        return run.localImpact;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        resetLevel();
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float now = mc.level.getGameTime();
        for (var entry : RUNS.entrySet()) {
            Run run = entry.getValue();
            // no target hit: the fangs still meet in the air, with the impact frame and rings
            if (!Float.isNaN(run.assaultStart) && !run.impactSeen && !run.localImpact && now >= run.fangsAt() + 1) {
                Frame frame = Frame.of(mc.level.getEntity(entry.getKey()), 1);
                if (frame == null) continue;
                run.localImpact = true;
                addingLocalImpact = true;
                try {
                    GarouVfxRenderer.addEffect(entry.getKey(), frame.world(CrossFangGeometry.IMPACT), frame.forward,
                            1.25f, GarouVfxPacket.CROSS_FANG, 18);
                } finally {
                    addingLocalImpact = false;
                }
            }
        }
        RUNS.values().removeIf(run -> run.over(now));
    }

    /** The caster's body frame: feet position, right, up and (horizontal) forward. */
    private record Frame(Vec3 origin, Vec3 right, Vec3 up, Vec3 forward) {
        static Frame of(Entity entity, float partial) {
            if (entity == null) return null;
            float yaw = (float) Math.toRadians(entity.getViewYRot(partial));
            Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
            Vec3 right = new Vec3(-forward.z, 0, forward.x);
            return new Frame(entity.getPosition(partial), right, new Vec3(0, 1, 0), forward);
        }

        Vec3 world(CrossFangGeometry.Point p) {
            return origin.add(right.scale(p.x())).add(up.scale(p.y())).add(forward.scale(p.z()));
        }

        CrossFangGeometry.Point local(Vec3 world) {
            Vec3 d = world.subtract(origin);
            return new CrossFangGeometry.Point(d.dot(right), d.y, d.dot(forward));
        }
    }

    // ---------------------------------------------------------------- arms

    @Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class CrossFangLayers {
        @SubscribeEvent
        public static void attachCrossFangLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                PlayerRenderer renderer = event.getSkin(skin);
                if (renderer != null) renderer.addLayer(new Layer(renderer, event.getContext().getItemInHandRenderer()));
            }
        }
    }

    // Like the water and wind layers: the item-layer base survives player-animation-lib's
    // first-person filter, and this layer draws only the effect, never the item.
    private static final class Layer extends PlayerItemInHandLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, ItemInHandRenderer items) {
            super(parent, items);
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float swing, float amount, float partial, float age, float yaw, float pitch) {
            Run run = RUNS.get(player.getId());
            if (run == null || player.isInvisible() || !WaterStreamRenderType.ready() || !WhirlwindRenderType.ready()) return;
            float now = player.level().getGameTime() + partial;
            float p = run.progress(now);
            float fade = Float.isNaN(run.assaultStart) ? 1
                    : Math.max(0, Math.min(1, 1 - (now - run.fangsAt() - 2) / 6));
            // during the blows the arm effects step back so the striking arm's pose reads
            if (!Float.isNaN(run.assaultStart)) fade *= 0.2f;
            if (fade <= 0) return;
            // the striking arm shows bare around its blow, so its extension reads
            float leftFade = fade * (1 - strikeClear(run, now, true));
            float rightFade = fade * (1 - strikeClear(run, now, false));
            // left arm: the flowing water, full from the start
            stack.pushPose();
            getParentModel().leftArm.translateAndRotate(stack);
            Matrix4f pose = new Matrix4f(stack.last().pose());
            Vec3 eye = vec(new Matrix4f(pose).invert().transformPosition(new Vector3f()));
            for (boolean glow : new boolean[]{false, true}) {
                VertexConsumer out = buffers.getBuffer(WaterStreamRenderType.materialType(glow));
                for (int strand = 0; strand < 2; strand++) {
                    int s = strand;
                    WaterStreamRenderer.ribbon(pose, out, t -> {
                        var q = WaterStreamGeometry.sample(now, 1, s, t, true);
                        return new Vec3(q.x(), q.y(), q.z());
                    }, eye, glow ? 0.19 : 0.08, leftFade, glow, 36);
                }
            }
            stack.popPose();
            // right arm: the crimson wind, faint while flowing, spinning faster as the assault speeds up
            stack.pushPose();
            getParentModel().rightArm.translateAndRotate(stack);
            pose = new Matrix4f(stack.last().pose());
            eye = vec(new Matrix4f(pose).invert().transformPosition(new Vector3f()));
            float wind = (0.35f + 0.65f * (Float.isNaN(run.assaultStart) ? 0 : 1)) * rightFade;
            double spinTime = now * (1 + 1.5 * p);
            for (boolean glow : new boolean[]{false, true}) {
                VertexConsumer out = buffers.getBuffer(WhirlwindRenderType.materialType(glow));
                for (int strand = 0; strand < 3; strand++) {
                    Vec3[] points = new Vec3[33];
                    for (int i = 0; i < points.length; i++) {
                        var q = WhirlwindGeometry.armSample(spinTime, 0, strand, i / 32.0);
                        points[i] = new Vec3(q.x(), q.y(), q.z());
                    }
                    WhirlwindRenderer.blade(pose, out, points, eye, glow ? 0.09 : 0.05, wind, glow, true);
                }
            }
            stack.popPose();
            if (buffers instanceof MultiBufferSource.BufferSource source) endBatches(source);
        }
    }

    // ---------------------------------------------------------------- world

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || RUNS.isEmpty()
                || !WaterStreamRenderType.ready() || !WhirlwindRenderType.ready()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = event.getPartialTick();
        float now = mc.level.getGameTime() + partial;
        Vec3 camera = event.getCamera().getPosition();
        var stack = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        stack.pushPose();
        stack.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f pose = new Matrix4f(stack.last().pose());
        for (var entry : RUNS.entrySet()) {
            Run run = entry.getValue();
            Frame frame = Frame.of(mc.level.getEntity(entry.getKey()), partial);
            if (frame == null || frame.origin.distanceToSqr(camera) > 128 * 128) continue;
            helix(pose, buffers, run, frame, now, camera);
            for (Mark hit : run.hits) blow(pose, buffers, hit, now, camera);
            for (Mark deflect : run.deflects) deflect(pose, buffers, deflect, frame, now, camera);
            fangs(pose, buffers, run, frame, now, camera);
        }
        stack.popPose();
        endBatches(buffers);
    }

    /** 1 while an arm is striking (from the tick before its blow to the tick after), else 0. */
    private static float strikeClear(Run run, float now, boolean water) {
        for (Mark hit : run.hits)
            if (hit.water == water && now >= hit.time - 1 && now <= hit.time + 1.5f) return 1;
        return 0;
    }

    /** The double helix: smooth water and fragmented crimson wind, half a turn apart, with afterimages. */
    private static void helix(Matrix4f pose, MultiBufferSource buffers, Run run, Frame frame, float now, Vec3 camera) {
        float t = now - run.flowStart;
        float p = run.progress(now);
        float fade = Float.isNaN(run.assaultStart) ? Math.min(1, t / 3)
                : Math.max(0, Math.min(1, 1 - (now - run.fangsAt()) / 4));
        if (fade <= 0) return;
        // during the blows the helix steps back so each blow's pose and crescent read; it swells as
        // the styles converge in the wind-up to the fangs
        float swell = Float.isNaN(run.assaultStart) ? 1 : 0.4f + 0.6f * smooth((p - 0.75f) / 0.2f);
        float waterAlpha = 0.75f * fade * swell;
        float windAlpha = (Float.isNaN(run.assaultStart) ? 0.3f : 0.95f) * fade * swell;
        for (boolean glow : new boolean[]{false, true}) {
            WaterStreamRenderer.ribbon(pose, buffers.getBuffer(WaterStreamRenderType.materialType(glow)),
                    s -> frame.world(CrossFangGeometry.helix(t, p, 0, s)), camera,
                    glow ? 0.2 : 0.085, waterAlpha, glow, 56,
                    s -> nearFade(frame.world(CrossFangGeometry.helix(t, p, 0, s)), camera));
            // afterimages: the wind's earlier turns linger briefly
            for (int echo = 0; echo < 3; echo++) {
                float echoT = t - echo * 1.4f;
                float alpha = windAlpha * (echo == 0 ? 1 : echo == 1 ? 0.35f : 0.15f);
                windStrand(pose, buffers.getBuffer(WhirlwindRenderType.materialType(glow)), frame, echoT, p,
                        camera, glow ? 0.2 : 0.11, alpha, glow);
            }
        }
    }

    private static void windStrand(Matrix4f pose, VertexConsumer out, Frame frame, float t, float p, Vec3 camera,
                                   double width, float alpha, boolean glow) {
        List<Vec3> piece = new ArrayList<>();
        int samples = 72;
        for (int i = 0; i <= samples; i++) {
            double s = i / (double) samples;
            if (CrossFangGeometry.windPiece(t, s)) piece.add(frame.world(CrossFangGeometry.helix(t, p, 1, s)));
            else if (!piece.isEmpty()) {
                if (piece.size() >= 3) WhirlwindRenderer.blade(pose, out, piece.toArray(Vec3[]::new), camera, width, alpha, glow, true);
                piece.clear();
            }
        }
        if (piece.size() >= 3) WhirlwindRenderer.blade(pose, out, piece.toArray(Vec3[]::new), camera, width, alpha, glow, true);
    }

    /** A blow of the assault: a short crescent across its direction, water or crimson wind. */
    private static void blow(Matrix4f pose, MultiBufferSource buffers, Mark hit, float now, Vec3 camera) {
        float age = now - hit.time;
        if (age < 0 || age > HIT_TICKS) return;
        float fade = 1 - age / HIT_TICKS;
        Vec3 dir = hit.direction;
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir).normalize();
        Vec3[] points = new Vec3[25];
        for (int i = 0; i < points.length; i++) {
            var q = CrossFangGeometry.blow(hit.index, age, i / (points.length - 1.0));
            points[i] = hit.origin.add(side.scale(q.x())).add(up.scale(q.y())).add(dir.scale(q.z()));
        }
        for (boolean glow : new boolean[]{false, true}) {
            if (hit.water) strip(pose, buffers.getBuffer(WaterStreamRenderType.materialType(glow)), points,
                    i -> (glow ? 0.2 : 0.1) * Math.sin(Math.PI * i / (points.length - 1)), camera, fade, glow, false, LENS);
            else strip(pose, buffers.getBuffer(WhirlwindRenderType.materialType(glow)), points,
                    i -> (glow ? 0.08 : 0.045) * Math.pow(Math.sin(Math.PI * i / (points.length - 1)), 0.45), camera, fade, glow, true, LENS);
        }
    }

    /** The flow letting a blow slide off: a sweep of water across the side it came from. */
    private static void deflect(Matrix4f pose, MultiBufferSource buffers, Mark mark, Frame frame, float now, Vec3 camera) {
        float age = now - mark.time;
        if (age < 0 || age > DEFLECT_TICKS) return;
        float fade = 1 - age / DEFLECT_TICKS;
        Vec3 dir = mark.direction;
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? frame.right : side.normalize();
        Vec3 centre = mark.origin.add(dir.scale(0.55));
        double sweep = Math.min(1, age / 3) * 3.4;
        Vec3[] points = new Vec3[33];
        for (int i = 0; i < points.length; i++) {
            double theta = -1.7 + sweep * i / (points.length - 1);
            points[i] = centre.add(side.scale(Math.sin(theta) * 0.75)).add(0, Math.cos(theta) * 0.35 - 0.2, 0)
                    .add(dir.scale(Math.cos(theta) * 0.25));
        }
        for (boolean glow : new boolean[]{false, true})
            strip(pose, buffers.getBuffer(WaterStreamRenderType.materialType(glow)), points,
                    i -> (glow ? 0.2 : 0.09) * Math.sin(Math.PI * i / (points.length - 1)), camera, fade, glow, false);
    }

    /** The peak: fangs from both sides cross and converge on the impact, which bursts into radial streaks. */
    private static void fangs(Matrix4f pose, MultiBufferSource buffers, Run run, Frame frame, float now, Vec3 camera) {
        float age = now - run.fangsAt();
        if (Float.isNaN(age) || age < -FANG_GROWTH || age > FANG_FADE) return;
        CrossFangGeometry.Point impact = run.impact != null ? frame.local(run.impact) : CrossFangGeometry.IMPACT;
        float head = Math.max(0, Math.min(1, (age + FANG_GROWTH) / FANG_GROWTH));
        float tail = Math.max(0, head - 0.8f);
        float fade = age <= 0 ? 1 : Math.max(0, 1 - age / FANG_HOLD);
        float boost = run.piercing ? 1.35f : 1;
        for (int k = 0; k < CrossFangGeometry.FANGS; k++) {
            boolean water = k < 2;
            Vec3[] points = new Vec3[25];
            double[] widths = new double[points.length];
            for (int i = 0; i < points.length; i++) {
                double t = tail + (head - tail) * i / (points.length - 1);
                points[i] = frame.world(CrossFangGeometry.fang(k, t, impact));
                widths[i] = CrossFangGeometry.fangWidth(t) * boost;
            }
            for (boolean glow : new boolean[]{false, true}) {
                VertexConsumer out = buffers.getBuffer(water ? WaterStreamRenderType.materialType(glow)
                        : WhirlwindRenderType.materialType(glow));
                // only the fangs' meeting point, at the victim's face, clears; their crossing arms stay
                if (fade > 0) strip(pose, out, points, i -> widths[i] * (glow ? 2.0 : 1) * (water ? 0.7 : 1.15),
                        camera, fade, glow, !water, 0.5);
            }
        }
        if (age < 0) return;
        // the burst, its own frame: long streaks thrown outward and a ring of water racing out
        Vec3 centre = frame.world(impact);
        float burst = Math.max(0, 1 - age / FANG_FADE);
        for (int k = 0; k < CrossFangGeometry.STREAKS; k++) {
            var d = CrossFangGeometry.streak(k);
            Vec3 dir = frame.right.scale(d.x()).add(frame.up.scale(d.y())).add(frame.forward.scale(d.z())).normalize();
            Vec3 from = centre.add(dir.scale(0.3 + age * 0.25));
            Vec3 to = centre.add(dir.scale((1.0 + age * 0.35) * boost));
            Vec3[] points = new Vec3[9];
            for (int i = 0; i < points.length; i++) points[i] = from.add(to.subtract(from).scale(i / 8.0));
            for (boolean glow : new boolean[]{false, true})
                strip(pose, buffers.getBuffer(WhirlwindRenderType.materialType(glow)), points,
                        i -> (glow ? 0.16 : 0.08) * Math.pow(Math.sin(Math.PI * i / 8.0), 0.45), camera, burst, glow,
                        k % 2 == 0, LENS);
        }
        Vec3[] ring = new Vec3[41];
        double radius = (0.3 + age * 0.3) * boost;
        for (int i = 0; i < ring.length; i++) {
            double a = Math.PI * 2 * i / (ring.length - 1);
            ring[i] = centre.add(frame.right.scale(Math.cos(a) * radius)).add(frame.up.scale(Math.sin(a) * radius));
        }
        for (boolean glow : new boolean[]{false, true})
            strip(pose, buffers.getBuffer(WaterStreamRenderType.materialType(glow)), ring, i -> glow ? 0.16 : 0.07,
                    camera, burst * 0.9f, glow, false, 3 * LENS);
    }

    /** A strip whose half-width varies along it; the palette follows the material (water, or wind crimson). */
    private static void strip(Matrix4f pose, VertexConsumer out, Vec3[] points, java.util.function.IntToDoubleFunction width,
                              Vec3 eye, float alpha, boolean glow, boolean wind) {
        strip(pose, out, points, width, eye, alpha, glow, wind, 0.3);
    }

    /** `near`: distance from the lens under which water fades out (blow marks, seen by their victim, keep it small). */
    private static void strip(Matrix4f pose, VertexConsumer out, Vec3[] points, java.util.function.IntToDoubleFunction width,
                              Vec3 eye, float alpha, boolean glow, boolean wind, double near) {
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
            corner(pose, out, points[i].subtract(sides[i]), a, 0, alpha, glow, wind, eye, near);
            corner(pose, out, points[i].add(sides[i]), a, 1, alpha, glow, wind, eye, near);
            corner(pose, out, points[i + 1].add(sides[i + 1]), b, 1, alpha, glow, wind, eye, near);
            corner(pose, out, points[i + 1].subtract(sides[i + 1]), b, 0, alpha, glow, wind, eye, near);
        }
    }

    private static void corner(Matrix4f pose, VertexConsumer out, Vec3 p, float u, float v, float alpha,
                               boolean glow, boolean wind, Vec3 eye, double near) {
        float fade = (float) Math.max(0, Math.min(1, (p.distanceTo(eye) - near) / (near * 2)));
        if (wind) {
            WhirlwindRenderer.vertex(pose, out, p, u, v, alpha * fade, glow, eye, true);
            return;
        }
        out.vertex(pose, (float) p.x, (float) p.y, (float) p.z).color(glow ? 1f : 0f, 1f, 1f, alpha * fade)
                .uv(u, v).endVertex();
    }

    /** Fades what passes right by the lens, so the caster's own view is not smothered. */
    private static double nearFade(Vec3 point, Vec3 eye) {
        return Math.max(0, Math.min(1, (point.distanceTo(eye) - 0.3) / 0.6));
    }

    private static void endBatches(MultiBufferSource.BufferSource source) {
        source.endBatch(WaterStreamRenderType.materialType(false));
        source.endBatch(WaterStreamRenderType.materialType(true));
        source.endBatch(WhirlwindRenderType.materialType(false));
        source.endBatch(WhirlwindRenderType.materialType(true));
    }

    private static Vec3 vec(Vector3f v) { return new Vec3(v.x, v.y, v.z); }

    private static float smooth(float x) {
        float t = Math.max(0, Math.min(1, x));
        return t * t * (3 - 2 * t);
    }
}
