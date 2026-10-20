package com.onepunchcrafts.runtime.combat;

/** Shared world-space geometry for the renderer and offline visual inspection. */
public final class BorosFlightVisualMath {
    private BorosFlightVisualMath() {}
    public static double[] heatedCorner(double x,double y,double z,int corner,double time,double heat) {
        double cx=x+((corner&1)==0?-0.012:1.012);
        double cy=y+((corner&2)==0?-0.012:1.012);
        double cz=z+((corner&4)==0?-0.012:1.012);
        double wave=Math.sin(time*0.65+x*2.1+z*1.7+corner*0.8)*0.12*heat;
        return new double[]{cx+wave,cy+wave*0.4,cz-wave};
    }
    public static double auraRadius(double angle,double age,double heat) {
        return (0.48+0.11*Math.sin(angle*5-age*0.9))*(0.7+heat*0.5);
    }
}
