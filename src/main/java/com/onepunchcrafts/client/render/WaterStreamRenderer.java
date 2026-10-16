package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.DoubleFunction;

/** Posed-arm ribbons and short world-space wrist histories; no screen-space aura or particle spam. */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT)
public final class WaterStreamRenderer {
    private static final Map<Integer, Run> RUNS = new HashMap<>();
    private static Object level;
    private static final int FLOW_HOLD_TICKS = 40;
    private static final int FLOW_FADE_TICKS = 8;
    private static final int TRAIL_TICKS = 12;
    private static final int MAX_HAND_SAMPLES = 40;
    private record Sample(Vec3 point, float time) {}
    private static final class Run {
        float until, attackUntil, movementUntil;
        boolean attack;
        final Map<Integer, ArrayDeque<Sample>> hands = new HashMap<>();
    }
    private WaterStreamRenderer() {}

    public static void start(int caster, int ticks, boolean attack) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        resetLevel();
        if (!RUNS.containsKey(caster) && RUNS.size() >= 64) return;
        Run run = RUNS.computeIfAbsent(caster, ignored -> new Run());
        float now = mc.level.getGameTime();
        int duration = Math.max(1, Math.min(40, ticks));
        // Refresh a single flow window; rapid inputs never stack extra lifetime or geometry.
        run.until = Math.max(run.until, now + Math.max(FLOW_HOLD_TICKS, duration));
        run.movementUntil = Math.max(run.movementUntil, now + duration);
        if (attack) run.attackUntil = Math.max(run.attackUntil, now + duration);
    }

    private static void resetLevel() {
        Object current = Minecraft.getInstance().level;
        if (current != level) { RUNS.clear(); level = current; }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        resetLevel();
        var mc = Minecraft.getInstance();
        if (mc.level != null) RUNS.entrySet().removeIf(e -> mc.level.getGameTime() > e.getValue().until + FLOW_FADE_TICKS);
    }

    @Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class WaterStreamLayers {
        @SubscribeEvent
        public static void attachWaterStreamLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                PlayerRenderer renderer = event.getSkin(skin);
                if (renderer != null) renderer.addLayer(new Layer(renderer, event.getContext().getItemInHandRenderer()));
            }
        }
    }

    // Player-animation-lib retains only PlayerItemInHandLayer during THIRD_PERSON_MODEL's
    // first-person pass. This effect-only adapter survives that filter without rendering items twice.
    private static final class Layer extends PlayerItemInHandLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, ItemInHandRenderer items) {
            super(parent, items);
        }
        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float swing, float amount, float partial, float age, float yaw, float pitch) {
            if (player.isInvisible()) return;
            drawArm(stack, buffers, player, getParentModel().rightArm, 0, partial, false);
            drawArm(stack, buffers, player, getParentModel().leftArm, 1, partial, false);
        }
    }

    @SubscribeEvent
    public static void firstPerson(RenderArmEvent event) {
        var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(event.getPlayer());
        if (!(renderer instanceof PlayerRenderer playerRenderer)) return;
        boolean left = event.getArm() == HumanoidArm.LEFT;
        // Vanilla renders the empty first-person arm with a neutral local model pose.
        ModelPart original = left ? playerRenderer.getModel().leftArm : playerRenderer.getModel().rightArm;
        ModelPart arm = new ModelPart(java.util.List.of(), java.util.Map.of());
        arm.x = original.x; arm.y = original.y; arm.z = original.z;
        drawArm(event.getPoseStack(), event.getMultiBufferSource(), event.getPlayer(), arm,
                left ? 1 : 0, Minecraft.getInstance().getFrameTime(), true);
    }

    private static void drawArm(PoseStack stack, MultiBufferSource buffers, AbstractClientPlayer player,
                                ModelPart arm, int hand, float partial, boolean firstPerson) {
        Run run = RUNS.get(player.getId());
        var mc = Minecraft.getInstance();
        if (run == null || mc.level == null || !WaterStreamRenderType.ready()) return;
        float now = mc.level.getGameTime() + partial;
        run.attack = now < run.attackUntil;
        float strength = Math.max(0, Math.min(1, (run.until - now + FLOW_FADE_TICKS) / FLOW_FADE_TICKS));
        if (strength <= 0) return;
        stack.pushPose();
        arm.translateAndRotate(stack);
        Matrix4f pose = new Matrix4f(stack.last().pose());
        Matrix4f inverse = new Matrix4f(pose).invert();
        Vec3 eye = vec(inverse.transformPosition(new Vector3f()));
        for (boolean glow : new boolean[]{false, true}) {
            VertexConsumer out = buffers.getBuffer(WaterStreamRenderType.materialType(glow));
            for (int ribbon = 0; ribbon < 2; ribbon++) {
                int strand = ribbon;
                ribbon(pose, out, t -> {
                    var p = WaterStreamGeometry.sample(now, hand, strand, t, run.attack);
                    return new Vec3(p.x(), p.y(), p.z());
                }, eye, (glow ? 0.16 : 0.065) * (run.attack ? 1.25 : 1), strength, glow, 36);
            }
        }
        // The animated first-person body uses the world projection too. Vanilla viewmodel
        // arms have a different FOV, so they never contribute samples to the world history.
        if (!firstPerson && now < run.movementUntil) {
            Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
            Matrix3f invView = new Matrix3f(RenderSystem.getInverseViewRotationMatrix());
            Vector3f wrist = pose.transformPosition(new Vector3f(0, 0.7f, 0));
            Vec3 world = vec(invView.transform(wrist)).add(camera);
            var history = run.hands.computeIfAbsent(hand, ignored -> new ArrayDeque<>());
            if (history.isEmpty() || now - history.getLast().time >= 0.3f) {
                if (!history.isEmpty() && history.getLast().point.distanceToSqr(world) > 16) history.clear();
                history.addLast(new Sample(world, now));
            }
            prune(history, now);
        }
        stack.popPose();
        if (buffers instanceof MultiBufferSource.BufferSource source) {
            source.endBatch(WaterStreamRenderType.materialType(false));
            source.endBatch(WaterStreamRenderType.materialType(true));
        }
    }

    private static void prune(ArrayDeque<Sample> history, float now) {
        while (history.size() > MAX_HAND_SAMPLES || !history.isEmpty() && now - history.getFirst().time > TRAIL_TICKS)
            history.removeFirst();
    }

    /** Residual water stays in the world after the hand, animation or body leaves the view. */
    @SubscribeEvent
    public static void trails(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || RUNS.isEmpty()) return;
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
            for (var history : run.hands.values()) {
                prune(history, now);
                if (history.size() < 3) continue;
                Sample[] samples = history.toArray(Sample[]::new);
                Vec3[] points = java.util.Arrays.stream(samples).map(Sample::point).toArray(Vec3[]::new);
                // Smooth the residual stream while keeping its endpoints attached to the recorded path.
                for (int pass = 0; pass < 2; pass++) {
                    Vec3[] previous = points.clone();
                    for (int i = 1; i < points.length - 1; i++)
                        points[i] = previous[i - 1].add(previous[i].scale(2)).add(previous[i + 1]).scale(0.25);
                }
                double length = 0;
                for (int i = 1; i < points.length; i++) length += points[i].distanceTo(points[i - 1]);
                if (length < 0.12 || points[points.length - 1].distanceToSqr(camera) > 128 * 128) continue;
                DoubleFunction<Vec3> path = t -> {
                    Vec3 point = curve(points, t);
                    double age = now - interpolateTime(samples, t);
                    Vec3 tangent = curve(points, Math.min(1, t + 0.02)).subtract(curve(points, Math.max(0, t - 0.02)));
                    Vec3 curl = tangent.cross(new Vec3(0, 1, 0)).normalize();
                    return point.add(curl.scale(WaterStreamGeometry.residualCurl(age, t)));
                };
                java.util.function.DoubleUnaryOperator alpha = t -> {
                    double age = now - interpolateTime(samples, t);
                    double distance = path.apply(t).distanceTo(camera);
                    return Math.max(0, 1 - age / TRAIL_TICKS) * Math.max(0, Math.min(1, (distance - 0.2) / 0.4));
                };
                for (boolean glow : new boolean[]{false, true}) {
                    ribbon(pose, buffers.getBuffer(WaterStreamRenderType.materialType(glow)), path, camera,
                            glow ? 0.48 : 0.26, 0.85f, glow, Math.min(72, points.length * 3), alpha);
                }
            }
        }
        stack.popPose();
        buffers.endBatch(WaterStreamRenderType.materialType(false));
        buffers.endBatch(WaterStreamRenderType.materialType(true));
    }

    private static float interpolateTime(Sample[] samples, double t) {
        double index = Math.max(0, Math.min(1, t)) * (samples.length - 1);
        int i = Math.min(samples.length - 2, (int) index);
        return (float) (samples[i].time + (samples[i + 1].time - samples[i].time) * (index - i));
    }

    private static Vec3 curve(Vec3[] points, double t) {
        double position = Math.min(0.999999, Math.max(0, t)) * (points.length - 1);
        int i = (int) position;
        double f = position - i, f2 = f * f, f3 = f2 * f;
        Vec3 a = points[Math.max(0, i - 1)], b = points[i];
        Vec3 c = points[Math.min(points.length - 1, i + 1)], d = points[Math.min(points.length - 1, i + 2)];
        return b.scale(2).add(c.subtract(a).scale(f))
                .add(a.scale(2).subtract(b.scale(5)).add(c.scale(4)).subtract(d).scale(f2))
                .add(a.scale(-1).add(b.scale(3)).subtract(c.scale(3)).add(d).scale(f3)).scale(0.5);
    }

    static void ribbon(Matrix4f pose, VertexConsumer out, DoubleFunction<Vec3> path, Vec3 eye,
                               double width, float opacity, boolean glow, int segments) {
        ribbon(pose, out, path, eye, width, opacity, glow, segments, t -> 1.0);
    }

    static void ribbon(Matrix4f pose, VertexConsumer out, DoubleFunction<Vec3> path, Vec3 eye,
                               double width, float opacity, boolean glow, int segments,
                               java.util.function.DoubleUnaryOperator fade) {
        Vec3[] positions = new Vec3[segments + 1];
        Vec3[] edges = new Vec3[segments + 1];
        float[] alphas = new float[segments + 1];
        for (int i = 0; i <= segments; i++) positions[i] = path.apply(i / (double) segments);
        Vec3 previousSide = null;
        for (int i = 0; i <= segments; i++) {
            double t = i / (double) segments;
            Vec3 tangent = positions[Math.min(segments, i + 1)].subtract(positions[Math.max(0, i - 1)]);
            Vec3 side = tangent.cross(eye.subtract(positions[i])).normalize();
            if (side.lengthSqr() < 0.001) side = previousSide == null ? new Vec3(1, 0, 0) : previousSide;
            if (previousSide != null && side.dot(previousSide) < 0) side = side.scale(-1);
            previousSide = side;
            edges[i] = side.scale(width * Math.pow(Math.sin(t * Math.PI), 0.7));
            alphas[i] = opacity * (float) fade.applyAsDouble(t);
        }
        for (int i = 0; i < segments; i++) {
            double a = i / (double) segments, b = (i + 1) / (double) segments;
            vertex(pose, out, positions[i].subtract(edges[i]), a, 0, alphas[i], glow);
            vertex(pose, out, positions[i].add(edges[i]), a, 1, alphas[i], glow);
            vertex(pose, out, positions[i + 1].add(edges[i + 1]), b, 1, alphas[i + 1], glow);
            vertex(pose, out, positions[i + 1].subtract(edges[i + 1]), b, 0, alphas[i + 1], glow);
        }
    }

    private static void vertex(Matrix4f pose, VertexConsumer out, Vec3 p, double u, float v, float alpha, boolean glow) {
        out.vertex(pose, (float) p.x, (float) p.y, (float) p.z)
                .color(glow ? 1f : 0f, 1f, 1f, alpha).uv((float) u, v).endVertex();
    }
    private static Vec3 vec(Vector3f v) { return new Vec3(v.x, v.y, v.z); }
}
