package com.onepunchcrafts.client.render;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import java.io.IOException;

/** World-space bipolar burst; its opaque core participates in scene depth. */
@Mod.EventBusSubscriber(modid="onepunchcrafts", value=Dist.CLIENT, bus=Mod.EventBusSubscriber.Bus.MOD)
public final class CosmicRayBurstRenderer extends RenderType {
    private static ShaderInstance shader;
    private static RenderType material(boolean core) {
        return create(core ? "cosmic_ray_core" : "cosmic_ray_energy", DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.TRIANGLES, 32768, false, false, CompositeState.builder()
                .setShaderState(new ShaderStateShard(() -> shader)).setCullState(NO_CULL)
                .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setDepthTestState(LEQUAL_DEPTH_TEST)
                .setWriteMaskState(core ? COLOR_DEPTH_WRITE : COLOR_WRITE).createCompositeState(false));
    }
    private static final RenderType CORE=material(true), ENERGY=material(false);
    private CosmicRayBurstRenderer() { super("cosmic_ray_access",DefaultVertexFormat.POSITION_COLOR_TEX,
            VertexFormat.Mode.TRIANGLES,256,false,false,()->{},()->{}); }
    @SubscribeEvent public static void registerCosmicRayShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
                new ResourceLocation("onepunchcrafts","cosmic_ray_burst"),DefaultVertexFormat.POSITION_COLOR_TEX),s->shader=s);
    }
    public static void draw(PoseStack poses, Vec3 center, Vec3 axis, float age, int life, float scale) {
        if (shader==null) return;
        float envelope=Math.min(1,age/3f)*Math.min(1,(life-age)/8f);
        if (envelope<=0) return;
        double radius=scale*1.1*Math.sqrt(envelope);
        Vec3 side=VfxQuadBatch.stableSide(axis), up=side.cross(axis).normalize();
        var buffers=Minecraft.getInstance().renderBuffers().bufferSource();
        Matrix4f matrix=poses.last().pose();
        VertexConsumer core=buffers.getBuffer(CORE);
        if (Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(center)>radius*radius*1.21)
        for(int j=0;j<16;j++) for(int i=0;i<48;i++) {
            double a=i*Math.PI*2/48,b=(i+1)*Math.PI*2/48;
            double t=-Math.PI/2+j*Math.PI/16,u=t+Math.PI/16;
            Vec3 p=sphere(center,axis,side,up,radius,a,t),q=sphere(center,axis,side,up,radius,b,t);
            Vec3 r=sphere(center,axis,side,up,radius,b,u),s=sphere(center,axis,side,up,radius,a,u);
            quad(core,matrix,p,q,r,s,0,0,1,1,0,envelope);
        }
        buffers.endBatch(CORE);
        VertexConsumer energy=buffers.getBuffer(ENERGY);
        for(int i=0;i<96;i++) {
            double a=i*Math.PI*2/96,b=(i+1)*Math.PI*2/96;
            quad(energy,matrix,radial(center,side,up,a,radius*1.06),radial(center,side,up,b,radius*1.06),
                    radial(center,side,up,b,radius*3.7),radial(center,side,up,a,radius*3.7),
                    (float)a,0,(float)b,1,.5f,envelope);
        }
        double length=scale*20*Math.min(1,age/7f);
        for(int sign:new int[]{-1,1}) for(int j=0;j<24;j++) for(int i=0;i<24;i++) {
            double t=j/24.0,u=(j+1)/24.0,a=i*Math.PI*2/24,b=(i+1)*Math.PI*2/24;
            Vec3 c=center.add(axis.scale(sign*(radius*.7+length*t))),d=center.add(axis.scale(sign*(radius*.7+length*u)));
            double w=radius*(.35+t*2.5),v=radius*(.35+u*2.5);
            quad(energy,matrix,radial(c,side,up,a,w),radial(c,side,up,b,w),radial(d,side,up,b,v),radial(d,side,up,a,v),
                    (float)a,(float)t,(float)b,(float)u,1,envelope);
        }
        buffers.endBatch(ENERGY);
    }
    private static Vec3 radial(Vec3 c,Vec3 s,Vec3 u,double a,double r) {
        return c.add(s.scale(Math.cos(a)*r)).add(u.scale(Math.sin(a)*r));
    }
    private static Vec3 sphere(Vec3 c,Vec3 axis,Vec3 s,Vec3 u,double r,double a,double t) {
        return radial(c.add(axis.scale(Math.sin(t)*r)),s,u,a,Math.cos(t)*r);
    }
    private static void quad(VertexConsumer out,Matrix4f m,Vec3 a,Vec3 b,Vec3 c,Vec3 d,
                             float x,float y,float z,float w,float kind,float fade) {
        vertex(out,m,a,x,y,kind,fade); vertex(out,m,b,z,y,kind,fade); vertex(out,m,c,z,w,kind,fade);
        vertex(out,m,a,x,y,kind,fade); vertex(out,m,c,z,w,kind,fade); vertex(out,m,d,x,w,kind,fade);
    }
    private static void vertex(VertexConsumer out,Matrix4f m,Vec3 p,float u,float v,float kind,float fade) {
        out.vertex(m,(float)p.x,(float)p.y,(float)p.z).color(kind,fade,0,1).uv(u,v).endVertex();
    }
}
