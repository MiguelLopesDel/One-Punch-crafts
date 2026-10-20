package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.onepunchcrafts.client.model.BorosNpcModel;
import com.onepunchcrafts.common.entity.BorosEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

public final class BorosNpcRenderer extends MobRenderer<BorosEntity,BorosNpcModel> {
    private static final ResourceLocation RELEASED=new ResourceLocation("onepunchcrafts","textures/entity/boros/released.png");
    private static final ResourceLocation METEORIC=new ResourceLocation("onepunchcrafts","textures/entity/boros/meteoric.png");
    public BorosNpcRenderer(EntityRendererProvider.Context context) {
        super(context,new BorosNpcModel(),.65f);
        addLayer(new RenderLayer<>(this) {
            @Override public void render(PoseStack stack,MultiBufferSource buffers,int light,BorosEntity entity,
                                          float walk,float amount,float partial,float age,float yaw,float pitch) {
                if(!entity.isInvisible())getParentModel().details(stack,buffers,light,LivingEntityRenderer.getOverlayCoords(entity,0));
            }
        });
    }
    @Override public ResourceLocation getTextureLocation(BorosEntity entity){return entity.form()==2?METEORIC:RELEASED;}
    @Override protected void scale(BorosEntity entity,PoseStack stack,float partial){float scale=com.onepunchcrafts.client.model.BorosNpcGeometry.RENDER_SCALE;stack.scale(scale,scale,scale);}
    @Override protected int getBlockLightLevel(BorosEntity entity,BlockPos pos){return entity.form()==2?15:super.getBlockLightLevel(entity,pos);}
}
