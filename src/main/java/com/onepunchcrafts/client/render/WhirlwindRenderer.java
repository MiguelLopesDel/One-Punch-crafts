package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** Short, intersecting cuts start at posed wrists and persist independently of body visibility. */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT)
public final class WhirlwindRenderer {
    private static final Map<Integer, Hands> HANDS = new HashMap<>();
    private static final ArrayList<Cut> CUTS = new ArrayList<>();
    private static Object level;
    private static final class Hands { Vec3 right, left; float until; }
    private static final class Cut {
        int caster;
        Vec3 origin, direction;
        double range, roll;
        float started;
        boolean attached;
    }
    private WhirlwindRenderer() {}

    private static void reset() {
        Object current = Minecraft.getInstance().level;
        if (current != level) { HANDS.clear(); CUTS.clear(); level = current; }
    }

    public static void start(int caster, int duration) {
        reset();
        var mc = Minecraft.getInstance();
        if (mc.level == null || !HANDS.containsKey(caster) && HANDS.size() >= 64) return;
        Hands hands = HANDS.computeIfAbsent(caster, ignored -> new Hands());
        hands.until = Math.max(hands.until, mc.level.getGameTime() + Math.min(20, duration));
    }

    public static void cut(int caster, Vec3 origin, Vec3 direction, float range, int style) {
        start(caster, 5);
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (CUTS.size() >= 128) CUTS.remove(0);
        Cut cut = new Cut();
        cut.caster = caster; cut.origin = origin; cut.direction = direction.normalize();
        cut.range = Math.max(1, Math.min(6, range)); cut.started = mc.level.getGameTime();
        cut.roll = style == GarouVfxPacket.WIND_SLASH_LEFT ? -50 : style == GarouVfxPacket.WIND_SLASH_RIGHT ? 50 : 0;
        CUTS.add(cut);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        reset();
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float now = mc.level.getGameTime();
        HANDS.entrySet().removeIf(e -> now > e.getValue().until + 5);
        CUTS.removeIf(c -> now - c.started > 4);
    }

