package com.onepunchcrafts.runtime.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.function.IntBinaryOperator;

/**
 * Serious Table Flip (Saitama against cosmic Garou): he digs his fingers into the ground and flips a disc of
 * it like a table, with everything standing on it. The geometry here is shared by the server and every
 * client: which blocks lift, how the slab breaks into fragments, and where each fragment is at any tick.
 * The motion is closed-form, so nothing is simulated or synced per tick; only landings are the server's call.
 *
 * <p>The longer Z is held, the deeper the slab: it grows a {@link #BAND}-block layer at a time, each layer
 * sent and meshed while he still holds, so letting go flips at once. A fragment belongs to one layer and is
 * taken whole when its layer is, so no fragment ever grows after it was built. Fragments are a weighted
 * Voronoi split of each layer, from sites placed by position and seed alone: both sides find the same
 * fragments from the blocks they have, in any order.
 *
 * <p>Ticks are counted from the lift:
 * <ul>
 *   <li>until {@link #BREAK_TICK} the slab is one rigid plate, hinged on its far edge: it rises while the
 *       near edge, the one Saitama holds, swings up and over;</li>
 *   <li>then it breaks. Each fragment keeps part of the plate's swing, gets its own kick up, spread and
 *       tumble, and falls under gravity.</li>
 * </ul>
 */
public final class SeriousTableFlip {
    /** A disc a hundred blocks across. */
    public static final int RADIUS = 50;
    /** Layers of the slab: each one this thick, from one layer on a tap to MAX_DEPTH held. */
    public static final int BAND = 4, MAX_DEPTH = 24;
    /** How high above the ground what stands on the disc (trees, walls) is taken along. */
    public static final int MAX_STANDING = 24;
    /** Saitama grips the near edge this far ahead of his feet. */
    public static final double GRIP = 1.0;
    /** Ticks of the crouch before the grip holds; the earliest a flip can go. */
    public static final int GRIP_TICKS = 9;
    /** Holding, the slab grows a layer this often. */
    public static final int LAYER_TICKS = 10;
    /** Ticks of the heave animation after letting go. */
    public static final int HEAVE_TICKS = 14;
    public static final int BREAK_TICK = 12;
    /** Past upright: the table goes over, it does not just stand up. */
    public static final double FLIP_RADIANS = Math.toRadians(110);
    /** The hinge rises this much per tick until the break: the whole plate is thrown up, not only tilted. */
    public static final double RISE_PER_TICK = 1.0;
    /** Blocks per tick squared, as for entities. */
    public static final double GRAVITY = 0.08;
    public static final int MAX_FLIGHT_TICKS = 300;
    /** Fragment sites lie one per CELL × CELL column of each layer. */
    static final int CELL = 6;
    /** Share of the plate's swing a fragment keeps when it breaks free (the whole of it would fling it too far). */
    static final double KEPT_SWING = 0.02;
    static final double KICK_MIN = 0.15, KICK_MAX = 1.1, SPREAD = 0.2, FAN = 0.4, SCATTER = 0.5;
    /** Share of the plate's turn rate the pieces keep tumbling with, the way it was going over. */
    static final double KEPT_TURN = 0.3;

    private SeriousTableFlip() {}

    /** One flip: the disc's centre (cy is the ground level the hinge rests on), the facing, and the fracture seed. */
    public record Plan(double cx, double cy, double cz, double fx, double fz, long seed) {
        public Plan {
            double length = Math.hypot(fx, fz);
            if (!(length > 1e-9)) throw new IllegalArgumentException("No facing");
            fx /= length;
            fz /= length;
        }

        /** The disc ahead of a Saitama standing at (x, z) and facing (fx, fz), with the ground at y. */
        public static Plan ahead(double x, double groundY, double z, double fx, double fz, long seed) {
            double length = Math.hypot(fx, fz);
            if (!(length > 1e-9)) throw new IllegalArgumentException("No facing");
            double reach = RADIUS + GRIP;
            return new Plan(x + fx / length * reach, groundY, z + fz / length * reach, fx, fz, seed);
        }

