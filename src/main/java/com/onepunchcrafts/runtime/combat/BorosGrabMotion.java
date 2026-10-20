package com.onepunchcrafts.runtime.combat;

import java.util.Random;
import com.onepunchcrafts.runtime.combat.BorosNpcBrain.V;
import com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.Route;

/** Momentum and occasional maneuvers; contains no destinations or arena steering. */
public final class BorosGrabMotion {
    private final Random random;
    private final Route style;
    private Route phase;
    private double yaw,targetYaw,remaining,offset,pitch;
    private int turnSide;

    public BorosGrabMotion(long seed,double yaw,Route style) {
        random=new Random(seed);this.yaw=targetYaw=yaw;this.style=style;
        turnSide=random.nextBoolean()?1:-1;
        phase=style==Route.MIXED?Route.EARTH:style;
        remaining=48+random.nextInt(49);offset=heightOffset();
    }
    private double heightOffset() {
        return phase==Route.AIR?32+random.nextInt(113):phase==Route.SURFACE?-.6:-16-random.nextInt(65);
    }
    public void travelled(double distance) {travelled(distance,BorosNpcGrappleRules.FIRST_IMPACT);}
    public void travelled(double distance,int actionAge) {
        remaining-=Math.max(0,distance);
        // A punch initiates the maneuver; the following frames smoothly carry its momentum.
        if(remaining>0 || !BorosNpcGrappleRules.impact(actionAge))return;
        targetYaw=yaw+turnSide*(45+random.nextInt(66));
        if(random.nextInt(4)!=0)turnSide=-turnSide;
        if(style==Route.MIXED)phase=switch(random.nextInt(3)){case 0->Route.SURFACE;case 1->Route.EARTH;default->Route.AIR;};
        offset=heightOffset();remaining=48+random.nextInt(49);
    }
    public Route phase(){return phase;}
    public V horizontal() {
        double radians=Math.toRadians(yaw);
        return new V(-Math.sin(radians),0,Math.cos(radians));
    }
    public V direction(double ground,double y,double captureY,double minY,double maxY) {
        yaw+=BorosNpcBrain.clamp(targetYaw-yaw,-3,3);
        double height=ground+offset;
        if(phase==Route.AIR)height=Math.max(height,captureY);
        height=BorosNpcBrain.clamp(height,minY+12,maxY-12);
        double desired=Math.atan2((height-y)*.25,1);
        pitch+=BorosNpcBrain.clamp(desired-pitch,-Math.toRadians(3),Math.toRadians(3));
        var flat=horizontal();
        return new V(flat.x()*Math.cos(pitch),Math.sin(pitch),flat.z()*Math.cos(pitch));
    }
}