    @Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class WhirlwindLayers {
        @SubscribeEvent public static void add(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                PlayerRenderer renderer = event.getSkin(skin);
                if (renderer != null) renderer.addLayer(new Layer(renderer, event.getContext().getItemInHandRenderer()));
            }
        }
    }

    // The item-layer base deliberately survives player-animation-lib's first-person layer filter.
    private static final class Layer extends PlayerItemInHandLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, ItemInHandRenderer items) { super(parent, items); }
        @Override public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                                     float swing, float amount, float partial, float age, float yaw, float pitch) {
            Hands hands = HANDS.get(player.getId());
            if (hands == null || player.isInvisible()) return;
            hands.right = wrist(stack, getParentModel().rightArm);
            hands.left = wrist(stack, getParentModel().leftArm);
            float now = player.level().getGameTime() + partial;
            if (now < hands.until + 2 && WhirlwindRenderType.ready()) {
                armCuts(stack, buffers, getParentModel().rightArm, now, 0, hands.until);
                armCuts(stack, buffers, getParentModel().leftArm, now, 1, hands.until);
            }
        }
    }

    private static void armCuts(PoseStack stack, MultiBufferSource buffers, ModelPart arm,
                                float now, int hand, float until) {
        stack.pushPose(); arm.translateAndRotate(stack);
        Matrix4f pose = new Matrix4f(stack.last().pose());
        Vector3f camera = new Matrix4f(pose).invert().transformPosition(new Vector3f());
        Vec3 eye = new Vec3(camera.x, camera.y, camera.z);
        float fade = Math.max(0, Math.min(0.85f, (until + 2 - now) / 2));
        for (boolean glow : new boolean[]{false, true}) {
            for (int strand = 0; strand < 3; strand++) {
                Vec3[] points = new Vec3[33];
                for (int i = 0; i < points.length; i++) {
                    var p = WhirlwindGeometry.armSample(now, hand, strand, i / 32.0);
                    points[i] = new Vec3(p.x(), p.y(), p.z());
                }
                blade(pose, buffers.getBuffer(WhirlwindRenderType.materialType(glow)), points, eye,
                        glow ? 0.045 : 0.022, fade, glow);
            }
        }
        stack.popPose();
        if (buffers instanceof MultiBufferSource.BufferSource source) {
            source.endBatch(WhirlwindRenderType.materialType(false));
            source.endBatch(WhirlwindRenderType.materialType(true));
        }
    }

    private static Vec3 wrist(PoseStack stack, ModelPart arm) {
        stack.pushPose(); arm.translateAndRotate(stack);
        Vector3f point = stack.last().pose().transformPosition(new Vector3f(0, 0.7f, 0));
        new Matrix3f(RenderSystem.getInverseViewRotationMatrix()).transform(point);
        stack.popPose();
        return new Vec3(point.x, point.y, point.z).add(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || CUTS.isEmpty() || !WhirlwindRenderType.ready()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float now = mc.level.getGameTime() + event.getPartialTick();
        Vec3 camera = event.getCamera().getPosition();
        var stack = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        stack.pushPose(); stack.translate(-camera.x, -camera.y, -camera.z);
        Matrix4f pose = new Matrix4f(stack.last().pose());
        for (Cut cut : CUTS) {
            float age = now - cut.started;
            if (age < 0 || age >= 4) continue;
            if (!cut.attached) {
                Hands hands = HANDS.get(cut.caster);
                Vec3 wrist = hands == null ? null : cut.roll > 1 ? hands.left : hands.right;
                if (wrist != null && wrist.distanceToSqr(cut.origin) < 9) cut.origin = wrist;
                cut.attached = true;
            }
            if (cut.origin.distanceToSqr(camera) > 128 * 128) continue;
            Vec3 right = cut.direction.cross(new Vec3(0, 1, 0)).normalize();
            if (right.lengthSqr() < 1e-6) right = new Vec3(1, 0, 0);
            Vec3 up = right.cross(cut.direction).normalize();
            for (boolean glow : new boolean[]{false, true}) {
                VertexConsumer out = buffers.getBuffer(WhirlwindRenderType.materialType(glow));
                // Secondary echoes are detached fragments, not long liquid ribbons.
                for (int echo = 0; echo < 2; echo++) {
                    float echoAge = age - echo * 0.65f;
                    if (echoAge < 0) continue;
                    float fade = (1 - age / 4) * (echo == 0 ? 1 : 0.22f);
                    Vec3[] points = new Vec3[49];
                    for (int i = 0; i <= 48; i++) {
                        var p = WhirlwindGeometry.sample(echoAge, cut.range, cut.roll, i / 48.0);
                        points[i] = cut.origin.add(right.scale(p.x())).add(up.scale(p.y())).add(cut.direction.scale(p.z()));
                    }
                    blade(pose, out, points, camera, glow ? 0.10 : 0.055, fade, glow);
                }
            }
        }
        stack.popPose();
        buffers.endBatch(WhirlwindRenderType.materialType(false));
        buffers.endBatch(WhirlwindRenderType.materialType(true));
    }

    private static void blade(Matrix4f pose, VertexConsumer out, Vec3[] points, Vec3 eye, double width, float fade, boolean glow) {
        blade(pose, out, points, eye, width, fade, glow, false);
    }

    /** A tapered cutting strip through `points`; `crimson` switches the shader to the Cross Fang's palette. */
    static void blade(Matrix4f pose, VertexConsumer out, Vec3[] points, Vec3 eye, double width, float fade,
                      boolean glow, boolean crimson) {
        Vec3[] sides = new Vec3[points.length];
        Vec3 previous = null;
        for (int i = 0; i < points.length; i++) {
            Vec3 side = points[Math.min(points.length - 1, i + 1)].subtract(points[Math.max(0, i - 1)])
                    .cross(eye.subtract(points[i])).normalize();
            if (side.lengthSqr() < 1e-6) side = previous == null ? new Vec3(1, 0, 0) : previous;
            if (previous != null && side.dot(previous) < 0) side = side.scale(-1);
            previous = side;
            sides[i] = side.scale(width * Math.pow(Math.sin(i * Math.PI / (points.length - 1)), 0.45));
        }
        for (int i = 0; i < points.length - 1; i++) {
            float a = i / (float) (points.length - 1), b = (i + 1) / (float) (points.length - 1);
            vertex(pose, out, points[i].subtract(sides[i]), a, 0, fade, glow, eye, crimson);
            vertex(pose, out, points[i].add(sides[i]), a, 1, fade, glow, eye, crimson);
            vertex(pose, out, points[i + 1].add(sides[i + 1]), b, 1, fade, glow, eye, crimson);
            vertex(pose, out, points[i + 1].subtract(sides[i + 1]), b, 0, fade, glow, eye, crimson);
        }
    }
    static void vertex(Matrix4f pose, VertexConsumer out, Vec3 p, float u, float v, float fade, boolean glow, Vec3 eye,
                       boolean crimson) {
        vertex(pose, out, p, u, v, fade, glow, eye, crimson ? PALETTE_CRIMSON : PALETTE_BLUE);
    }

    /** Palettes of the cutting material, passed in the vertex colour's blue channel (see whirlwind_cut.fsh). */
    static final float PALETTE_BLUE = 1f, PALETTE_WHITE = 0.75f, PALETTE_INK = 0.5f, PALETTE_CRIMSON = 0f;

    static void vertex(Matrix4f pose, VertexConsumer out, Vec3 p, float u, float v, float fade, boolean glow, Vec3 eye,
                       float palette) {
        float nearFade = (float) Math.max(0, Math.min(1, (p.distanceTo(eye) - 0.15) / 0.3));
        out.vertex(pose, (float) p.x, (float) p.y, (float) p.z).color(glow ? 1f : 0f, fade, palette, fade * nearFade)
                .uv(u, v).endVertex();
    }
}
