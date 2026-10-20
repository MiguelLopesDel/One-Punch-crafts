package com.onepunchcrafts.runtime.combat;

/** Speed-driven heat shared by terrain, fire, water contact and rendering. */
public final class BorosHeatMath {
    private BorosHeatMath() {}
    public static double intensity(double speed) {
        if (!Double.isFinite(speed)) return 0;
        return Math.pow(Math.max(0, Math.min(1, (speed-.75)/27.25)), .65);
    }
    public static double lifetime(double intensity) { return 40+120*clamp(intensity); }
    public static double remaining(double age, double intensity) {
        return Math.max(0, Math.min(1, 1-age/lifetime(intensity)));
    }
    public static int burnSeconds(double speed) {
        double heat=intensity(speed);
        return heat < .15 ? 0 : (int)Math.ceil(4+8*heat);
    }
    public static float[] color(double age) { return color(age, 1); }
    public static float[] color(double age, double intensity) {
        double heat=clamp(intensity);
        double t=1-remaining(age,heat);
        double flash=Math.max(0,1-age/(6+16*heat));
        return new float[]{(float)(1-t*.55),(float)(.045+flash*.92*heat),
                (float)(.008+flash*.26*heat),(float)(.58*(1-t)*heat)};
    }
    private static double clamp(double value) { return Double.isFinite(value)?Math.max(0,Math.min(1,value)):0; }
}
