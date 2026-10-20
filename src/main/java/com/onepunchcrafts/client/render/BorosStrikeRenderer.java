package com.onepunchcrafts.client.render;

import com.onepunchcrafts.common.entity.BorosEntity;
import com.onepunchcrafts.network.packet.BorosStrikeVfxPacket;
import com.onepunchcrafts.runtime.combat.*;
import com.onepunchcrafts.runtime.combat.BorosNpcBrain.V;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.ArrayList;
import java.util.List;

/** Bounded, depth-tested martial pressure and pose-attached trails. */
@Mod.EventBusSubscriber(modid="onepunchcrafts",value=Dist.CLIENT)
public final class BorosStrikeRenderer {
    private record Effect(BorosStrikeVfxPacket packet,long tick) {}
    private static final List<Effect> EFFECTS=new ArrayList<>();
    private static net.minecraft.client.multiplayer.ClientLevel world;
    private static long lastFrame=-100;
    private static V v(Vec3 p){return new V(p.x,p.y,p.z);}
    private static Vec3 vec(V p){return new Vec3(p.x(),p.y(),p.z());}
    public static void add(BorosStrikeVfxPacket packet) {
        var mc=Minecraft.getInstance();if(mc.level==null)return;
        if(world!=mc.level){EFFECTS.clear();world=mc.level;lastFrame=-100;}
        if(EFFECTS.size()>=96)EFFECTS.remove(0);
        EFFECTS.add(new Effect(packet,mc.level.getGameTime()));
        boolean victim=mc.player!=null && packet.target()==mc.player.getId();
        if((victim || packet.style()!=0 && packet.style()!=3) && packet.style()!=3
                && mc.player!=null && mc.level.getGameTime()-lastFrame>=8) {
            var camera=mc.gameRenderer.getMainCamera();Vec3 to=packet.point().subtract(camera.getPosition());
            boolean onScreen=to.lengthSqr()<24*24 && (to.lengthSqr()<.25 || to.normalize()
                    .dot(Vec3.directionFromRotation(camera.getXRot(),camera.getYRot()))>.25);
            boolean visible=onScreen && to.lengthSqr()<12*12 && mc.level.clip(new net.minecraft.world.level.ClipContext(
                    camera.getPosition(),packet.point(),net.minecraft.world.level.ClipContext.Block.COLLIDER,
                    net.minecraft.world.level.ClipContext.Fluid.NONE,mc.player)).getType()==net.minecraft.world.phys.HitResult.Type.MISS;
            if(victim || visible) {
                BorosImpactFrames.strike(packet.style()==0?.38f:packet.style()==2 || packet.style()==4?1:.85f,packet.point(),
                        victim && mc.options.getCameraType().isFirstPerson());
                lastFrame=mc.level.getGameTime();
            }
        }
    }
    private static void emit(VfxQuadBatch batch,List<BorosStrikeMesh.Quad> mesh) {
        for(var q:mesh)batch.quad(vec(q.a()),vec(q.b()),vec(q.c()),vec(q.d()),q.shade(),q.shade(),q.shade(),q.alpha());
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES)return;
        var mc=Minecraft.getInstance();if(mc.level==null || world!=mc.level){EFFECTS.clear();world=mc.level;}
        if(mc.level==null)return;
        long now=mc.level.getGameTime();EFFECTS.removeIf(e->now-e.tick()>7);
        try(var batch=VfxQuadBatch.begin(event,BorosStrikeRenderType.SURFACE)) {
            for(var e:EFFECTS) {
                var p=e.packet();if(batch.camera().distanceToSqr(p.point())>128*128)continue;
                boolean ownContact=mc.player!=null && p.target()==mc.player.getId() && mc.options.getCameraType().isFirstPerson()
                        && batch.camera().distanceToSqr(p.point())<2.25;
                // Near-camera contact ink belongs to the localized screen pass, not a giant world-space star.
                emit(batch,BorosStrikeMesh.impact(v(p.point()),v(p.direction()),p.style(),now-e.tick()+event.getPartialTick(),p.target()!=-1 && !ownContact));
            }
            // Iterate only the client's already tracked entities; never query or load world chunks.
            int rendered=0;
            for(var entity:mc.level.entitiesForRendering())if(entity instanceof BorosEntity boros && !boros.isInvisible()
                    && boros.distanceToSqr(batch.camera())<64*64 && rendered++<24) {
                var action=boros.action();float age=boros.actionAge(event.getPartialTick());
                if(!action.melee() && action!=BorosNpcRules.Action.GRAB_DRIVE)continue;
                if(action==BorosNpcRules.Action.GRAB_DRIVE && (age<8 || age>=525))continue;
                float contact=action==BorosNpcRules.Action.RUSH?3+3*(float)Math.floor(Math.max(0,age-1)/3):
                        action==BorosNpcRules.Action.GRAB_DRIVE?8+3*(float)Math.floor(Math.max(0,age-6)/3):action.contact;
                if(age<contact-1.4 || age>contact+1.2)continue;
                boolean left=action==BorosNpcRules.Action.GRAB_DRIVE || action==BorosNpcRules.Action.JAB || action==BorosNpcRules.Action.RUSH && ((int)contact/3)%2==1;
                var samples=new ArrayList<V>();
                Vec3 origin=new Vec3(Mth.lerp(event.getPartialTick(),boros.xo,boros.getX()),Mth.lerp(event.getPartialTick(),boros.yo,boros.getY()),Mth.lerp(event.getPartialTick(),boros.zo,boros.getZ()));
                double yaw=Math.toRadians(-Mth.rotLerp(event.getPartialTick(),boros.yBodyRotO,boros.yBodyRot));
                for(int i=0;i<7;i++) {
                    V p=BorosStrikeAnchors.sample(action,Math.max(0,age-(6-i)*.13f),boros.form(),left,boros.getXRot());
                    samples.add(v(origin).add(new V(p.x()*Math.cos(yaw)+p.z()*Math.sin(yaw),p.y(),-p.x()*Math.sin(yaw)+p.z()*Math.cos(yaw))));
                }
                emit(batch,BorosStrikeMesh.trail(samples));
            }
        }
    }
    private BorosStrikeRenderer() {}
}
