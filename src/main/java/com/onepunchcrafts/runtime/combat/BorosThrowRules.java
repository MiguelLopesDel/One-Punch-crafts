package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.runtime.combat.BorosNpcBrain.V;

/** Finite physical launch, shared by server movement, animation and offline fixtures. */
public final class BorosThrowRules {
    public static final int TICKS=36;
    public static final double DAMAGE=3_000_000,MAX_DISTANCE=160;
    public static V velocity(V launch,int age) {
        return launch.mul(Math.pow(.985,Math.max(0,age))).add(new V(0,-Math.min(.8,age*.025),0));
    }
    public static double[] rotation(String bone,double age) {
        double recoil=Math.exp(-age*.16),flail=Math.sin(age*.8)*Math.exp(-age*.045);
        double[] degrees=switch(bone) {
            case "body"->new double[]{85+10*recoil-20*Math.max(0,Math.min(1,(age-18)/18)),0,10*Math.sin(age*.22)};
            case "head"->new double[]{-15-8*recoil,0,5*flail};
            case "rightArm"->new double[]{-20-15*recoil+10*flail,-8,45+10*recoil};
            case "leftArm"->new double[]{-35+12*flail,8,-52-8*recoil};
            case "rightLeg"->new double[]{-6-8*recoil+10*flail,0,12};
            case "leftLeg"->new double[]{8-10*flail,0,-10};
            default->new double[]{0,0,0};
        };
        for(int i=0;i<3;i++)degrees[i]=Math.toRadians(degrees[i]);return degrees;
    }
    private BorosThrowRules() {}
}
