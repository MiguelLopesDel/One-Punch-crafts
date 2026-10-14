package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.onepunchcrafts.OnePunchCrafts;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;

/** The opaque, z-offset entity material used by Cosmic Garou's posed player model. */
@Mod.EventBusSubscriber(modid = OnePunchCrafts.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GarouCosmicRenderType extends RenderType {
    private static ShaderInstance shader;

    private static final RenderType SURFACE = RenderType.create("onepunchcrafts:garou_cosmic_surface",
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, false,
            CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> shader))
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    // A polygon offset wins against Minecraft's coincident
                    // translucent skin-wear cubes while staying on their real
                    // geometry.  It is depth bias, not a scaled/aura copy.
                    .setLayeringState(POLYGON_OFFSET_LAYERING)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(false));

    private GarouCosmicRenderType() {
        super("onepunchcrafts:garou_cosmic_surface_access", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
                256, false, false, () -> { }, () -> { });
    }

    @SubscribeEvent
    public static void registerShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                new ResourceLocation(OnePunchCrafts.MODID, "garou_cosmic_entity"), DefaultVertexFormat.NEW_ENTITY),
                loaded -> shader = loaded);
    }

    static boolean ready() { return shader != null; }

    static RenderType surface() { return SURFACE; }
}
