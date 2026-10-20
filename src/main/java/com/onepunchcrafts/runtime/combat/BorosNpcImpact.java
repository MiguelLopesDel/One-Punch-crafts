package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.runtime.combat.BorosNpcBrain.V;
import com.onepunchcrafts.runtime.combat.BorosNpcRules.Action;

/** Authored launch velocities; the target's existing resistance remains authoritative. */
public final class BorosNpcImpact {
    private BorosNpcImpact() {}
    public static double reach(Action action,int age) {
        return action==Action.AERIAL_KNEE?4.4:action==Action.KICK || action==Action.RUSH && age==18?4.2
                :action==Action.CROSS?3.6:3.3;
    }
    public static double contactCone(Action action,int age) {
        return action==Action.KICK || action==Action.RUSH && age==18?.25:action==Action.JAB?.55:.4;
    }
    public static V rangedImpulse(boolean cannon,int form,V direction,double resistance) {
        double r=BorosNpcBrain.clamp(resistance,0,1);
        return direction.unit().mul((cannon?(form==2?4.5:2.8):.3)*r)
                .add(new V(0,(cannon?1.1:.08)*r,0));
    }
    public static V impulse(Action action,int age,int form,V horizontal,double resistance){
        double r=BorosNpcBrain.clamp(resistance,0,1);
        if(action==Action.AERIAL_KNEE)return horizontal.unit().mul(3*r).add(new V(0,6*r,0));
        if(action==Action.KICK || action==Action.RUSH && age==18)
            return horizontal.unit().mul((form==2?3.5:1.6)*r).add(new V(0,(form==2?2.4:.5)*r,0));
        if(action==Action.CROSS && form>0)
            return horizontal.unit().mul((form==2?3:1.8)*r).add(new V(0,(form==2?1.4:.65)*r,0));
        return horizontal.unit().mul(.18*r);
    }
}
