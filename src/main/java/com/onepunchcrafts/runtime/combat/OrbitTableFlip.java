package com.onepunchcrafts.runtime.combat;

/**
 * The orbit version of the Serious Table Flip: held long enough past the deepest layer, the slab is thrown so
 * high that gravity takes {@link #FALL_TICKS} to bring it back. Nothing really goes that high: the world ends
 * at y 320, and nobody can walk on blocks that move. So the big pieces become still islands in a dimension of
 * their own, where whoever was on the disc fights on, and the sky tells the altitude instead. The ground
 * left behind sees the pieces vanish up, a fire in the sky near the end, and the rubble come down.
 *
 * <p>One clock, in ticks from the lift, for everyone: those who went and those who stayed.
 * <ul>
 *   <li>until {@link #DEPART_TICK}: the normal flip, the pieces shooting up ({@link #ascent});</li>
 *   <li>then the riders are on the islands ({@link Layout#island}) under a sky that follows {@link #altitude};</li>
 *   <li>at {@link #RETURN_TICK}, under the reentry fire, they are back above the hole and fall with every
 *       piece ({@link #descent}); the pieces land at about {@link #FALL_TICKS}.</li>
 * </ul>
 * Anyone who drops off the islands goes down early, alone, the same way.
 */
public final class OrbitTableFlip {
    /** Seven minutes from the throw to the ground. */
    public static final int FALL_TICKS = 7 * 60 * 20;
    /** The riders leave for the islands while the throw still fills the screen. */
    public static final int DEPART_TICK = 40;
    /** Past this the pieces are far out of sight of the ground. */
    public static final int VANISH_TICK = 110;
    /** Fragments with at least this many blocks become islands; the rest is debris that only flies. */
    public static final int ISLAND_BLOCKS = 30;
    /**
     * The islands open up as the slab would grow: each piece moved by this share of how far its centre is
     * from the disc's (sideways) and from the ground (up), so neighbours part instead of crossing.
     */
    public static final double SPREAD = 1.0, LIFT = 1.2;
    /** Plus a height of its own, from its break-free kick, so the field is not flat. */
    static final double KICK_LIFT = 9;
    /** The arena's ground level, and how far below the islands a fall counts as going down. */
    public static final int ARENA_Y = 120, DROP_BELOW = 84;
    /** Arenas of different flips this far apart along x. */
    public static final int ARENA_SPACING = 4096;
    /** The fall back starts this high above where each thing lands. */
    public static final double DESCENT_HEIGHT = 300;
    /** Entity fall: drag per tick and gravity, as vanilla; the return starts already falling this fast. */
    static final double DRAG = 0.98, START_SPEED = -1.0;
    /** The ascent: on top of the normal break-free motion, the pieces keep accelerating up. */
    static final double ASCENT_PULL = 0.25;
    /** Gravity on the islands at the top of the arc, as a share of the normal one. */
    public static final double SPACE_GRAVITY = 0.25;
    /** Ticks from the return to the landing, worked out from the fall below. */
    public static final int RETURN_LEAD = descentTicks();
    public static final int RETURN_TICK = FALL_TICKS - RETURN_LEAD;
    /** The fire in the sky the ground sees, from this long before the return. */
    public static final int FIRE_LEAD = 30 * 20;

    private OrbitTableFlip() {}

    // ---------------------------------------------------------------- the arc

    /** The arc's progress, 0 at the throw and 1 at the ground. */
    public static double progress(double tick) { return clamp(tick / FALL_TICKS); }

    /** The height of the arc, 0 on the ground and 1 at the top: a ballistic parabola. */
    public static double altitude(double tick) {
        double s = progress(tick);
        return 4 * s * (1 - s);
    }

    /** How much of the sky is space: 0 a blue sky, 1 black with stars. */
    public static double space(double tick) { return smooth(0.25, 0.65, altitude(tick)); }

    /** The reentry fire: builds as the arc comes down through the air, gone just before the ground. */
    public static double heat(double tick) {
        double s = progress(tick);
        return s < 0.5 ? 0 : smooth(0.82, 0.95, s) * (1 - smooth(0.985, 0.999, s));
    }

    /** Gravity on the islands, as a share of the normal one: low near the top of the arc. */
    public static double gravity(double tick) { return 1 - (1 - SPACE_GRAVITY) * space(tick); }

    // ---------------------------------------------------------------- the islands

    /** The corner of a flip's arena: where the disc's centre at its ground goes. */
    public static int[] arenaOrigin(int slot) { return new int[]{slot * ARENA_SPACING, ARENA_Y, 0}; }

    /**
     * Where each fragment of a thrown slab goes, worked out once from the whole fracture. A piece of the
     * ground is moved by its own spread; what stood on the ground (a tree, a wall) goes with the piece of
     * ground under it, so trees stay planted on their island instead of drifting off on their own.
     */
    public static final class Layout {
        private final SeriousTableFlip.Plan plan;
        private final int[][] spread;
        private final boolean[] island;

