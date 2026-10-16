package com.onepunchcrafts.client.render;

/** Shared ribbon silhouette for the game and the offline visual preview. */
public final class WaterStreamGeometry {
    private WaterStreamGeometry() {}
    public record Point(double x, double y, double z) {}

    /** Small residual roll develops after the hand passes; it does not move the player. */
    public static double residualCurl(double ageTicks, double along) {
        double age = Math.max(0, Math.min(12, ageTicks));
        return Math.sin(along * Math.PI * 2.5 + age * 0.22) * Math.sin(along * Math.PI) * age * 0.018;
    }

    public static Point sample(double ticks, int hand, int ribbon, double t, boolean attack) {
        double phase = ticks * 0.16 + ribbon * Math.PI + hand * 1.7;
        double angle = phase + t * Math.PI * 2.1;
        double radius = 0.18 + Math.sin(t * Math.PI) * (attack ? 0.13 : 0.055);
        return new Point(Math.cos(angle) * radius, 0.22 + t * 0.62,
                Math.sin(angle) * radius + Math.sin(t * Math.PI * 2 + phase) * 0.04);
    }
}
