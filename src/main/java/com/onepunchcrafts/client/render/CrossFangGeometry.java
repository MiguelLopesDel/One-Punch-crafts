package com.onepunchcrafts.client.render;

/**
 * Shapes of the Cross Fang Dragon Slayer Fist, in the caster's body frame (x right, y up from the
 * feet, z forward), shared by the game and the offline preview.
 *
 * <p>Water and wind stay apart in character: water is one smooth continuous strand, wind is cut into
 * sharp fragments. The double helix wraps the torso during the flow and, as the assault speeds up,
 * leans forward along the arms; at the peak, fang-shaped arcs from both sides cross each other and
 * converge on the impact point.
 */
public final class CrossFangGeometry {
    private CrossFangGeometry() {}

    public record Point(double x, double y, double z) {
        Point plus(Point o) { return new Point(x + o.x, y + o.y, z + o.z); }
        Point scale(double k) { return new Point(x * k, y * k, z * k); }
        static Point lerp(Point a, Point b, double t) { return a.scale(1 - t).plus(b.scale(t)); }
    }

    /**
     * Where the fangs converge when nothing is hit: the face of an opponent held by the assault (its
     * centre 1.4 ahead), at chest height. A real hit converges on the contact point instead.
     */
    public static final Point IMPACT = new Point(0, 1.35, 1.1);
    /** Fang arcs: two water ones from the left, two wind ones from the right. */
    public static final int FANGS = 4;
    public static final int STREAKS = 6;
    /** How far ahead of the eyes a blow's mark lands: on the face of the target the assault holds. */
    public static final double BLOW_REACH = 1.05;
    /** A blow's mark lasts less than the shortest gap between blows, so each one is seen alone. */
    public static final int BLOW_TICKS = 3;

    /** How fast the helix turns at a given assault progress (radians per tick). */
    public static double spin(double progress) {
        return 0.45 + 1.4 * clamp(progress);
    }

    /**
     * A point of one helix strand (0 water, 1 wind, half a turn apart) at `along` in [0, 1], `ticks`
     * into the technique, with the assault `progress` in [0, 1] (0 during the flow).
     */
    public static Point helix(double ticks, double progress, int strand, double along) {
        double p = clamp(progress);
        double s = clamp(along);
        // the axis: up the torso during the flow, then bending forward along the arms
        Point upright = new Point(0, 0.3 + 1.6 * s, -0.05);
        Point forward = new Point(0, 0.75 + 0.6 * s, -0.1 + 1.25 * s * s);
        Point centre = Point.lerp(upright, forward, p);
        double theta = ticks * spin(p) + s * Math.PI * 2 * 2.25 + strand * Math.PI;
        double radius = 0.5 * (1 - 0.45 * s * p) + 0.04 * Math.sin(ticks * 0.7 + s * 9);
        // ring around the axis: horizontal while upright, facing forward once it leans
        double cx = Math.cos(theta), sn = Math.sin(theta);
        Point ring = Point.lerp(new Point(cx, 0, sn), new Point(cx, sn, 0), p);
        double length = Math.sqrt(ring.x * ring.x + ring.y * ring.y + ring.z * ring.z);
        return centre.plus(ring.scale(radius / Math.max(1e-6, length)));
    }

    /** The wind strand is cut into fragments: whether `along` falls in a cut piece (not a gap). */
    public static boolean windPiece(double ticks, double along) {
        // long thin blades with short gaps (not beads)
        double phase = along * 4.5 - ticks * 0.35;
        return phase - Math.floor(phase) < 0.72;
    }

    /**
     * Where fang `k` starts: around the impact like the corners of a closing jaw (upper and lower,
     * water on the left k 0-1, wind on the right k 2-3), a little before it. Fangs bite the impact
     * point; they are not beams thrown from the caster's shoulders.
     */
    public static Point fangStart(int k, Point impact) {
        double side = k < 2 ? -1 : 1;
        boolean high = k % 2 == 0;
        return impact.plus(new Point(side * 1.5, high ? 1.25 : -1.15, -0.7));
    }

    /**
     * A point along fang `k` at `t` in [0, 1]: a crescent that swings across to the other side (water
     * and wind cross in an X) while keeping its height side, so upper fangs come down and lower fangs
     * come up onto `impact` like a closing jaw; seen from the side they stay open arcs.
     */
    public static Point fang(int k, double t, Point impact) {
        Point start = fangStart(k, impact);
        double side = k < 2 ? -1 : 1;
        boolean high = k % 2 == 0;
        Point control = impact.plus(new Point(-side * 1.3, high ? 0.35 : -0.35, -0.25));
        double u = clamp(t), a = (1 - u) * (1 - u), b = 2 * (1 - u) * u, c = u * u;
        return start.scale(a).plus(control.scale(b)).plus(impact.scale(c));
    }

    /** Half-width of a fang at `t`: a thick root tapering to a sharp tip at the impact. */
    public static double fangWidth(double t) {
        return 0.11 * Math.pow(1 - clamp(t), 0.6) + 0.008;
    }

    /**
     * A point of assault blow `index`'s crescent, `age` ticks after it, at `along` in [0, 1], in the
     * blow's frame (x across, y up, z along the blow) around where it lands: on the opponent the
     * assault holds in reach ({@link #BLOW_REACH} ahead). Successive blows cross at alternating angles.
     */
    public static Point blow(int index, double age, double along) {
        double roll = (index % 2 == 0 ? -1 : 1) * 0.7 + index * 0.25;
        // big at the contact, a little bigger with each blow as the assault builds; it widens as it fades
        double radius = 1.0 * Math.pow(1.08, index) * (1 + Math.max(0, age) * 0.12);
        double theta = -1.2 + 2.4 * clamp(along);
        double across = Math.sin(theta) * radius, rise = Math.cos(theta) * radius * 0.35;
        // it bulges toward the attacker, so the whole crescent stays in front of the target's face
        return new Point(across * Math.cos(roll) - rise * Math.sin(roll),
                across * Math.sin(roll) + rise * Math.cos(roll), -Math.cos(theta) * radius * 0.12);
    }

    /** Unit direction of radial streak `k` of the impact burst, around the forward axis. */
    public static Point streak(int k) {
        double angle = k * Math.PI * 2 / STREAKS + 0.3;
        // sprayed sideways and a little back: across the victim's view, not behind it
        return new Point(Math.cos(angle), Math.sin(angle), -0.2);
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
