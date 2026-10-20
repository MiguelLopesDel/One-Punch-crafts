package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;

/** Alpha blending preserves dark ink; depth testing keeps pressure behind terrain. */
final class BorosStrikeRenderType extends RenderType {
    static final RenderType SURFACE=create("onepunchcrafts:boros_strike",DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,16384,false,false,CompositeState.builder()
                    .setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(LEQUAL_DEPTH_TEST).setCullState(CULL)
                    .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    private BorosStrikeRenderType(){super("boros_strike_access",DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,256,false,false,()->{},()->{});}
}
