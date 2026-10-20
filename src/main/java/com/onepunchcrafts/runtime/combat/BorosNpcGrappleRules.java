package com.onepunchcrafts.runtime.combat;

/** Shared grapple beats and interruption policy for the runtime and headless fixtures. */
public final class BorosNpcGrappleRules {
    public static final int CONTACT=5, FIRST_IMPACT=8, SECOND_IMPACT=11, THROW=525, END=535;
    public static final double RIDE_HEIGHT=.35, FORWARD=1.15;
    public static BorosNpcBrain.V anchor(BorosNpcBrain.V origin,BorosNpcBrain.V facing,double riderOffset) {
        var forward=new BorosNpcBrain.V(facing.x(),0,facing.z()).unit().mul(FORWARD);
        return origin.add(forward).add(new BorosNpcBrain.V(0,RIDE_HEIGHT+riderOffset,0));
    }
    public static final double DRIVE_BLOCKS_PER_SECOND=80, DRIVE_SPEED=DRIVE_BLOCKS_PER_SECOND/20.0, STEP=5;
    public static double speed(int age){return age<CONTACT?0:Math.min(DRIVE_SPEED, 1.6+2.4*Math.max(0,age-CONTACT)/120.0);}
    public static BorosNpcBrain.V launch(int form,BorosNpcBrain.V direction) {
        return direction.mul(form==2?8:6).add(new BorosNpcBrain.V(0,.35,0));
    }
    public record Screen(float desaturate,float flash,float vignette,float ripple) {}
    public static Screen screen(double milliseconds) {
        float fade=(float)Math.max(0,1-milliseconds/100);
        return new Screen(.95f*fade,milliseconds<35?.16f*fade:0,.55f*fade,.025f*fade);
    }
    public static int frameColor(double milliseconds) {
        return milliseconds<0 || milliseconds>100?0:milliseconds<35?0x99FFFFFF:0xBB08030C;
    }
    public static int frameBorder(int height){return Math.max(3,height/22);}
    public enum Route { AIR, EARTH, WATER, MIXED, SURFACE }
    public static final int PUNCH_INTERVAL=3;
    public static final double ARENA_RADIUS=256;
    public static final int CHUNK_RADIUS=4, EXTRA_CHUNKS=12, PENDING_CHUNKS=2, LOAD_WAIT_TICKS=10;
    public static boolean mayRequestChunk(int requested,long pending) {
        return requested<EXTRA_CHUNKS && pending<PENDING_CHUNKS;
    }
    public static Route chooseRoute(int roll) {
        return roll<20?Route.AIR:roll<55?Route.SURFACE:roll<85?Route.EARTH:Route.MIXED;
    }
    /** Follow a local height reference while preserving the current horizontal heading. */
    public static BorosNpcBrain.V followHeight(BorosNpcBrain.V to,double heightError) {
        var flat=new BorosNpcBrain.V(to.x(),0,to.z()).unit();
        double climb=BorosNpcBrain.clamp(heightError*.25,-2,2);
        return flat.add(new BorosNpcBrain.V(0,climb,0)).unit();
    }
    public static boolean insideArena(double minX,double minZ,double maxX,double maxZ,BorosNpcBrain.V center) {
        double x=Math.max(Math.abs(minX-center.x()),Math.abs(maxX-center.x()));
        double z=Math.max(Math.abs(minZ-center.z()),Math.abs(maxZ-center.z()));
        return x*x+z*z<=ARENA_RADIUS*ARENA_RADIUS;
    }
    public static int punchBeat(int age) {
        return age<FIRST_IMPACT?-1:FIRST_IMPACT+(Math.min(age,THROW-1)-FIRST_IMPACT)/PUNCH_INTERVAL*PUNCH_INTERVAL;
    }
    public static double punchPulse(double age) {
        int beat=punchBeat((int)Math.floor(age+1.5));
        return beat<0?0:Math.max(0,1-Math.abs(age-beat)/1.5);
    }
    public static double[] victimRotation(String bone,double age) {
        double hit=punchPulse(age),w=Math.sin(age*.4);
        double[] degrees=switch(bone) {
            case "body"->new double[]{18+14*hit,0,5*w};
            case "head"->new double[]{-20-26*hit,0,8*w};
            case "rightArm"->new double[]{-105+25*hit,0,25+12*hit};case "leftArm"->new double[]{-100+35*hit,0,-25-12*hit};
            case "rightLeg"->new double[]{-25-24*hit+12*w,0,8};case "leftLeg"->new double[]{-38-20*hit-12*w,0,-8};
            default->new double[]{0,0,0};
        };
        for(int i=0;i<3;i++)degrees[i]=Math.toRadians(degrees[i]);return degrees;
    }
    private BorosNpcGrappleRules() {}
    public static boolean impact(int age){return age>=FIRST_IMPACT && age<THROW && punchBeat(age)==age;}
    public static boolean orphaned(int age,boolean attached,boolean pendingContact) {
        return age>CONTACT && !attached && !pendingContact;
    }
    public static boolean release(boolean alive,boolean restrained,boolean active,boolean targetAlive,boolean attached,boolean sameLevel) {
        return !alive || restrained || !active || !targetAlive || !attached || !sameLevel;
    }
}
