package com.onepunchcrafts.runtime.combat;

/** Surface and traversal policy shared by Minecraft hooks and the voxel simulation. */
public final class SaitamaTraversalMath {
    public static final double MAX_STEP=48;
    public static final int BLOCK_BUDGET=1536;
    private SaitamaTraversalMath() {}
    public static boolean supportsFluid(double feet,double surface,boolean exposed,boolean diving) {
        return !diving && exposed && Double.isFinite(feet) && Double.isFinite(surface)
                && feet>=surface-0.035;
    }
    public static boolean preservesFloor(double shapeTop,double feet) {
        return shapeTop<=feet+0.001;
    }
    public static double ascent(double vertical,boolean submerged,boolean jump,boolean dive) {
        return submerged && jump && !dive?Math.max(0.42,vertical):vertical;
    }
    public static double[] limit(double x,double y,double z) {
        double length=Math.sqrt(x*x+y*y+z*z);
        if(!Double.isFinite(length))return new double[]{0,0,0};
        double scale=length>MAX_STEP?MAX_STEP/length:1;
        return new double[]{x*scale,y*scale,z*scale};
    }
    public static BorosTerrainSweep.Result clear(BorosTerrainSweep.World world,BorosTerrainSweep.Box body,
                                                double x,double y,double z,int budget) {
        double[] motion=limit(x,y,z);
        return BorosTerrainSweep.clear(world,body,motion[0],Math.max(0,motion[1]),motion[2],2,budget,0,0);
    }
}
