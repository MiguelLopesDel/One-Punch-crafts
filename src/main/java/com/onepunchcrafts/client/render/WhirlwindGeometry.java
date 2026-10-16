package com.onepunchcrafts.client.render;

/** Thin crescents in aim-relative coordinates, shared with the visual preview. */
public final class WhirlwindGeometry {
    private WhirlwindGeometry() {}
    public record Point(double x, double y, double z) {}

    public static Point armSample(double ticks, int hand, int strand, double along) {
        double phase = ticks * 0.9 + strand * 1.9 + hand * 1.5;
        double theta = phase - 1.1 + along * 2.2;
        double radius = 0.24 + strand * 0.055;
        return new Point(Math.cos(theta) * radius, 0.55 + (along - 0.5) * 0.35,
                Math.sin(theta) * radius);
    }

    public static Point sample(double ageTicks, double range, double rollDegrees, double along) {
        double progress = Math.max(0, Math.min(1, ageTicks / 3.0));
        double reach = range * (0.18 + 0.82 * Math.sqrt(progress));
        double theta = -1.5 + along * 3.0;
        double lateral = Math.sin(theta) * (0.35 + reach * 0.28);
        double angle = Math.toRadians(rollDegrees);
        return new Point(lateral * Math.cos(angle), lateral * Math.sin(angle),
                reach * (0.65 + Math.cos(theta) * 0.35));
    }
}
