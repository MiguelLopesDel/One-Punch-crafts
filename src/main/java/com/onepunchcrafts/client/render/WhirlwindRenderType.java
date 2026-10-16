package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;

/** Depth-tested translucent cutting air and a separate restrained additive fringe. */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class WhirlwindRenderType extends RenderType {
    private static ShaderInstance shader;
    private static final RenderType WATER = material(false);
    private static final RenderType GLOW = material(true);

    private WhirlwindRenderType() {
        super("whirlwind_cut_access", DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS,
                256, false, true, () -> {}, () -> {});
    }

    private static RenderType material(boolean glow) {
        return create("onepunchcrafts:whirlwind_cut_" + (glow ? "glow" : "surface"),
                DefaultVertexFormat.POSITION_COLOR_TEX, VertexFormat.Mode.QUADS, 4096, false, true,
                CompositeState.builder().setShaderState(new RenderStateShard.ShaderStateShard(() -> shader))
                        .setTransparencyState(glow ? ADDITIVE_TRANSPARENCY : TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(LEQUAL_DEPTH_TEST).setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    }

    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                new ResourceLocation("onepunchcrafts", "whirlwind_cut"), DefaultVertexFormat.POSITION_COLOR_TEX),
                loaded -> shader = loaded);
    }

    static boolean ready() { return shader != null; }
    static RenderType materialType(boolean glow) { return glow ? GLOW : WATER; }
}
