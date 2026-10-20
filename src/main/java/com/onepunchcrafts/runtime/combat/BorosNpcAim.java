package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.runtime.combat.BorosNpcBrain.V;

/** Server facing and headless contact-cone checks use the same bounded rotation. */
public final class BorosNpcAim {
    public record Facing(double yaw,double pitch) {}
    private BorosNpcAim() {}
    public static Facing turn(double yaw,double pitch,V to,double maxTurn){
        double targetYaw=Math.toDegrees(Math.atan2(to.z(),to.x()))-90;
        double targetPitch=-Math.toDegrees(Math.atan2(to.y(),Math.hypot(to.x(),to.z())));
        double delta=((targetYaw-yaw)%360+540)%360-180;
        return new Facing(yaw+BorosNpcBrain.clamp(delta,-maxTurn,maxTurn),
                pitch+BorosNpcBrain.clamp(targetPitch-pitch,-maxTurn,maxTurn));
    }
    public static V direction(Facing facing){
        double yaw=Math.toRadians(facing.yaw()),pitch=Math.toRadians(facing.pitch());
        return new V(-Math.sin(yaw)*Math.cos(pitch),-Math.sin(pitch),Math.cos(yaw)*Math.cos(pitch));
    }
    public static double trackingTurn(int form){return form==2?100:form==1?70:40;}
    public static V shotTarget(V center,V velocity,int ticksToRelease){
        V lead=velocity.mul(Math.min(4,Math.max(0,ticksToRelease)));
        if(lead.length()>18)lead=lead.unit().mul(18);
        return center.add(lead);
    }
}
