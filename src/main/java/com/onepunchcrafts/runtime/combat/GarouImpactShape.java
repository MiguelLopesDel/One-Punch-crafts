package com.onepunchcrafts.runtime.combat;

/** Connected, aim-oriented impact volume with an irregular rim instead of a cuboid cutout. */
public final class GarouImpactShape {
    private GarouImpactShape() {}
    public static boolean contains(double x,double y,double z,double ax,double ay,double az,double radius,long seed) {
        if(!Double.isFinite(radius) || radius<=0)return false;
        double length=Math.sqrt(ax*ax+ay*ay+az*az);
        if(!Double.isFinite(length) || length<1e-8)return false;
        ax/=length;ay/=length;az/=length;
        double along=x*ax+y*ay+z*az;
        double radial=Math.sqrt(Math.max(0,x*x+y*y+z*z-along*along));
        double sx=-az,sz=ax,side=Math.sqrt(sx*sx+sz*sz);
        if(side<1e-6){sx=1;sz=0;side=1;}
        sx/=side;sz/=side;
        double upX=ay*sz,upY=az*sx-ax*sz,upZ=-ay*sx;
        double theta=Math.atan2(x*upX+y*upY+z*upZ,x*sx+z*sz);
        double phi=Math.atan2(radial,along);
        double phase=(seed&65535)*0.0000958738;
        double rim=1+0.12*Math.sin(theta*3+phase)+0.07*Math.sin(phi*5-phase)
                +0.05*Math.sin(theta*7+phi*3+phase*2);
        double normalized=Math.sqrt(radial*radial/(radius*radius)
                +along*along/(radius*radius*1.44));
        return normalized<=rim;
    }
}
