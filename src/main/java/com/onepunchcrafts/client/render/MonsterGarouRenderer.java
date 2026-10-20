package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.onepunchcrafts.network.packet.GarouMonsterizationPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.mojang.math.Axis;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Lit, depth-tested physical shell, articulated wings and extra hands attached to the posed body. */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT)
public final class MonsterGarouRenderer {
    private record State(int stage, int progress, long flurryAt, long guardedJabAt, boolean guarding, long received) {}
    private static final Map<UUID, State> STATES = new HashMap<>();
    private static Object level;
    private static final java.util.Set<PlayerRenderer> ATTACHED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static final List<List<MonsterGarouMesh.Part>> MODELS = java.util.stream.IntStream.rangeClosed(0, 4)
            .mapToObj(MonsterGarouMesh::build).toList();
    private static final List<MonsterGarouMesh.Part> COSMIC_MODEL = MonsterGarouMesh.buildCosmic();
    private MonsterGarouRenderer() {}
    private static boolean cosmic(AbstractClientPlayer player) {
        return player == Minecraft.getInstance().player
                ? com.onepunchcrafts.util.HelpUtility.getSkillData(player).getPowerState().tags().contains(com.onepunchcrafts.content.GarouContent.TAG_COSMIC)
                : GarouVfxRenderer.hasCosmicAura(player.getId());
    }
    private static void reset() {
        Object current = Minecraft.getInstance().level;
        if (current != level) { STATES.clear(); level = current; }
    }
    public static void status(GarouMonsterizationPacket packet) {
        reset();
        var mc = Minecraft.getInstance();
        if (mc.level == null || packet.stage() < 0 || packet.stage() > 4) return;
        if (STATES.size() >= 256 && !STATES.containsKey(packet.uuid())) return;
        STATES.put(packet.uuid(), new State(packet.stage(), Math.max(0, Math.min(300, packet.progress())),
                packet.flurryAt(), packet.guardedJabAt(), packet.guarding(), mc.level.getGameTime()));
    }
    public static Component statusText(AbstractClientPlayer player) {
        State state = STATES.get(player.getUUID());
        int stage = state == null ? 0 : state.stage;
        return Component.translatable("technique.garou.monsterization.progress",
                Component.translatable("hud.onepunchcrafts.garou.monster.stage." + stage), state == null ? 0 : state.progress, 300);
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        reset();
        var mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getGameTime() % 100 == 0)
            STATES.values().removeIf(state -> mc.level.getGameTime() - state.received > 400);
    }
    @Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    // EventBus 6 uses the subscriber's simple class name when generating wrappers.
    // Reusing Layers.attach in this package dispatches other effects to the first handler.
    public static final class MonsterGarouLayers {
        @SubscribeEvent public static void attachMonsterGarouLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                PlayerRenderer renderer = event.getSkin(skin);
                if (renderer != null && !ATTACHED.contains(renderer)) {
                    Layer layer = new Layer(renderer, event.getContext().getItemInHandRenderer());
                    renderer.addLayer(layer);
                    ATTACHED.add(renderer);
                }
            }
        }
    }
    private static final class Layer extends PlayerItemInHandLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, ItemInHandRenderer items) { super(parent, items); }
        @Override public void render(PoseStack stack, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                                     float swing, float amount, float partial, float age, float yaw, float pitch) {
            State state = STATES.get(player.getUUID());
            boolean cosmic = cosmic(player);
            int stage = cosmic ? 2 : state == null ? 0 : state.stage;
            if (stage == 0 || player.isInvisible() || player.isSpectator()
                    || !(cosmic ? CosmicFearMaterial.ready() : MonsterGarouRenderType.ready())) return;
            boolean first = player == Minecraft.getInstance().player
                    && dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode.isFirstPersonPass();
            float time = player.level().getGameTime() + partial;
            for (MonsterGarouMesh.Part piece : cosmic ? COSMIC_MODEL : MODELS.get(stage)) {
                var bone = piece.bone();
                if (first && bone != MonsterGarouGeometry.Bone.LEFT_ARM && bone != MonsterGarouGeometry.Bone.RIGHT_ARM
                        && bone != MonsterGarouGeometry.Bone.EXTRA_LEFT && bone != MonsterGarouGeometry.Bone.EXTRA_RIGHT) continue;
                stack.pushPose();
                ModelPart parent = switch (bone) {
                    case HEAD -> getParentModel().head;
                    case LEFT_ARM -> getParentModel().leftArm;
                    case RIGHT_ARM -> getParentModel().rightArm;
                    case LEFT_LEG -> getParentModel().leftLeg;
                    case RIGHT_LEG -> getParentModel().rightLeg;
                    default -> getParentModel().body;
                };
                boolean splitGuard = stage == 4 && state != null && state.guarding
                        && (bone == MonsterGarouGeometry.Bone.LEFT_ARM || bone == MonsterGarouGeometry.Bone.RIGHT_ARM);
                boolean splitArm = splitGuard || !cosmic
                        && (bone == MonsterGarouGeometry.Bone.LEFT_ARM || bone == MonsterGarouGeometry.Bone.RIGHT_ARM)
                        && player.getAttackAnim(partial) > 0
                        && attackingArm(player) == (bone == MonsterGarouGeometry.Bone.LEFT_ARM
                                ? net.minecraft.world.entity.HumanoidArm.LEFT : net.minecraft.world.entity.HumanoidArm.RIGHT);
                if (splitArm) {
                    getParentModel().body.translateAndRotate(stack);
                    stack.translate((bone == MonsterGarouGeometry.Bone.LEFT_ARM ? 5 : -5) / 16f, 2 / 16f, 0);
                } else parent.translateAndRotate(stack);
                if (bone == MonsterGarouGeometry.Bone.LEFT_LEG || bone == MonsterGarouGeometry.Bone.RIGHT_LEG) {
                    stack.mulPose(Axis.ZP.rotationDegrees(bone == MonsterGarouGeometry.Bone.LEFT_LEG ? -7 : 7));
                    stack.mulPose(Axis.XP.rotationDegrees(-5));
                }
                if (bone == MonsterGarouGeometry.Bone.LEFT_ARM || bone == MonsterGarouGeometry.Bone.RIGHT_ARM) {
                    int hand = bone == MonsterGarouGeometry.Bone.LEFT_ARM ? 0 : 1;
                    var pose = cosmic ? MonsterGarouMesh.primaryPose(stage, hand)
                            : MonsterGarouMesh.attackPose(stage, hand, player.getAttackAnim(partial),
                                    attackingArm(player) == (hand == 0 ? net.minecraft.world.entity.HumanoidArm.LEFT : net.minecraft.world.entity.HumanoidArm.RIGHT), splitGuard);
                    stack.mulPose(Axis.ZP.rotationDegrees(pose.roll()));
                    // A clicking shoulder is authored from the body; never add two attack rotations.
                    stack.mulPose(Axis.XP.rotationDegrees(splitArm ? pose.pitch()
                            : MonsterGarouMesh.primaryPose(stage, hand).pitch()));
                    if (piece.forearm()) {
                        stack.translate(0, MonsterGarouMesh.EXTRA_ELBOW_Y / 16f, 0);
                        stack.mulPose(Axis.XP.rotationDegrees(pose.elbow()));
                        stack.translate(0, -MonsterGarouMesh.EXTRA_ELBOW_Y / 16f, 0);
                    }
                }
                if (bone == MonsterGarouGeometry.Bone.LEFT_WING || bone == MonsterGarouGeometry.Bone.RIGHT_WING) {
                    boolean left = bone == MonsterGarouGeometry.Bone.LEFT_WING;
                    stack.translate((left ? 4 : -4) / 16f, 3 / 16f, 2.5 / 16f);
                    float fold = player.onGround() ? 62 : 18 + (float) Math.sin(time * 0.35) * 12;
                    stack.mulPose(Axis.YP.rotationDegrees(left ? -fold : fold));
                    stack.mulPose(Axis.ZP.rotationDegrees(left ? -22 : 22));
                }
                if (bone == MonsterGarouGeometry.Bone.EXTRA_LEFT || bone == MonsterGarouGeometry.Bone.EXTRA_RIGHT) {
                    boolean left = bone == MonsterGarouGeometry.Bone.EXTRA_LEFT;
                    var pose = MonsterGarouMesh.extraPose(left ? 0 : 1, time - state.flurryAt, time - state.guardedJabAt);
                    stack.translate(pose.x()/16f, pose.y()/16f, pose.z()/16f);
                    stack.mulPose(Axis.ZP.rotationDegrees(pose.roll()));
                    stack.mulPose(Axis.XP.rotationDegrees(pose.pitch()));
                    if (piece.forearm()) {
                        stack.translate(0, MonsterGarouMesh.EXTRA_ELBOW_Y / 16f, 0);
                        stack.mulPose(Axis.XP.rotationDegrees(pose.elbow()));
                        stack.translate(0, -MonsterGarouMesh.EXTRA_ELBOW_Y / 16f, 0);
                    }
                }
                draw(piece, stack, buffers, light, cosmic);
                stack.popPose();
            }
            finish(buffers, cosmic);
        }
    }
    private static void finish(MultiBufferSource buffers, boolean cosmic) {
        if (buffers instanceof MultiBufferSource.BufferSource source)
            source.endBatch(cosmic ? CosmicFearMaterial.material() : MonsterGarouRenderType.material());
    }
    private static void draw(MonsterGarouMesh.Part piece, PoseStack stack, MultiBufferSource buffers, int light, boolean cosmic) {
        if (!(cosmic ? CosmicFearMaterial.ready() : MonsterGarouRenderType.ready())) return;
        var out = buffers.getBuffer(cosmic ? CosmicFearMaterial.material() : MonsterGarouRenderType.material());
        var pose = stack.last().pose();
        var normal = stack.last().normal();
        for (var vertex : piece.vertices()) {
            var p = vertex.p(); var n = vertex.normal();
            // Rest-pose coordinates keep the star field attached to the deforming anatomy.
            float ox = switch (piece.bone()) { case LEFT_ARM -> 5; case RIGHT_ARM -> -5; case LEFT_LEG -> 1.9f; case RIGHT_LEG -> -1.9f; default -> 0; };
            float oy = switch (piece.bone()) { case LEFT_ARM, RIGHT_ARM -> 2; case LEFT_LEG, RIGHT_LEG -> 12; default -> 0; };
            out.vertex(pose, p.x()/16, p.y()/16, p.z()/16).color(cosmic ? (p.x()+ox+24)/48 : 1, cosmic ? (p.y()+oy+24)/64 : 1, cosmic ? (p.z()+24)/48 : 1, 1)
                    .uv(vertex.material(),vertex.variation()).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                    .normal(normal,n.x(),n.y(),n.z()).endVertex();
        }
    }
    // The full anatomical mesh replaces the box body; the original model still supplies every pose.
    private static final Map<PlayerModel<?>, boolean[]> VISIBILITY = new java.util.WeakHashMap<>();
    private static ModelPart[] skinParts(PlayerModel<?> model) {
        return new ModelPart[]{model.head, model.hat, model.body, model.leftArm, model.rightArm,
                model.leftLeg, model.rightLeg, model.jacket, model.leftSleeve, model.rightSleeve,
                model.leftPants, model.rightPants};
    }
    @SubscribeEvent public static void beforeBody(RenderLivingEvent.Pre<?, ?> event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer)
                || !(event.getRenderer() instanceof PlayerRenderer renderer)
                || !ATTACHED.contains(renderer)
                || !(event.getRenderer().getModel() instanceof PlayerModel<?> model)) return;
        State state = STATES.get(event.getEntity().getUUID());
        boolean cosmic = cosmic((AbstractClientPlayer)event.getEntity());
        if (cosmic ? !CosmicFearMaterial.ready() : state == null || state.stage < 2 || !MonsterGarouRenderType.ready()) return;
        ModelPart[] parts = skinParts(model); boolean[] previous = new boolean[parts.length];
        for (int i=0;i<parts.length;i++) { previous[i]=parts[i].visible; parts[i].visible=false; }
        VISIBILITY.put(model,previous);
    }
    @SubscribeEvent public static void afterBody(RenderLivingEvent.Post<?, ?> event) {
        if (!(event.getRenderer().getModel() instanceof PlayerModel<?> model)) return;
        boolean[] previous=VISIBILITY.remove(model);
        if (previous == null) return;
        ModelPart[] parts=skinParts(model);
        for(int i=0;i<parts.length;i++)parts[i].visible=previous[i];
    }
    private static net.minecraft.world.entity.HumanoidArm attackingArm(AbstractClientPlayer player) {
        return player.swingingArm == net.minecraft.world.InteractionHand.OFF_HAND
                ? player.getMainArm().getOpposite() : player.getMainArm();
    }
    /** Vanilla arm fallback; the animated first-person body uses the layer above. */
    @SubscribeEvent public static void arm(RenderArmEvent event) {
        State state = STATES.get(event.getPlayer().getUUID());
        boolean cosmic = cosmic(event.getPlayer());
        int stage = cosmic ? 2 : state == null ? 0 : state.stage;
        if (stage == 0 || event.getPlayer().isInvisible()
                || !(cosmic ? CosmicFearMaterial.ready() : MonsterGarouRenderType.ready())) return;
        if (stage >= 2) event.setCanceled(true);
        boolean left = event.getArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(event.getPlayer());
        if (!(renderer instanceof PlayerRenderer playerRenderer)) return;
        var bone = left ? MonsterGarouGeometry.Bone.LEFT_ARM : MonsterGarouGeometry.Bone.RIGHT_ARM;
        event.getPoseStack().pushPose();
        boolean splitGuard = stage == 4 && state != null && state.guarding;
        boolean splitArm = splitGuard || !cosmic
                && event.getPlayer().getAttackAnim(Minecraft.getInstance().getFrameTime()) > 0
                && attackingArm(event.getPlayer()) == event.getArm();
        if (splitArm) event.getPoseStack().translate((left ? 5 : -5) / 16f, 2 / 16f, 0);
        else (left ? playerRenderer.getModel().leftArm : playerRenderer.getModel().rightArm)
                .translateAndRotate(event.getPoseStack());
        for (MonsterGarouMesh.Part piece : cosmic ? COSMIC_MODEL : MODELS.get(stage)) if (piece.bone() == bone) {
            event.getPoseStack().pushPose();
            if (!cosmic) {
                var pose = MonsterGarouMesh.attackPose(stage, left ? 0 : 1,
                        event.getPlayer().getAttackAnim(Minecraft.getInstance().getFrameTime()),
                        attackingArm(event.getPlayer()) == event.getArm(), splitGuard);
                event.getPoseStack().mulPose(Axis.ZP.rotationDegrees(pose.roll()));
                event.getPoseStack().mulPose(Axis.XP.rotationDegrees(pose.pitch()));
                if (piece.forearm()) {
                    event.getPoseStack().translate(0, MonsterGarouMesh.EXTRA_ELBOW_Y / 16f, 0);
                    event.getPoseStack().mulPose(Axis.XP.rotationDegrees(pose.elbow()));
                    event.getPoseStack().translate(0, -MonsterGarouMesh.EXTRA_ELBOW_Y / 16f, 0);
                }
            }
            draw(piece, event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), cosmic);
            event.getPoseStack().popPose();
        }
        finish(event.getMultiBufferSource(), cosmic);
        event.getPoseStack().popPose();
    }
}