        int ground() { return (int) Math.floor(cy); }
        double hingeX() { return cx + fx * RADIUS; }
        double hingeZ() { return cz + fz * RADIUS; }
        /** The hinge axis, up × facing: rotating about it by a positive angle lifts the near edge. */
        double axisX() { return fz; }
        double axisZ() { return -fx; }
    }

    /** Whether the block column at (x, z) lies in the disc. */
    public static boolean inDisc(Plan plan, int x, int z) {
        double dx = x + 0.5 - plan.cx(), dz = z + 0.5 - plan.cz();
        return dx * dx + dz * dz < (double) RADIUS * RADIUS;
    }

    /** The disc's columns, x-major: the order both sides list blocks in. */
    public static List<int[]> columns(Plan plan) {
        List<int[]> columns = new ArrayList<>();
        int x0 = (int) Math.floor(plan.cx() - RADIUS), x1 = (int) Math.ceil(plan.cx() + RADIUS);
        int z0 = (int) Math.floor(plan.cz() - RADIUS), z1 = (int) Math.ceil(plan.cz() + RADIUS);
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                if (inDisc(plan, x, z)) columns.add(new int[]{x, z});
        return columns;
    }

    // ---------------------------------------------------------------- layers and fragments

    /** The deepest the slab goes after holding for this many layers (1 on a tap). */
    public static int depth(int layers) { return Math.min(MAX_DEPTH, Math.max(1, layers) * BAND); }

    /** The layers grown after holding `ticks` from the start of the cast. */
    public static int layersAt(long ticks) {
        long grown = ticks < GRIP_TICKS ? 0 : (ticks - GRIP_TICKS) / LAYER_TICKS;
        return (int) Math.min(MAX_DEPTH / BAND, 1 + grown);
    }

    /** The layer a block height belongs to: -1 is the top {@link #BAND} blocks below the ground, 0 and up stand on it. */
    public static int band(Plan plan, int y) { return Math.floorDiv(y - plan.ground(), BAND); }

    /** A fragment's identity: its site's cell and its layer. */
    public static long key(int cellX, int cellZ, int band) {
        return ((long) (cellX & 0x1FFFFF) << 43) | ((long) (cellZ & 0x1FFFFF) << 22) | (band & 0x3FFFFF);
    }

    /** The fragment sites of one flip, each worked out once. */
    public static final class Sites {
        private final Plan plan;
        private final Map<Long, double[]> cache = new HashMap<>();

        public Sites(Plan plan) { this.plan = plan; }

        double[] get(int cellX, int cellZ, int band) {
            return cache.computeIfAbsent(key(cellX, cellZ, band), k -> site(plan, cellX, cellZ, band));
        }
    }

    /** The site of a cell in a layer: a jittered point and the weight that lets it claim farther blocks. */
    private static double[] site(Plan plan, int cellX, int cellZ, int band) {
        long h = plan.seed() ^ (cellX * 0x9E3779B97F4A7C15L) ^ (cellZ * 0xC2B2AE3D27D4EB4FL) ^ (band * 0x165667B19E3779F9L);
        SplittableRandom random = new SplittableRandom(h);
        double jitter = 0.15 + 0.7 * random.nextDouble(), jitter2 = 0.15 + 0.7 * random.nextDouble();
        return new double[]{(cellX + jitter) * CELL, (cellZ + jitter2) * CELL,
                random.nextDouble() * random.nextDouble() * CELL * CELL * 0.6};
    }

    /** The fragment a block belongs to: the best site of its layer among the nine nearest cells. */
    public static long fragmentOf(Plan plan, int x, int y, int z) { return fragmentOf(new Sites(plan), x, y, z); }

