package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.network.packet.GarouVfxPacket;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

import static com.onepunchcrafts.OnePunchCrafts.MODID;

/**
 * Renders the Cosmic Fear form as an opaque material on the exact player mesh.
 *
 * <p>The renderer deliberately reuses the animated {@link PlayerModel} parts
 * instead of scaling a second body or placing sprites around the entity. The
 * shader therefore receives the skin UVs and the already-posed geometry of
 * every limb, which keeps the star field locked to the surface while arms,
 * legs and sleeves animate.</p>
 */
@Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class CosmicGarouBodyRenderer {
    private static final int NO_PART = 0;
    private static final int RIGHT_ARM = 1;
    private static final int LEFT_ARM = 2;
    private static final int RIGHT_LEG = 3;
    private static final int BOTH_ARMS = 4;

    private static final Map<Integer, SurfacePulse> PULSES = new HashMap<>();

    private CosmicGarouBodyRenderer() {}

    /** Receives semantic combat cues; the shader reacts on the model surface, not in a hitbox. */
    static void noteAction(int playerId, int style) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;

        if (style == GarouVfxPacket.COSMIC_AWAKENING) {
            PULSES.put(playerId, new SurfacePulse(minecraft.level.getGameTime(), 26, NO_PART, false, true, false));
            return;
        }
        if (style == GarouVfxPacket.COSMIC_END) {
            PULSES.put(playerId, new SurfacePulse(minecraft.level.getGameTime(), 12, NO_PART, false, false, true));
            return;
        }
        if (!isSurfaceReactive(style)) return;

        int part = switch (style) {
            case GarouVfxPacket.SIDE_KICK_IMPACT -> RIGHT_LEG;
            case GarouVfxPacket.WHIRLWIND_CUTS, GarouVfxPacket.CROSS_FANG,
                    GarouVfxPacket.GOD_SLAYER, GarouVfxPacket.COSMIC_CALAMITY -> BOTH_ARMS;
            case GarouVfxPacket.COSMIC_FEAR_BURST -> NO_PART;
            default -> RIGHT_ARM;
        };
        boolean heavy = switch (style) {
            case GarouVfxPacket.CROSS_IMPACT, GarouVfxPacket.UPPERCUT_IMPACT,
                    GarouVfxPacket.CROSS_FANG, GarouVfxPacket.GOD_SLAYER,
                    GarouVfxPacket.NUCLEAR_FISSION, GarouVfxPacket.NUCLEAR_GRAVITY_IMPACT,
                    GarouVfxPacket.GRAVITY_KNUCKLE, GarouVfxPacket.GAMMA_IMPACT,
                    GarouVfxPacket.COPIED_SERIOUS, GarouVfxPacket.COSMIC_CALAMITY -> true;
            default -> false;
        };
        int life = heavy ? 9 : 6;
        PULSES.put(playerId, new SurfacePulse(minecraft.level.getGameTime(), life, part, heavy, false, false));
    }

    /**
     * Adds the material as a real player render layer.  Unlike RenderPlayerEvent.Post,
     * a layer is called while PlayerRenderer still owns the fully transformed pose stack.
     * That distinction is what keeps the cosmic model upright and glued to animated limbs.
     */
    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (String skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) renderer.addLayer(new CosmicMaterialLayer(renderer));
        }
    }

    private static void renderCosmicMaterial(PoseStack stack, MultiBufferSource buffers, int packedLight,
                                              AbstractClientPlayer player, PlayerModel<AbstractClientPlayer> model,
                                              float partialTick) {
        if (!isCosmic(player) && !PULSES.containsKey(player.getId()) || !GarouCosmicRenderType.ready()) return;

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;

        float now = minecraft.level.getGameTime() + partialTick;
        SurfaceResponse response = responseFor(player.getId(), now);
        VertexConsumer surface = buffers.getBuffer(GarouCosmicRenderType.surface());

        // The base pass is fully opaque: it replaces the visible skin with the
        // material rather than tinting the ordinary skin underneath it.
        //
        // Render the parts explicitly.  Some PlayerRenderer paths temporarily
        // hide a limb/skin-wear part after the normal pass; relying on
        // PlayerModel#renderToBuffer there created a half-cosmic body.  These
        // are the model's own posed parts (not scaled copies), so the material
        // remains exactly on head, torso, arms and legs.
        renderMaterialParts(stack, surface, model, response.bodyFlash(), response.transition(), response.collapsing());

        // The red vertex channel is a per-vertex material control, not visible
        // colour. Re-rendering only the relevant posed model part gives attacks
        // a clean torso -> arm -> fist read without a loose aura.
        if (response.partGlow() > 0.01f) {
            renderPulseParts(stack, surface, model, response.part(), response.partGlow());
        }

        // Custom render types live in the shared buffer.  If left there until
        // the frame ends, Minecraft flushes its fixed translucent skin buffer
        // afterwards and paints sleeves/hat back over us.  Finishing this pass
        // here establishes the intentional order: vanilla skin, then cosmic
        // surface, with no enlarged duplicate model.
        if (buffers instanceof MultiBufferSource.BufferSource bufferSource) {
            bufferSource.endBatch(GarouCosmicRenderType.surface());
        }
    }

    private static boolean isSurfaceReactive(int style) {
        return style == GarouVfxPacket.JAB_IMPACT || style == GarouVfxPacket.WATER_COMBO
                || style == GarouVfxPacket.WHIRLWIND_CUTS || style == GarouVfxPacket.CROSS_IMPACT
                || style == GarouVfxPacket.SIDE_KICK_IMPACT || style == GarouVfxPacket.UPPERCUT_IMPACT
                || style == GarouVfxPacket.CROSS_FANG || style == GarouVfxPacket.GOD_SLAYER
                || style == GarouVfxPacket.NUCLEAR_CHARGE || style == GarouVfxPacket.NUCLEAR_FISSION
                || style == GarouVfxPacket.NUCLEAR_GRAVITY_CHARGE
                || style == GarouVfxPacket.NUCLEAR_GRAVITY_IMPACT || style == GarouVfxPacket.GRAVITY_KNUCKLE
                || style == GarouVfxPacket.COSMIC_FEAR_BURST || style == GarouVfxPacket.GAMMA_CHARGE
                || style == GarouVfxPacket.GAMMA_IMPACT || style == GarouVfxPacket.COPIED_SERIOUS
                || style == GarouVfxPacket.COSMIC_CALAMITY;
    }

    private static SurfaceResponse responseFor(int playerId, float now) {
        SurfacePulse pulse = PULSES.get(playerId);
        if (pulse == null) return SurfaceResponse.NONE;

        float age = now - pulse.startedAt();
        if (age >= pulse.life()) {
            PULSES.remove(playerId);
            return SurfaceResponse.NONE;
        }

        float fade = 1.0f - age / pulse.life();
        // Heavy strikes get one intentionally brief inverse reading, then decay
        // into a cyan limb charge. Nothing stays uniformly bright.
        float bodyFlash = pulse.heavy() && age < 1.65f ? (1.0f - age / 1.65f) : 0.0f;
        float transition = pulse.awakening() ? (float) Math.sin(Math.min(1.0f, age / 15.0f) * Math.PI) * fade
                : (pulse.collapsing() ? fade : 0.0f);
        return new SurfaceResponse(pulse.part(), fade * fade, bodyFlash, transition, pulse.collapsing());
    }

    private static void renderPulseParts(PoseStack stack, VertexConsumer consumer,
                                         PlayerModel<AbstractClientPlayer> model, int part, float glow) {
        switch (part) {
            case RIGHT_ARM -> {
                renderPart(stack, consumer, model.rightArm, glow);
            }
            case LEFT_ARM -> {
                renderPart(stack, consumer, model.leftArm, glow);
            }
            case RIGHT_LEG -> {
                renderPart(stack, consumer, model.rightLeg, glow);
            }
            case BOTH_ARMS -> {
                renderPart(stack, consumer, model.rightArm, glow);
                renderPart(stack, consumer, model.leftArm, glow * 0.82f);
            }
            default -> { }
        }
    }

    private static void renderMaterialParts(PoseStack stack, VertexConsumer consumer,
                                            PlayerModel<AbstractClientPlayer> model, float bodyFlash,
                                            float transition, boolean collapsing) {
        renderMaterialPart(stack, consumer, model.head, bodyFlash, transition, collapsing);
        renderMaterialPart(stack, consumer, model.body, bodyFlash, transition, collapsing);
        renderMaterialPart(stack, consumer, model.rightArm, bodyFlash, transition, collapsing);
        renderMaterialPart(stack, consumer, model.leftArm, bodyFlash, transition, collapsing);
        renderMaterialPart(stack, consumer, model.rightLeg, bodyFlash, transition, collapsing);
        renderMaterialPart(stack, consumer, model.leftLeg, bodyFlash, transition, collapsing);
        renderMaterialPart(stack, consumer, model.hat, bodyFlash, transition, collapsing);
        renderMaterialPart(stack, consumer, model.jacket, bodyFlash, transition, collapsing);
        renderMaterialPart(stack, consumer, model.rightSleeve, bodyFlash, transition, collapsing);
        renderMaterialPart(stack, consumer, model.leftSleeve, bodyFlash, transition, collapsing);
        renderMaterialPart(stack, consumer, model.rightPants, bodyFlash, transition, collapsing);
        renderMaterialPart(stack, consumer, model.leftPants, bodyFlash, transition, collapsing);

    }

    private static void renderMaterialPart(PoseStack stack, VertexConsumer consumer, ModelPart part, float bodyFlash,
                                           float transition, boolean collapsing) {
        boolean wasVisible = part.visible;
        boolean wasSkipDraw = part.skipDraw;
        part.visible = true;
        part.skipDraw = false;
        part.render(stack, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                0.0f, transition, bodyFlash, collapsing ? 0.45f : 1.0f);
        part.skipDraw = wasSkipDraw;
        part.visible = wasVisible;
    }

    private static void renderPart(PoseStack stack, VertexConsumer consumer, ModelPart part, float glow) {
        boolean wasVisible = part.visible;
        boolean wasSkipDraw = part.skipDraw;
        part.visible = true;
        part.skipDraw = false;
        part.render(stack, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                glow, 0.0f, 0.0f, 1.0f);
        part.skipDraw = wasSkipDraw;
        part.visible = wasVisible;
    }

    private static boolean isCosmic(AbstractClientPlayer player) {
        Minecraft minecraft = Minecraft.getInstance();
        return player == minecraft.player
                ? HelpUtility.getSkillData(player).getPowerState().tags().contains(GarouContent.TAG_COSMIC)
                : GarouVfxRenderer.hasCosmicAura(player.getId());
    }

    private static final class CosmicMaterialLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private CosmicMaterialLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack stack, MultiBufferSource buffers, int packedLight, AbstractClientPlayer player,
                           float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks,
                           float netHeadYaw, float headPitch) {
            renderCosmicMaterial(stack, buffers, packedLight, player, getParentModel(), partialTick);
        }
    }

    private record SurfacePulse(float startedAt, int life, int part, boolean heavy,
                                boolean awakening, boolean collapsing) { }

    private record SurfaceResponse(int part, float partGlow, float bodyFlash, float transition, boolean collapsing) {
        private static final SurfaceResponse NONE = new SurfaceResponse(NO_PART, 0.0f, 0.0f, 0.0f, false);
    }
}
