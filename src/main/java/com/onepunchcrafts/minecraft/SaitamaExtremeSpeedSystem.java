package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.runtime.combat.BorosTerrainSweep;
import com.onepunchcrafts.runtime.combat.SaitamaTraversalMath;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.WeakHashMap;

/** Extreme Speed prepares a real corridor without erasing ground or trusting client block lists. */
@Mod.EventBusSubscriber(modid="onepunchcrafts")
public final class SaitamaExtremeSpeedSystem {
    public static final int FORWARD=1,BACK=2,LEFT=4,RIGHT=8,JUMP=16,DIVE=32;
    private record Input(int keys,float yaw,long tick) {}
    private record Budget(long tick,int used) {}
    private static final WeakHashMap<ServerPlayer,Input> INPUT=new WeakHashMap<>();
    private static final WeakHashMap<ServerPlayer,Budget> BUDGET=new WeakHashMap<>();
    private SaitamaExtremeSpeedSystem() {}
    public static boolean active(Player p) {
        return p!=null && p.isAlive() && !p.isSpectator() && !p.isPassenger() && HelpUtility.extremeSpeedActivated(p);
    }
    public static boolean submerged(Player p) {
        return p.isInWaterOrBubble() || p.isInLava() || p.isInFluidType();
    }
    public static void input(ServerPlayer p,int flags,float yaw) {
        if(!active(p) || !Float.isFinite(yaw))return;
        INPUT.put(p,new Input(flags&63,yaw,p.level().getGameTime()));
        prepareIntent(p);
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event) {
        if(event.phase==TickEvent.Phase.START && event.player instanceof ServerPlayer p) {
            if(active(p))prepareIntent(p);else {INPUT.remove(p);BUDGET.remove(p);}
        }
    }
    public static void prepareIntent(ServerPlayer p) {
        if(!active(p))return;
        Input input=INPUT.get(p);long now=p.level().getGameTime();
        int keys=input!=null && now-input.tick>=0 && now-input.tick<8?input.keys:0;
        Vec3 motion=p.getDeltaMovement();
        double vertical=SaitamaTraversalMath.ascent(motion.y,submerged(p),
                (keys&JUMP)!=0,(keys&DIVE)!=0);
        if(vertical!=motion.y)p.setDeltaMovement(motion.x,vertical,motion.z);
        int forward=((keys&FORWARD)!=0?1:0)-((keys&BACK)!=0?1:0);
        int strafe=((keys&RIGHT)!=0?1:0)-((keys&LEFT)!=0?1:0);
        Vec3 direction;
        if(forward!=0 || strafe!=0) {
            double yaw=Math.toRadians(input.yaw);
            direction=new Vec3(-Math.sin(yaw)*forward-Math.cos(yaw)*strafe,0,
                    Math.cos(yaw)*forward-Math.sin(yaw)*strafe).normalize();
        } else {
            if(motion.horizontalDistance()<0.08) {
                if((keys&JUMP)!=0 && vertical>0)prepareMotion(p,new Vec3(0,vertical,0));
                return;
            }
            direction=motion.multiply(1,0,1).normalize();
        }
        double estimated=Math.min(SaitamaTraversalMath.MAX_STEP,Math.max(1,
                Math.max(motion.horizontalDistance(),p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)*3)));
        prepareMotion(p,direction.scale(estimated).add(0,Math.max(0,vertical),0));
    }
    public static void prepareMotion(ServerPlayer p,Vec3 movement) {
        if(!active(p) || movement.lengthSqr()<0.000001)return;
        long now=p.level().getGameTime();Budget old=BUDGET.get(p);
        int used=old!=null && old.tick==now?old.used:0;
        if(used>=SaitamaTraversalMath.BLOCK_BUDGET)return;
        var box=p.getBoundingBox();
        var world=new LoadedTerrainDestruction(p,box.minY);
        var result=SaitamaTraversalMath.clear(world,new BorosTerrainSweep.Box(box.minX,box.minY,box.minZ,
                box.maxX,box.maxY,box.maxZ),movement.x,movement.y,movement.z,SaitamaTraversalMath.BLOCK_BUDGET-used);
        BUDGET.put(p,new Budget(now,used+result.coreAttempts()));
        world.flush();
    }
}
