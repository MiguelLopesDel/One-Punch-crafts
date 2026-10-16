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

/** Cosmic Fear surface: depth-tested anatomy with an attached procedural star field. */
@Mod.EventBusSubscriber(modid="onepunchcrafts",value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class CosmicFearMaterial extends RenderType {
    private static ShaderInstance shader;
    private static final RenderType SHELL=create("onepunchcrafts:cosmic_fear_shell",DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.TRIANGLES,32768,false,false,CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(()->shader))
                    .setLightmapState(LIGHTMAP).setCullState(NO_CULL).setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_DEPTH_WRITE).createCompositeState(false));
    private CosmicFearMaterial(){super("cosmic_fear_access",DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.TRIANGLES,256,false,false,()->{},()->{});}
    @SubscribeEvent public static void registerCosmicFearShader(RegisterShadersEvent event)throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),new ResourceLocation("onepunchcrafts","cosmic_fear"),
                DefaultVertexFormat.NEW_ENTITY),loaded->shader=loaded);
    }
    public static boolean ready(){return shader!=null;}
    public static RenderType material(){return SHELL;}
}