    public static long fragmentOf(Sites sites, int x, int y, int z) {
        Plan plan = sites.plan;
        int band = band(plan, y);
        int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
        double bx = x + 0.5, bz = z + 0.5;
        long best = 0;
        double bestScore = Double.POSITIVE_INFINITY;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                double[] s = sites.get(cx + dx, cz + dz, band);
                double score = (bx - s[0]) * (bx - s[0]) + (bz - s[1]) * (bz - s[1]) - s[2];
                if (score < bestScore) { bestScore = score; best = key(cx + dx, cz + dz, band); }
            }
        return best;
    }

    /**
     * Whether a fragment is in the slab after holding for this many layers. What stands on the ground is
     * always taken; below it, the slab reaches deepest under the middle of the disc and thins toward the
     * rim, like a lens, and a layer is taken where the slab reaches into it.
     */
    public static boolean taken(Plan plan, long key, int layers) { return taken(new Sites(plan), key, layers); }

    public static boolean taken(Sites sites, long key, int layers) {
        Plan plan = sites.plan;
        if (layers <= 0) return false;
        int band = (int) (key << 42 >> 42);
        if (band >= 0) return true;
        int cellX = (int) (key << 0 >> 43), cellZ = (int) (key << 21 >> 43);
        double[] s = sites.get(cellX, cellZ, band);
        double dx = s[0] - plan.cx(), dz = s[1] - plan.cz();
        double d2 = (dx * dx + dz * dz) / ((double) RADIUS * RADIUS);
        double reach = Math.max(BAND * 0.5, depth(layers) * Math.sqrt(Math.max(0, 1 - d2)));
        return -(band + 1) * BAND < reach;
    }

    /** The number of layers held at which a fragment is first taken; above {@link #MAX_DEPTH}/{@link #BAND} if never. */
    public static int takenFrom(Sites sites, long key) {
        int most = MAX_DEPTH / BAND;
        for (int layers = 1; layers <= most; layers++) if (taken(sites, key, layers)) return layers;
        return most + 1;
    }

    /** The lowest block height of a layer. */
    public static int bandBottom(Plan plan, int band) { return plan.ground() + band * BAND; }

    /** A piece of the slab: its blocks (indices into the flip's block list), the point it turns about,
     *  how far its blocks reach from it, and its own motion once it breaks free. */
    public record Fragment(int id, int[] blocks, double px, double py, double pz, double reach,
                           double vx, double vy, double vz, double ax, double ay, double az, double spin) {}

    /**
     * Groups blocks into fragments, in the order their first block appears. Blocks are added a layer at a
     * time; a fragment is complete when it first appears, so later layers only add fragments.
     */
    public static final class Fracture {
        private final Plan plan;
        private final Sites sites;
        private final List<int[]> blocks = new ArrayList<>();
        private final List<Fragment> fragments = new ArrayList<>();

        public Fracture(Plan plan) {
            this.plan = plan;
            this.sites = new Sites(plan);
        }

        public Plan plan() { return plan; }
        public Sites sites() { return sites; }
        public List<Fragment> fragments() { return fragments; }
        public int[] block(int index) { return blocks.get(index); }
        public int blockCount() { return blocks.size(); }

        /** Adds a layer's blocks; returns the fragments they made, in order. */
        public List<Fragment> add(int[][] added) {
            Map<Long, List<Integer>> groups = new java.util.LinkedHashMap<>();
            for (int[] b : added) {
                int index = blocks.size();
                blocks.add(b);
                groups.computeIfAbsent(fragmentOf(sites, b[0], b[1], b[2]), k -> new ArrayList<>()).add(index);
            }
            List<Fragment> made = new ArrayList<>();
            for (var entry : groups.entrySet()) {
                int[] members = entry.getValue().stream().mapToInt(Integer::intValue).toArray();
                Fragment fragment = fragment(fragments.size(), members, entry.getKey());
                fragments.add(fragment);
                made.add(fragment);
            }
            return made;
        }

        private Fragment fragment(int id, int[] members, long key) {
            double px = 0, py = 0, pz = 0;
            for (int i : members) { int[] b = blocks.get(i); px += b[0] + 0.5; py += b[1] + 0.5; pz += b[2] + 0.5; }
            px /= members.length; py /= members.length; pz /= members.length;
            double reach = 0;
            for (int i : members) {
                int[] b = blocks.get(i);
                double dx = b[0] + 0.5 - px, dy = b[1] + 0.5 - py, dz = b[2] + 0.5 - pz;
                reach = Math.max(reach, Math.sqrt(dx * dx + dy * dy + dz * dz));
            }
            return breakFree(plan, id, members, px, py, pz, reach + 0.87, new SplittableRandom(plan.seed() ^ (key * 0x9E3779B97F4A7C15L)));
        }
    }

    /** The motion a fragment leaves the plate with: part of the swing, a kick up, an outward spread, a tumble. */
    private static Fragment breakFree(Plan plan, int id, int[] members, double px, double py, double pz, double reach,
                                      SplittableRandom random) {
        double[] at = rigid(plan, BREAK_TICK, px, py, pz);
        double[] before = rigid(plan, BREAK_TICK - 1, px, py, pz);
        // the plate's own velocity at the break, of which the swing is mostly lost
        double vx = (at[0] - before[0]) * KEPT_SWING;
        double vy = RISE_PER_TICK + (at[1] - before[1] - RISE_PER_TICK) * KEPT_SWING;
        double vz = (at[2] - before[2]) * KEPT_SWING;
        vy += KICK_MIN + random.nextDouble() * (KICK_MAX - KICK_MIN);
        double ox = px - plan.cx(), oz = pz - plan.cz();
        double out = Math.hypot(ox, oz);
        double spread = random.nextDouble() * SPREAD;
        if (out > 1e-6) { vx += ox / out * spread; vz += oz / out * spread; }
        // the rubble fans out sideways, each side away from the middle of the throw
        double side = ((px - plan.cx()) * plan.axisX() + (pz - plan.cz()) * plan.axisZ()) / RADIUS;
        double fan = (side + (random.nextDouble() - 0.5) * 0.5) * FAN;
        // and every piece its own way, so the rain opens up instead of keeping the slab's shape
        vx += plan.axisX() * fan + (random.nextDouble() - 0.5) * SCATTER;
        vz += plan.axisZ() * fan + (random.nextDouble() - 0.5) * SCATTER;
        // the pieces keep going over the way the plate was, each a little off that axis
        double ax = plan.axisX() + (random.nextDouble() - 0.5) * 1.4, ay = (random.nextDouble() - 0.5) * 1.4,
                az = plan.axisZ() + (random.nextDouble() - 0.5) * 1.4;
        double length = Math.sqrt(ax * ax + ay * ay + az * az);
        double turn = (angle(BREAK_TICK) - angle(BREAK_TICK - 1)) * KEPT_TURN;
        // small pieces tumble faster than slabs
        double spin = turn * (0.6 + 0.8 * random.nextDouble()) * 2 / Math.max(1, Math.sqrt(reach));
        return new Fragment(id, members, px, py, pz, reach, vx, vy, vz, ax / length, ay / length, az / length, spin);
    }

    // ---------------------------------------------------------------- motion

    /** Where a fragment is: the point it turns about, and its rotation as a unit quaternion (x, y, z, w). */
    public record Pose(double x, double y, double z, double qx, double qy, double qz, double qw) {
        /** A point given at rest (world coordinates at the lift), carried by this pose. */
        public double[] carry(Fragment fragment, double rx, double ry, double rz) {
            double[] r = rotate(qx, qy, qz, qw, rx - fragment.px(), ry - fragment.py(), rz - fragment.pz());
            return new double[]{x + r[0], y + r[1], z + r[2]};
        }
    }

    /** The plate's swing angle at a tick before the break. */
    static double angle(double tick) {
        double s = Math.max(0, Math.min(1, tick / BREAK_TICK));
        // a heave that speeds up: the plate tears loose, then swings fast
        return FLIP_RADIANS * s * s;
    }

    /** A point of the rigid plate at a tick before the break. */
    static double[] rigid(Plan plan, double tick, double x, double y, double z) {
        double t = Math.max(0, Math.min(BREAK_TICK, tick));
        double half = angle(t) / 2;
        double s = Math.sin(half);
        double[] r = rotate(plan.axisX() * s, 0, plan.axisZ() * s, Math.cos(half),
                x - plan.hingeX(), y - plan.cy(), z - plan.hingeZ());
        return new double[]{plan.hingeX() + r[0], plan.cy() + RISE_PER_TICK * t + r[1], plan.hingeZ() + r[2]};
    }

    /** A fragment's pose `tick` ticks after the lift (fractional for rendering between ticks). */
    public static Pose pose(Plan plan, Fragment fragment, double tick) {
        double t = Math.max(0, tick);
        double half = angle(Math.min(t, BREAK_TICK)) / 2;
        double s = Math.sin(half);
        double qx = plan.axisX() * s, qy = 0, qz = plan.axisZ() * s, qw = Math.cos(half);
        if (t <= BREAK_TICK) {
            double[] p = rigid(plan, t, fragment.px(), fragment.py(), fragment.pz());
            return new Pose(p[0], p[1], p[2], qx, qy, qz, qw);
        }
        double[] p = rigid(plan, BREAK_TICK, fragment.px(), fragment.py(), fragment.pz());
        double free = t - BREAK_TICK;
        double sh = Math.sin(fragment.spin() * free / 2), ch = Math.cos(fragment.spin() * free / 2);
        // the tumble, applied after the plate's tilt
        double[] q = multiply(fragment.ax() * sh, fragment.ay() * sh, fragment.az() * sh, ch, qx, qy, qz, qw);
        return new Pose(p[0] + fragment.vx() * free, p[1] + fragment.vy() * free - GRAVITY * free * free / 2,
                p[2] + fragment.vz() * free, q[0], q[1], q[2], q[3]);
    }

    /** The fragment's vertical speed `tick` ticks after the lift, once free. */
    public static double verticalSpeed(Fragment fragment, double tick) {
        return fragment.vy() - GRAVITY * Math.max(0, tick - BREAK_TICK);
    }

    /**
     * The tick a fragment comes down on the ground, falling: when its pivot, less most of its reach, is
     * at the top of the column below it. {@code groundTop} gives the y of the topmost solid block's top
     * face at a block column. {@link #MAX_FLIGHT_TICKS} when it never does.
     */
    public static int landing(Plan plan, Fragment fragment, int fromTick, IntBinaryOperator groundTop) {
        for (int t = Math.max(BREAK_TICK + 1, fromTick); t < MAX_FLIGHT_TICKS; t++)
            if (landsAt(plan, fragment, t, groundTop)) return t;
        return MAX_FLIGHT_TICKS;
    }

    /** Whether the fragment, falling, reaches the ground at this tick (see {@link #landing}). */
    public static boolean landsAt(Plan plan, Fragment fragment, int tick, IntBinaryOperator groundTop) {
        return landsAt(fragment, tick, pose(plan, fragment, tick), groundTop);
    }

    /** As above, with its pose at that tick already worked out. */
    public static boolean landsAt(Fragment fragment, int tick, Pose pose, IntBinaryOperator groundTop) {
        if (tick <= BREAK_TICK || verticalSpeed(fragment, tick) >= 0) return false;
        return bottom(fragment, pose) <= groundTop.applyAsInt((int) Math.floor(pose.x()), (int) Math.floor(pose.z()));
    }

    /** The height a fragment is taken to touch the ground at: its pivot, less most of its reach. */
    public static double bottom(Fragment fragment, Pose pose) { return pose.y() - fragment.reach() * 0.6; }

    // ---------------------------------------------------------------- quaternions

    static double[] rotate(double qx, double qy, double qz, double qw, double x, double y, double z) {
        // v' = v + 2w(q × v) + 2 q × (q × v)
        double cx = qy * z - qz * y, cy = qz * x - qx * z, cz = qx * y - qy * x;
        double ccx = qy * cz - qz * cy, ccy = qz * cx - qx * cz, ccz = qx * cy - qy * cx;
        return new double[]{x + 2 * (qw * cx + ccx), y + 2 * (qw * cy + ccy), z + 2 * (qw * cz + ccz)};
    }

    /** a · b: b first, then a. */
    static double[] multiply(double ax, double ay, double az, double aw, double bx, double by, double bz, double bw) {
        return new double[]{
                aw * bx + ax * bw + ay * bz - az * by,
                aw * by - ax * bz + ay * bw + az * bx,
                aw * bz + ax * by - ay * bx + az * bw,
                aw * bw - ax * bx - ay * by - az * bz};
    }
}
