package com.onepunchcrafts.client.render;

import com.onepunchcrafts.network.packet.BorosFlightVfxPacket;
import com.onepunchcrafts.runtime.combat.BorosFlightVisualMath;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.LinkedHashMap;

/** Red plasma slipstream and cooling, gold-edged heat contours, depth tested in world space. */
@Mod.EventBusSubscriber(modid="onepunchcrafts",value=Dist.CLIENT)
public final class BorosFlightVfxRenderer {
    private record Flight(BorosFlightVfxPacket packet,long tick) {}
    private static final LinkedHashMap<Integer,Flight> FLIGHTS=new LinkedHashMap<>();
    private record Heat(long tick,double intensity) {}
    private static final LinkedHashMap<BlockPos,Heat> HEAT=new LinkedHashMap<>();
    private static Object world;
    private BorosFlightVfxRenderer() {}
    public static BorosFlightVfxPacket flight(int actor) {
        var mc=Minecraft.getInstance();
        Flight flight=FLIGHTS.get(actor);
        return mc.level!=null && world==mc.level && flight!=null && mc.level.getGameTime()-flight.tick<8
                ?flight.packet:null;
    }
    public static void accept(BorosFlightVfxPacket packet) {
        com.onepunchcrafts.client.power.BorosFlightClient.accept(packet);
        var mc=Minecraft.getInstance();
        if(mc.level==null)return;
        if(world!=mc.level){FLIGHTS.clear();HEAT.clear();world=mc.level;}
        long now=mc.level.getGameTime();
        if(!packet.active()){FLIGHTS.remove(packet.actor());return;}
        FLIGHTS.put(packet.actor(),new Flight(packet,now));
        double intensity=com.onepunchcrafts.runtime.combat.BorosHeatMath.intensity(packet.speed());
        for(BlockPos pos:packet.hot()) {
            Heat old=HEAT.get(pos);
            double previous=old==null?0:old.intensity*com.onepunchcrafts.runtime.combat.BorosHeatMath.remaining(now-old.tick,old.intensity);
            if(intensity>0 && intensity>=previous)HEAT.put(pos.immutable(),new Heat(now,intensity));
        }
        for(BlockPos pos:packet.debris()) {
            if(intensity<=0)break;
            var yellow=new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1,(float)(.1+.75*intensity),.08f),(float)(.6+1.2*intensity));
            var red=new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1,.05f,.005f),(float)(.5+.9*intensity));
            mc.level.addParticle(yellow,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,0,.12,0);
            mc.level.addParticle(red,pos.getX()+.5,pos.getY()+.7,pos.getZ()+.5,0,.06,0);
        }
        while(HEAT.size()>1024)HEAT.remove(HEAT.keySet().iterator().next());
        while(FLIGHTS.size()>32)FLIGHTS.remove(FLIGHTS.keySet().iterator().next());
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(world!=mc.level){FLIGHTS.clear();HEAT.clear();world=mc.level;}
        if(mc.level==null || mc.isPaused())return;
        long now=mc.level.getGameTime();
        FLIGHTS.values().removeIf(f->now-f.tick>8);
        HEAT.entrySet().removeIf(e->now-e.getValue().tick>com.onepunchcrafts.runtime.combat.BorosHeatMath.lifetime(e.getValue().intensity) || !mc.level.hasChunkAt(e.getKey())
                || mc.level.getBlockState(e.getKey()).isAir());
        if(now%5==0) for(var entry:HEAT.entrySet()) {
            if(entry.getValue().intensity<.25 || (entry.getKey().asLong()&3)!=0)continue;
            Vec3 pos=Vec3.atCenterOf(entry.getKey()).add(0,0.6,0);
            if(mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(pos)>48*48)continue;
            mc.level.addParticle(ParticleTypes.SMOKE,pos.x,pos.y,pos.z,0,0.035,0);
        }
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES)return;
        var mc=Minecraft.getInstance();
        if(mc.level==null || world!=mc.level || FLIGHTS.isEmpty() && HEAT.isEmpty())return;
        double now=mc.level.getGameTime()+event.getPartialTick();
        try(var batch=VfxQuadBatch.begin(event)) {
            for(var entry:HEAT.entrySet()) {
                BlockPos pos=entry.getKey();
                if(batch.camera().distanceToSqr(Vec3.atCenterOf(pos))>64*64)continue;
                float heat=(float)(entry.getValue().intensity*com.onepunchcrafts.runtime.combat.BorosHeatMath.remaining(now-entry.getValue().tick,entry.getValue().intensity));
                float[] color=com.onepunchcrafts.runtime.combat.BorosHeatMath.color(now-entry.getValue().tick,entry.getValue().intensity);
                for(int[] face:new int[][]{{0,1,3,2},{4,5,7,6},{0,1,5,4},{2,3,7,6},{0,2,6,4},{1,3,7,5}})
                    batch.quad(corner(pos,face[0],now,heat),corner(pos,face[1],now,heat),
                            corner(pos,face[2],now,heat),corner(pos,face[3],now,heat),color[0],color[1],color[2],color[3]);
                for(int corner=0;corner<8;corner++)for(int axis:new int[]{1,2,4}) {
                    if((corner&axis)!=0)continue;
                    Vec3 a=corner(pos,corner,now,heat),b=corner(pos,corner|axis,now,heat);
                    batch.strip(a,b,0.018f+heat*0.025f,color[0],color[1],color[2],heat*0.9f);
                }
            }
            for(Flight flight:FLIGHTS.values()) {
                var p=flight.packet;
                var entity=mc.level.getEntity(p.actor());
                if(entity==null || batch.camera().distanceToSqr(entity.position())>128*128)continue;
                Vec3 center=entity.getPosition(event.getPartialTick()).add(0,0.9,0);
                boolean ownFirst=entity==mc.player && mc.options.getCameraType().isFirstPerson();
                Vec3 direction=p.velocity().normalize();
                if(direction.lengthSqr()<0.1)continue;
                Vec3 side=VfxQuadBatch.stableSide(direction),up=direction.cross(side).normalize();
                float heat=(float)com.onepunchcrafts.runtime.combat.BorosHeatMath.intensity(p.speed()),fade=(float)Math.max(0,1-(now-flight.tick)/9);
                // The plasma envelope tilts with the flight pose as thrust builds.
                Vec3 longitudinal=new Vec3(0,1,0).lerp(direction,Math.min(1,p.speed()/6)).normalize();
                if(longitudinal.lengthSqr()<0.01)longitudinal=direction;
                if(!ownFirst)for(int plane=0;plane<2;plane++)for(int j=0;j<24;j++) {
                    double a=j*Math.PI*2/24,b=(j+1)*Math.PI*2/24;
                    Vec3 axis=plane==0?side:longitudinal.cross(side).normalize();
                    if(axis.lengthSqr()<0.1)axis=new Vec3(1,0,0);
                    double ra=BorosFlightVisualMath.auraRadius(a,now,heat),rb=BorosFlightVisualMath.auraRadius(b,now,heat);
                    Vec3 start=center.add(axis.scale(Math.cos(a)*ra)).add(longitudinal.scale(Math.sin(a)*1.12));
                    Vec3 end=center.add(axis.scale(Math.cos(b)*rb)).add(longitudinal.scale(Math.sin(b)*1.12));
                    batch.strip(start,end,0.07f+heat*0.06f,1,0.025f,0.01f,fade*(0.28f+heat*0.28f));
                }
                for(int i=0;i<10;i++) {
                    double angle=i*Math.PI*2/10+now*0.12;
                    double r=BorosFlightVisualMath.auraRadius(angle,now,heat);
                    Vec3 radial=side.scale(Math.cos(angle)*r).add(up.scale(Math.sin(angle)*r));
                    Vec3 start=center.add(radial),end=start.subtract(direction.scale(0.9+p.speed()*0.65));
                    if(!ownFirst || batch.camera().distanceToSqr(start)>0.9)
                        batch.strip(start,end,0.035f+heat*0.045f,1,0.04f,0.015f,fade*(0.3f+heat*0.4f));
                }
                if(p.speed()>2.5) {
                    float phase=(float)((now%12)/12);
                    Vec3 ring=center.subtract(direction.scale(0.6+phase*1.7));
                    if(!ownFirst || batch.camera().distanceToSqr(ring)>4)for(int j=0;j<24;j++) {
                        if(j%12>7)continue;
                        double a=j*Math.PI*2/24,b=(j+1)*Math.PI*2/24;
                        double radius=0.65+phase*0.9;
                        Vec3 start=ring.add(side.scale(Math.cos(a)*radius)).add(up.scale(Math.sin(a)*radius));
                        Vec3 end=ring.add(side.scale(Math.cos(b)*radius)).add(up.scale(Math.sin(b)*radius));
                        batch.strip(start,end,0.025f,1,0.5f,0.3f,(1-phase)*fade*0.3f);
                    }
                }
            }
        }
    }
    private static Vec3 corner(BlockPos pos,int index,double time,double heat) {
        double[] p=BorosFlightVisualMath.heatedCorner(pos.getX(),pos.getY(),pos.getZ(),index,time,heat);
        return new Vec3(p[0],p[1],p[2]);
    }
}
