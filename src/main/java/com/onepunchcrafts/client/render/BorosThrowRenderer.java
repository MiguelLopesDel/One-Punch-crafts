package com.onepunchcrafts.client.render;

import com.onepunchcrafts.network.packet.BorosThrowVfxPacket;
import com.onepunchcrafts.runtime.combat.BorosThrowRules;
import com.onepunchcrafts.runtime.combat.BorosNpcBrain.V;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

/** Finite victim animation state, pressure wake and a small capped trail of flying fragments. */
@Mod.EventBusSubscriber(modid="onepunchcrafts",value=Dist.CLIENT)
public final class BorosThrowRenderer {
    public record Flight(Vec3 point,Vec3 launch,int age,long at) {
        public float age(float partial){return age+Minecraft.getInstance().level.getGameTime()-at+partial;}
    }
    private record Wake(Vec3 from,Vec3 to,long at) {}
    private record Fragment(Vec3 origin,Vec3 velocity,long at) {}
    private static final Map<Integer,Flight> FLIGHTS=new HashMap<>();
    private static final List<Wake> WAKES=new ArrayList<>();
    private static final List<Fragment> FRAGMENTS=new ArrayList<>();
    private static net.minecraft.client.multiplayer.ClientLevel world;
    public static Flight flight(int id){return FLIGHTS.get(id);}
    private static void clear(){FLIGHTS.clear();WAKES.clear();FRAGMENTS.clear();}
    public static void accept(BorosThrowVfxPacket packet) {
        var mc=Minecraft.getInstance();if(mc.level==null)return;
        if(world!=mc.level){clear();world=mc.level;}
        long now=mc.level.getGameTime();var old=FLIGHTS.get(packet.victim());
        if(old!=null) {
            WAKES.add(new Wake(old.point().add(0,.9,0),packet.point().add(0,.9,0),now));
        }
        if(packet.done()) {
            FLIGHTS.remove(packet.victim());
            if(mc.player!=null && packet.victim()==mc.player.getId())mc.player.setDeltaMovement(mc.player.getDeltaMovement().scale(.25));
        } else {
            if(FLIGHTS.size()>64)FLIGHTS.clear();
            FLIGHTS.put(packet.victim(),new Flight(packet.point(),packet.launch(),packet.age(),now));
            if(mc.player!=null && packet.victim()==mc.player.getId())apply(mc.player,packet.launch(),packet.age());
        }
        for(var block:packet.debris().stream().limit(6).toList()) {
            int seed=block.hashCode();
            Vec3 direction=packet.launch().normalize().scale(.25).add(VfxQuadBatch.hash(seed)-.5,.15+VfxQuadBatch.hash(seed+1)*.3,VfxQuadBatch.hash(seed+2)-.5);
            FRAGMENTS.add(new Fragment(Vec3.atCenterOf(block),direction,now));
        }
        while(WAKES.size()>96)WAKES.remove(0);
        while(FRAGMENTS.size()>192)FRAGMENTS.remove(0);
    }
    private static void apply(net.minecraft.client.player.LocalPlayer player,Vec3 launch,int age) {
        V velocity=BorosThrowRules.velocity(new V(launch.x,launch.y,launch.z),age);
        player.setDeltaMovement(velocity.x(),velocity.y(),velocity.z());player.fallDistance=0;
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.START)return;
        var mc=Minecraft.getInstance();if(mc.level==null || mc.level!=world){clear();world=mc.level;return;}
        long now=mc.level.getGameTime();
        FLIGHTS.entrySet().removeIf(e->e.getValue().age(0)>=BorosThrowRules.TICKS || now-e.getValue().at()>8);
        if(mc.player!=null) {
            var flight=FLIGHTS.get(mc.player.getId());
            if(flight!=null && !mc.isPaused())apply(mc.player,flight.launch(),(int)flight.age(0));
        }
        WAKES.removeIf(w->now-w.at()>8);FRAGMENTS.removeIf(f->now-f.at()>12);
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES || world==null || world!=Minecraft.getInstance().level)return;
        long now=world.getGameTime();float partial=event.getPartialTick();
        try(var batch=VfxQuadBatch.begin(event,BorosStrikeRenderType.SURFACE)) {
            for(var w:WAKES) {
                float fade=Math.max(0,1-(now-w.at()+partial)/8f);
                if(batch.camera().distanceToSqr(w.to())>128*128)continue;
                batch.strip(w.from(),w.to(),.07f,.9f,.94f,1,fade*.25f);
            }
            for(var entry:FLIGHTS.entrySet()) {
                var entity=world.getEntity(entry.getKey());if(entity==null || entity==Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson())continue;
                Vec3 point=entity.getPosition(partial).add(0,.9,0),back=entry.getValue().launch().normalize().scale(-2.5);
                var side=VfxQuadBatch.stableSide(back).scale(.4);
                for(int i=-1;i<=1;i++)batch.strip(point.add(side.scale(i)),point.add(side.scale(i)).add(back),.025f,1,1,1,.35f);
            }
            for(var f:FRAGMENTS) {
                double age=now-f.at()+partial;float fade=(float)Math.max(0,1-age/12);
                Vec3 point=f.origin().add(f.velocity().scale(age)).add(0,-.025*age*age,0);
                if(batch.camera().distanceToSqr(point)>96*96)continue;
                Vec3 a=point.add(-.09,0,0),b=point.add(.08,.04,.02),c=point.add(0,.14,-.04);
                batch.quad(a,b,c,c,.48f,.45f,.42f,fade);
            }
        }
    }
    private BorosThrowRenderer() {}
}
