package com.onepunchcrafts.client.render;

import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import static com.onepunchcrafts.OnePunchCrafts.MODID;
import static com.onepunchcrafts.client.render.ManagedPostChain.setFloat;
import static com.onepunchcrafts.client.render.ManagedPostChain.setVec2;

/**
 * Local cosmic optics. The body remains readable in the world renderer while
 * this pass supplies the non-rigid lensing, exposure response, chromatic edge
 * and temporary starfield that cannot be expressed by additive world quads.
 */
@Mod.EventBusSubscriber(modid = MODID, value = Dist.CLIENT)
public final class GarouPostChainHandler {
    private static final ManagedPostChain CHAIN = new ManagedPostChain(
            new ResourceLocation(MODID, "shaders/post/garou_cosmic.json"), "Garou Cosmic");

    private GarouPostChainHandler() {}

    @SubscribeEvent
    public static void onRenderStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || !CHAIN.isActive()) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) return;

        GarouVfxRenderer.ScreenState screen = GarouVfxRenderer.screenState(event.getPartialTick());
        // The permanent form is a mesh material.  Running a full-screen chain
        // every frame changes the transparent framebuffer ordering and was the
        // reason water could disappear when Cosmic mode was toggled.  Reserve
        // this chain for short, explicit attack frames only.
        if (screen == null) return;

        Vec3 focus = screen.origin();
        Vec3 camera = event.getCamera().getPosition();
        Matrix4f worldToClip = new Matrix4f(event.getProjectionMatrix()).mul(event.getPoseStack().last().pose());
        Vector4f clip = worldToClip.transform(new Vector4f((float) (focus.x - camera.x),
                (float) (focus.y - camera.y), (float) (focus.z - camera.z), 1.0f));
        float valid = clip.w > 0.05f ? 1.0f : 0.0f;
        float focusX = valid > 0 ? Mth.clamp(clip.x / clip.w * 0.5f + 0.5f, -0.4f, 1.4f) : 0.5f;
        float focusY = valid > 0 ? Mth.clamp(clip.y / clip.w * 0.5f + 0.5f, -0.4f, 1.4f) : 0.5f;

        float proximity = (float) (42.0 / (camera.distanceTo(focus) + 42.0));
        float bodyDistort = 0;
        float exposure = 0;
        float starfield = 0;
        float flash = 0;
        float ripple = 0;
        float aberration = 0;

        if (screen != null) {
            float p = Mth.clamp(screen.age() / Math.max(1, screen.lifeTicks()), 0, 1);
            float fade = 1 - p;
            switch (screen.style()) {
                case com.onepunchcrafts.network.packet.GarouVfxPacket.GAMMA_CHARGE -> {
                    exposure = Math.max(exposure, 0.34f * (0.35f + p * 0.65f) * proximity);
                    starfield = Math.max(starfield, 0.44f * proximity);
                    bodyDistort = Math.max(bodyDistort, 0.012f * (0.4f + p) * proximity);
                    aberration = Math.max(aberration, 3.5f * p * proximity);
                }
                case com.onepunchcrafts.network.packet.GarouVfxPacket.PORTAL,
                        com.onepunchcrafts.network.packet.GarouVfxPacket.PORTAL_COMBO -> {
                    bodyDistort = Math.max(bodyDistort, 0.025f * fade * proximity);
                    aberration = Math.max(aberration, 5.5f * fade * proximity);
                    starfield = Math.max(starfield, 0.16f * fade);
                }
                case com.onepunchcrafts.network.packet.GarouVfxPacket.CROSS_FANG,
                        com.onepunchcrafts.network.packet.GarouVfxPacket.NUCLEAR_FISSION,
                        com.onepunchcrafts.network.packet.GarouVfxPacket.NUCLEAR_GRAVITY_IMPACT,
                        com.onepunchcrafts.network.packet.GarouVfxPacket.GAMMA_BEAM,
                        com.onepunchcrafts.network.packet.GarouVfxPacket.GAMMA_IMPACT,
                        com.onepunchcrafts.network.packet.GarouVfxPacket.COPIED_SERIOUS,
                        com.onepunchcrafts.network.packet.GarouVfxPacket.COSMIC_CALAMITY -> {
                    // The exposure hit is a true impact frame (roughly 1–2
                    // frames), while the ripple is allowed to linger.
                    flash = (float) (0.92 * Math.exp(-screen.age() * 1.35) * proximity);
                    ripple = 0.075f * fade * proximity;
                    bodyDistort = Math.max(bodyDistort, 0.022f * fade * proximity);
                    aberration = Math.max(aberration, 9.0f * fade * proximity);
                    if (screen.style() == com.onepunchcrafts.network.packet.GarouVfxPacket.COSMIC_CALAMITY)
                        exposure = Math.max(exposure, 0.22f * fade);
                }
                case com.onepunchcrafts.network.packet.GarouVfxPacket.COSMIC_FEAR_BURST -> {
                    bodyDistort = Math.max(bodyDistort, 0.045f * fade * proximity);
                    aberration = Math.max(aberration, 4.0f * fade * proximity);
                    exposure = Math.max(exposure, 0.27f * fade * proximity);
                    ripple = 0.042f * fade * proximity;
                    starfield = Math.max(starfield, 0.32f * fade);
                }
                default -> { }
            }
        }

        float time = (minecraft.level.getGameTime() + event.getPartialTick()) / 20.0f;
        float finalBodyDistort = bodyDistort;
        float finalExposure = exposure;
        float finalStarfield = starfield;
        float finalFlash = flash;
        float finalRipple = ripple;
        float finalAberration = aberration;
        CHAIN.process(event.getPartialTick(), effect -> {
            setVec2(effect, "FocusPoint", focusX, focusY);
            setFloat(effect, "FocusValid", valid);
            setFloat(effect, "BodyDistort", finalBodyDistort);
            setFloat(effect, "ExposureDrop", finalExposure);
            setFloat(effect, "Starfield", finalStarfield);
            setFloat(effect, "Flash", finalFlash);
            setFloat(effect, "Ripple", finalRipple);
            setFloat(effect, "Aberration", finalAberration);
            setFloat(effect, "iTime", time);
        });
    }
}
