package com.onepunchcrafts.runtime.combat;

/** Shared deterministic propulsion; values are blocks per simulation tick. */
public final class BorosPropulsionMath {
    public static final int FORWARD=1,BACK=2,LEFT=4,RIGHT=8,UP=16,DOWN=32,BOOST=64;
    public record Motion(double x,double y,double z,double speed) {}
    private BorosPropulsionMath() {}
    public static Motion step(int form,float yaw,float pitch,int keys,double x,double y,double z,double speed) {
        double yr=Math.toRadians(Float.isFinite(yaw)?yaw:0),pr=Math.toRadians(Float.isFinite(pitch)?pitch:0);
        int f=((keys&FORWARD)!=0?1:0)-((keys&BACK)!=0?1:0);
        int s=((keys&RIGHT)!=0?1:0)-((keys&LEFT)!=0?1:0);
        int v=((keys&UP)!=0?1:0)-((keys&DOWN)!=0?1:0);
        double dx=-Math.sin(yr)*Math.cos(pr)*f-Math.cos(yr)*s;
        double dy=-Math.sin(pr)*f+v,dz=Math.cos(yr)*Math.cos(pr)*f-Math.sin(yr)*s;
        double dl=Math.sqrt(dx*dx+dy*dy+dz*dz),ml=Math.sqrt(x*x+y*y+z*z);
        if(!Double.isFinite(ml) || !Double.isFinite(speed)){x=y=z=speed=0;ml=0;}
        if(dl<0.001)return new Motion(x*.62,y*.62,z*.62,speed*.62);
        dx/=dl;dy/=dl;dz/=dl;
        boolean boost=(keys&BOOST)!=0;
        double cap=boost ? switch(form){case 2->28;case 1->16;default->8;}
                : switch(form){case 2->3;case 1->2;default->1.3;};
        double acceleration=boost ? switch(form){case 2->0.35;case 1->0.22;default->0.12;} : 0.25;
        double dot=ml<0.01?1:(x*dx+y*dy+z*dz)/ml;
        if(dot<0.25)speed*=0.8;
        // Releasing sprint returns to cruise smoothly, instead of instantly clipping momentum.
        speed=speed>cap ? Math.max(cap,speed-0.45) : Math.min(cap,speed+acceleration);
        double turn=0.42;
        double nx=ml<0.01?dx:x/ml*(1-turn)+dx*turn;
        double ny=ml<0.01?dy:y/ml*(1-turn)+dy*turn;
        double nz=ml<0.01?dz:z/ml*(1-turn)+dz*turn;
        double norm=Math.sqrt(nx*nx+ny*ny+nz*nz);
        return new Motion(nx/norm*speed,ny/norm*speed,nz/norm*speed,speed);
    }
}
