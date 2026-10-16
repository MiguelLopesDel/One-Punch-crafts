package com.onepunchcrafts.client.render;

/**
 * Shapes of the God Slayer Instant Attack's storm, shared by the game and the offline preview: short
 * aggressive crescents around whoever is struck (several per blow, each at its own angle, so a few
 * blows read as dozens), straight speed lines crossing the storm, the white star of a landing blow,
 * and the fragmented ring of the instant finish. Everything is relative to a centre; every piece
 * lives a tick or two, so nothing lingers into an aura.
 */
public final class GodSlayerGeometry {
    private GodSlayerGeometry() {}

    public record Point(double x, double y, double z) {}

    /** The most crescents per struck point and speed lines a blow can throw (late in the storm). */
    public static final int CRESCENTS = 5;
    public static final int SPEED_LINES = 7;
    /** Fragments of the finishing ring. */
    public static final int RING_FRAGMENTS = 10;
    /**
     * How long a blow's crescents and lines last, in ticks. Unlike a technique whose blows must be
     * counted one by one, the storm should read as dozens of attacks at once: each blow's marks
     * overlap the next blow's, but faint (see {@link #fade}), so the storm thickens without smearing.
     */
    public static final double BLOW_LIFE = 3;

    /** Crescents around each struck point for blow `index`: the storm thickens as it goes on (2 to 5). */
    public static int crescentsFor(int index) {
        return Math.min(CRESCENTS, 2 + index / 4);
    }

    /** Speed lines for blow `index` (3 to 7). */
    public static int speedLinesFor(int index) {
        return Math.min(SPEED_LINES, 3 + index / 3);
    }

    /** Opacity of a blow's marks `age` ticks after it: sharp at once, nearly gone by the next blow. */
    public static double fade(double age) {
        if (age < 0 || age > BLOW_LIFE) return 0;
        // power 1.5: still about half between two blows (no flicker), under a fifth by the next one
        return Math.pow(1 - age / BLOW_LIFE, 1.5);
    }

    /**
     * A point of crescent `seed` at `along` in [0, 1], around a struck point: an arc of about 125°
     * and 0.55–0.8 blocks radius, tilted at an angle of its own, set a little off the centre.
     */
    public static Point crescent(int seed, double along) {
        double yaw = hash(seed, 1) * Math.PI * 2;
        double pitch = (hash(seed, 2) - 0.5) * Math.PI;
        double roll = hash(seed, 3) * Math.PI * 2;
        double radius = 0.55 + 0.25 * hash(seed, 4);
        double theta = -1.1 + 2.2 * clamp(along) + roll;
        // the arc in its own plane, then turned by pitch and yaw
        double x = Math.cos(theta) * radius, y = Math.sin(theta) * radius, z = 0;
        double y2 = y * Math.cos(pitch) - z * Math.sin(pitch), z2 = y * Math.sin(pitch) + z * Math.cos(pitch);
        double x3 = x * Math.cos(yaw) + z2 * Math.sin(yaw), z3 = -x * Math.sin(yaw) + z2 * Math.cos(yaw);
        double offset = 0.25 * hash(seed, 5);
        return new Point(x3 + offset * Math.cos(yaw), y2, z3 + offset * Math.sin(yaw));
    }

    /** One end (`end` 0 or 1) of speed line `seed`: a short straight streak, about 1.8 blocks, through the storm. */
    public static Point speedLine(int seed, int end, double radius) {
        double yaw = hash(seed, 11) * Math.PI * 2;
        double rise = (hash(seed, 12) - 0.5) * 0.6;
        double across = (hash(seed, 13) - 0.5) * radius * 0.8;
        double half = 0.9 * (end == 0 ? -1 : 1);
        double dx = Math.cos(yaw), dz = Math.sin(yaw);
        return new Point(dx * half - dz * across, rise * half + (hash(seed, 14) - 0.5) * 0.8, dz * half + dx * across);
    }

    /** Direction of ray `k` of a landing blow's white star (four rays, turned per blow). */
    public static Point star(int seed, int k) {
        double angle = hash(seed, 21) * Math.PI + k * Math.PI / 2;
        return new Point(Math.cos(angle), Math.sin(angle), 0);
    }

    /**
     * A point of finishing ring fragment `k` at `along` in [0, 1], `age` ticks after the finish:
     * a broken ring racing outward to a little beyond the storm's `radius`, at chest height.
     */
    public static Point ring(int k, double along, double age, double radius) {
        double span = Math.PI * 2 / RING_FRAGMENTS;
        double theta = k * span + clamp(along) * span * 0.62;
        double r = 0.6 + (radius * 1.15 - 0.6) * (1 - Math.exp(-age / 2.5));
        return new Point(Math.cos(theta) * r, 1.1, Math.sin(theta) * r);
    }

    /** A deterministic value in [0, 1) for a seed and a channel. */
    static double hash(int seed, int channel) {
        long h = seed * 0x9E3779B97F4A7C15L + channel * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) / (double) (1L << 53);
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
