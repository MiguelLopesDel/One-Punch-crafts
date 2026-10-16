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

/** Opaque faceted armor with world lightmap and restrained bright cracks, without a screen-space aura. */
@Mod.EventBusSubscriber(modid="onepunchcrafts",value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class MonsterGarouRenderType extends RenderType {
    private static ShaderInstance shader;
    private static final RenderType SHELL=create("onepunchcrafts:monster_garou_shell",DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.TRIANGLES,32768,false,false,CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(()->shader))
                    .setLightmapState(LIGHTMAP).setCullState(NO_CULL).setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_DEPTH_WRITE).createCompositeState(false));
    private MonsterGarouRenderType(){super("monster_garou_access",DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.TRIANGLES,256,false,false,()->{},()->{});}
    @SubscribeEvent public static void register(RegisterShadersEvent event)throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),new ResourceLocation("onepunchcrafts","monster_garou"),
                DefaultVertexFormat.NEW_ENTITY),loaded->shader=loaded);
    }
    public static boolean ready(){return shader!=null;}
    public static RenderType material(){return SHELL;}
}