        public Layout(SeriousTableFlip.Fracture fracture) {
            this.plan = fracture.plan();
            var fragments = fracture.fragments();
            var sites = fracture.sites();
            spread = new int[fragments.size()][];
            island = new boolean[fragments.size()];
            java.util.Map<Long, SeriousTableFlip.Fragment> byKey = new java.util.HashMap<>();
            for (var f : fragments) {
                int[] b = fracture.block(f.blocks()[0]);
                byKey.put(SeriousTableFlip.fragmentOf(sites, b[0], b[1], b[2]), f);
            }
            for (var f : fragments) {
                SeriousTableFlip.Fragment ground = f;
                if (f.py() >= plan.ground()) {
                    var under = byKey.get(SeriousTableFlip.fragmentOf(sites, (int) Math.floor(f.px()), plan.ground() - 1, (int) Math.floor(f.pz())));
                    if (under != null) ground = under;
                }
                spread[f.id()] = OrbitTableFlip.spread(plan, ground);
                island[f.id()] = ground.blocks().length >= ISLAND_BLOCKS;
            }
        }

        /** Fragments big enough to stand on become islands, with what stood on them; the rest only flies. */
        public boolean isIsland(SeriousTableFlip.Fragment fragment) { return island[fragment.id()]; }

        public int[] spread(SeriousTableFlip.Fragment fragment) { return spread[fragment.id()]; }

        /** Where a block of a fragment sits in the arena of `slot`. */
        public int[] island(SeriousTableFlip.Fragment fragment, int slot, int x, int y, int z) {
            int[] origin = arenaOrigin(slot), spread = spread(fragment);
            return new int[]{x - (int) Math.floor(plan.cx()) + origin[0] + spread[0], y - plan.ground() + origin[1] + spread[1],
                    z - (int) Math.floor(plan.cz()) + origin[2] + spread[2]};
        }
    }

    /** How far a piece of the ground is moved from where it was in the disc, in whole blocks so it stays on the grid. */
    static int[] spread(SeriousTableFlip.Plan plan, SeriousTableFlip.Fragment fragment) {
        double kick = (fragment.vy() - SeriousTableFlip.RISE_PER_TICK - SeriousTableFlip.KICK_MIN)
                / (SeriousTableFlip.KICK_MAX - SeriousTableFlip.KICK_MIN) - 0.5;
        return new int[]{(int) Math.round((fragment.px() - plan.cx()) * SPREAD),
                (int) Math.round((fragment.py() - plan.ground()) * LIFT + kick * KICK_LIFT),
                (int) Math.round((fragment.pz() - plan.cz()) * SPREAD)};
    }

    /** Where someone in the arena of `slot` comes back above the hole, at the start of the fall. */
    public static double[] home(SeriousTableFlip.Plan plan, int slot, double x, double y, double z) {
        int[] origin = arenaOrigin(slot);
        return new double[]{x - origin[0] + Math.floor(plan.cx()), plan.ground() + DESCENT_HEIGHT + (y - origin[1]),
                z - origin[2] + Math.floor(plan.cz())};
    }

    /** Whether someone in the arena has dropped off the islands. */
    public static boolean dropped(double y) { return y < ARENA_Y - DROP_BELOW; }

    // ---------------------------------------------------------------- motion seen from the ground

    /** A piece going up: the normal flip, then pulled up ever faster until it is gone. */
    public static SeriousTableFlip.Pose ascent(SeriousTableFlip.Plan plan, SeriousTableFlip.Fragment fragment, double tick) {
        var pose = SeriousTableFlip.pose(plan, fragment, tick);
        double free = Math.max(0, tick - SeriousTableFlip.BREAK_TICK);
        return new SeriousTableFlip.Pose(pose.x(), pose.y() + ASCENT_PULL * free * free / 2, pose.z(),
                pose.qx(), pose.qy(), pose.qz(), pose.qw());
    }

    /**
     * A piece coming back, from {@link #RETURN_TICK}: straight down as anything falls in Minecraft, onto
     * where its island was relative to the hole, still tumbling.
     */
    public static SeriousTableFlip.Pose descent(SeriousTableFlip.Plan plan, Layout layout, SeriousTableFlip.Fragment fragment, double tick) {
        var tumble = SeriousTableFlip.pose(plan, fragment, tick);
        int[] spread = layout.spread(fragment);
        return new SeriousTableFlip.Pose(fragment.px() + spread[0], fragment.py() + spread[1] + DESCENT_HEIGHT + fall(tick - RETURN_TICK),
                fragment.pz() + spread[2], tumble.qx(), tumble.qy(), tumble.qz(), tumble.qw());
    }

    /** Where a piece is drawn at a tick: going up, gone, or coming back. Null while it is out of sight. */
    public static SeriousTableFlip.Pose seen(SeriousTableFlip.Plan plan, Layout layout, SeriousTableFlip.Fragment fragment, double tick) {
        if (tick < VANISH_TICK) return ascent(plan, fragment, tick);
        return tick >= RETURN_TICK ? descent(plan, layout, fragment, tick) : null;
    }

    /** How far something has fallen `ticks` after the return, starting at {@link #START_SPEED}: always negative. */
    public static double fall(double ticks) {
        double t = Math.max(0, ticks);
        double terminal = -SeriousTableFlip.GRAVITY * DRAG / (1 - DRAG);
        // v(t) = terminal + (v0 - terminal) DRAG^t, integrated
        return terminal * t + (START_SPEED - terminal) * (1 - Math.pow(DRAG, t)) / -Math.log(DRAG);
    }

    /** The ticks the fall from {@link #DESCENT_HEIGHT} takes to a ground at the height it started over. */
    static int descentTicks() {
        int t = 0;
        while (fall(t) > -DESCENT_HEIGHT) t++;
        return t;
    }

    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }

    private static double smooth(double a, double b, double v) {
        double t = clamp((v - a) / (b - a));
        return t * t * (3 - 2 * t);
    }
}
